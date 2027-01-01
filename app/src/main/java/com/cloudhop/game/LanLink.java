package com.cloudhop.game;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.regex.Pattern;

/** One sender and one game on the same IPv4 LAN via Wi-Fi or Ethernet. */
public final class LanLink {
    public interface Listener {
        void onPeer(boolean connected, String name);
        void onSignal(String value);
    }

    private final int port;
    private final String groupAddress, protocol;
    private static final Pattern SESSION_ID = Pattern.compile("[0-9a-f]{16}");
    private final Context context;
    private final boolean camera;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile Worker worker;
    private volatile String manual = "";
    private volatile InetAddress preferred;
    private InetAddress notifiedPeer;

    // The phone may listen on both game ports. Pin discovery to the address
    // of the confirmed game session without tearing down its live socket.
    void follow(LanLink selected) { preferred = selected == null ? null : selected.notifiedPeer; }
    String peerAddress() { return notifiedPeer == null ? "" : notifiedPeer.getHostAddress(); }

    public LanLink(Context context, boolean cameraRole, Listener listener) {
        this(context,cameraRole,listener,false);
    }

    // Keep discovery, manual pairing and data separate even when both games share a LAN.
    LanLink(Context context, boolean cameraRole, Listener listener, boolean race) {
        this.context = context.getApplicationContext();
        this.camera = cameraRole;
        this.listener = listener;
        port = race ? 47722 : 47721;
        groupAddress = race ? "239.255.42.72" : "239.255.42.71";
        protocol = race ? "CR1" : "CH1";
    }

    public synchronized void start() {
        if (worker != null) return;
        worker = new Worker();
        worker.start();
    }

    public synchronized void stop() {
        Worker old = worker;
        worker = null;
        notifiedPeer = null;
        if (old != null) old.interrupt();
    }

    public String localAddress() {
        Worker w = worker;
        return w == null ? "" : w.local;
    }

    /** Pass an empty string to resume discovery. No hostnames or DNS lookups. */
    public void setPeerAddress(String ipv4) {
        String ip = ipv4 == null ? "" : ipv4.trim();
        if (!ip.isEmpty()) {
            String[] parts = ip.split("\\.", -1);
            if (parts.length != 4) return;
            for (String part : parts) {
                if (!part.matches("0|[1-9][0-9]{0,2}") || Integer.parseInt(part) > 255) return;
            }
            int first = Integer.parseInt(parts[0]);
            if (first == 0 || first == 127 || first >= 224) return;
        }
        manual = ip;
    }

    private static final class Pending {
        final String session, value;
        final long at = SystemClock.elapsedRealtime();
        Pending(String session, String value) { this.session = session; this.value = value; }
    }

    /** Nonblocking. Preserve recent poses in preference to a backlog if the radio stalls. */
    public void send(String value) {
        Worker w = worker;
        if (w == null || !w.connected || !validSignal(value)) return;
        String notified = w.notified;
        if (notified == null) return;
        Pending frame = new Pending(notified, value);
        if (!w.pending.offer(frame)) {
            w.pending.poll();
            w.pending.offer(frame);
        }
    }

    private static boolean validSignal(String value) {
        if (value == null || value.isEmpty() || value.length() > 256) return false;
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) < 32 || value.charAt(i) > 126) return false;
        }
        return true;
    }

    private static final class Route {
        final Network network;
        final NetworkInterface nic;
        final boolean wifi;
        final InetAddress ip, broadcast;
        final int mask;

        Route(Network network, NetworkInterface nic, InterfaceAddress address, boolean wifi) {
            this.network = network;
            this.nic = nic;
            this.wifi = wifi;
            ip = address.getAddress();
            broadcast = address.getBroadcast();
            mask = -1 << (32 - address.getNetworkPrefixLength());
        }

        static Route forInterface(Network network, NetworkInterface nic, boolean wifi,
                                  InetAddress target) throws IOException {
            if (nic == null || !nic.isUp() || nic.isLoopback()) return null;
            Route best = null;
            for (InterfaceAddress address : nic.getInterfaceAddresses()) {
                InetAddress ip = address.getAddress();
                int bits = address.getNetworkPrefixLength();
                if (!(ip instanceof Inet4Address) || ip.isLoopbackAddress() || ip.isAnyLocalAddress()
                        || bits <= 0 || bits >= 32) continue;
                Route route = new Route(network, nic, address, wifi);
                if (target != null && route.accepts(target)) return route;
                if (best == null || best.ip.isLinkLocalAddress()) best = route;
            }
            return best;
        }

        // A manual address can select a second LAN. Otherwise follow Android's default
        // network, preferring Ethernet if the default is cellular or a VPN.
        int priority(Network active, InetAddress target) {
            int score = wifi ? 0 : 1;
            if (!ip.isLinkLocalAddress()) score += 2;
            if (network != null && network.equals(active)) score += 4;
            if (target != null && accepts(target)) score += 8;
            return score;
        }

        private static int addr(InetAddress ip) {
            byte[] b = ip.getAddress();
            return (b[0] << 24) | ((b[1] & 255) << 16) | ((b[2] & 255) << 8) | (b[3] & 255);
        }

        boolean accepts(InetAddress src) {
            return src instanceof Inet4Address && !src.equals(ip) && !src.equals(broadcast)
                    && !src.isMulticastAddress() && !src.isAnyLocalAddress()
                    && (addr(ip) & mask) == (addr(src) & mask);
        }

        boolean unchanged(Route other) {
            return other != null && wifi == other.wifi && ip.equals(other.ip) && mask == other.mask
                    && nic.getIndex() == other.nic.getIndex() && Objects.equals(network, other.network);
        }
    }

    private Route routeOn(ConnectivityManager cm, Network network, InetAddress target) {
        if (network == null) return null;
        try {
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps == null || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return null;
            boolean wired = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
            if (!wired && !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null;
            LinkProperties props = cm.getLinkProperties(network);
            if (props == null || props.getInterfaceName() == null) return null;
            NetworkInterface nic = NetworkInterface.getByName(props.getInterfaceName());
            return Route.forInterface(network, nic, !wired, target);
        } catch (IOException | SecurityException ignored) {
            return null; // A cable can be unplugged between the two system queries.
        }
    }

    @SuppressWarnings("deprecation")
    private Route findRoute(InetAddress target) throws IOException {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        Route best = null;
        if (cm != null) {
            Network active = cm.getActiveNetwork();
            best = routeOn(cm, active, target);
            if (best != null && (target == null || best.accepts(target))) return best;
            for (Network n : cm.getAllNetworks()) {
                if (n.equals(active)) continue;
                Route r = routeOn(cm, n, target);
                if (r != null && (best == null || r.priority(active, target) > best.priority(active, target)))
                    best = r;
            }
            if (best != null) return best;
        }
        // Some TV firmware and phone hotspots expose only the interface, not a Network.
        Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
        while (interfaces != null && interfaces.hasMoreElements()) {
            NetworkInterface nic = interfaces.nextElement();
            String name = nic.getName();
            boolean wired = name.matches("(eth|en)[0-9]+");
            if (!wired && !name.matches("(wlan|swlan|wifi|ap|softap|br)[-_a-z0-9]*")) continue;
            Route r = Route.forInterface(null, nic, !wired, target);
            if (r != null && (best == null || r.priority(null, target) > best.priority(null, target)))
                best = r;
        }
        return best;
    }

    private final class Worker extends Thread {
        private final ArrayBlockingQueue<Pending> pending = new ArrayBlockingQueue<>(16);
        private final LanRecovery timing = new LanRecovery();
        private volatile boolean connected;
        private volatile String notified, session;
        private volatile String local = "";
        private final String role = camera ? "C" : "G";
        private final String model = protocol.equals("CR1") ? "" : Build.MODEL.substring(0, Math.min(64, Build.MODEL.length()))
                .replaceAll("[\\p{Cntrl}|]", " ").trim();
        private String peerId;
        private InetAddress peer, forced, previous;
        private MulticastSocket socket;
        private long nextHello, serial, retryUntil;
        private boolean probing;

        Worker() { super("CloudHop-LAN"); }

        @Override public void run() {
            try {
                while (worker == this) {
                    try {
                        String selection = manual;
                        forced = selection.isEmpty() ? null : InetAddress.getByName(selection);
                        Route route = findRoute(forced);
                        if (route != null) listen(route, selection);
                    } catch (IOException | RuntimeException e) {
                        Log.w("CloudHop", "Retrying LAN connection", e);
                    } finally {
                        local = "";
                    }
                    if (worker == this) Thread.sleep(450);
                }
            } catch (InterruptedException ignored) {
                // stop() also wakes a worker waiting for the network.
            }
        }

        private WifiManager.MulticastLock discoveryLock() {
            try {
                WifiManager wifi = context.getSystemService(WifiManager.class);
                if (wifi != null) {
                    WifiManager.MulticastLock lock = wifi.createMulticastLock("CloudHop:discovery");
                    lock.acquire();
                    return lock;
                }
            } catch (RuntimeException ignored) { /* Broadcast and manual discovery still work. */ }
            return null;
        }

        private void listen(Route route, String selection) throws IOException {
            InetAddress group = InetAddress.getByName(groupAddress);
            InetAddress all = InetAddress.getByName("255.255.255.255");
            WifiManager.MulticastLock lock = route.wifi && forced == null ? discoveryLock() : null;
            try (MulticastSocket s = new MulticastSocket(null)) {
                socket = s;
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(port));
                if (route.network != null) {
                    // Bind this socket only. A LAN without Internet must still work alongside mobile data.
                    try {
                        route.network.bindSocket(s);
                    } catch (IOException | UnsupportedOperationException e) {
                        // Some TV stacks lack per-network binding. The default route is safe
                        // only if Android still selects this exact network for unbound sockets.
                        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
                        if (cm == null || !route.network.equals(cm.getActiveNetwork())) throw e;
                    }
                }
                boolean broadcast = false, multicast = false;
                if (forced == null) {
                    try {
                        s.setBroadcast(true);
                        broadcast = true;
                    } catch (IOException | SecurityException | UnsupportedOperationException ignored) {
                        // Multicast and manual addressing do not require SO_BROADCAST.
                    }
                    try {
                        s.setTimeToLive(1);
                        s.setNetworkInterface(route.nic);
                        multicast = true;
                        s.joinGroup(new InetSocketAddress(group, port), route.nic);
                    } catch (IOException | SecurityException | UnsupportedOperationException ignored) {
                        // A blocked group join should not break unicast or broadcast.
                    }
                }
                boolean polling = false;
                s.setSoTimeout(120);
                local = route.ip.getHostAddress();
                resetPeer("start");
                Log.i("CloudHop", camera ? "LAN ready (camera)" : "LAN ready (game)");
                long checkRoute = SystemClock.elapsedRealtime() + 2000;
                byte[] bytes = new byte[385];
                DatagramPacket packet = new DatagramPacket(bytes, bytes.length);
                try {
                    while (worker == this && selection.equals(manual)) {
                        long now = SystemClock.elapsedRealtime();
                        if (now >= checkRoute) {
                            // A phone may temporarily make cellular the default even
                            // while its socket is delivering game traffic on Wi-Fi.
                            boolean changed = false;
                            if (!connected || timing.quiet(now)) {
                                try { changed = !route.unchanged(findRoute(forced)); }
                                catch (IOException | RuntimeException unavailable) { changed = true; }
                            }
                            if (timing.rebind(changed, connected, now)) break;
                            checkRoute = now + (changed ? 450 : 2000);
                        }
                        InetAddress hint = forced == null ? preferred : forced;
                        if (peer != null && hint != null && !hint.equals(peer)) {
                            write(peer, "X", "");
                            resetPeer("different game host");
                        }
                        if (peer != null && timing.expired(now, connected)) {
                            if (connected) rememberPeer(now);
                            resetPeer("timeout");
                        }
                        if (connected && !probing && timing.quiet(now)) {
                            probing = true;
                            Log.i("CloudHop", protocol + " LAN heartbeat delayed");
                        }
                        if (peer == null && now >= nextHello) {
                            boolean retry = now < retryUntil && previous != null && route.accepts(previous);
                            if (hint != null) {
                                if (route.accepts(hint)) write(hint, "H", "");
                            } else if (retry) {
                                write(previous, "H", "");
                            } else {
                                if (broadcast) {
                                    if (route.broadcast != null) write(route.broadcast, "H", "");
                                    write(all, "H", "");
                                }
                                if (multicast) write(group, "H", "");
                            }
                            nextHello = now + (retry ? LanRecovery.RETRY_MS : LanRecovery.DISCOVER_MS);
                        }
                        if (peer != null && timing.ping(now, connected)) write(peer, "K", model);
                        if (connected) {
                            Pending frame;
                            while ((frame = pending.poll()) != null) {
                                if (LanRecovery.fresh(session, frame.session, SystemClock.elapsedRealtime(), frame.at))
                                    write(peer, "D", frame.value);
                            }
                        }
                        if (polling != connected) {
                            polling = connected;
                            s.setSoTimeout(polling ? 10 : 120);
                        }
                        packet.setLength(bytes.length);
                        try {
                            s.receive(packet);
                            if (packet.getPort() == port && packet.getLength() < bytes.length
                                    && route.accepts(packet.getAddress())) receive(packet);
                        } catch (SocketTimeoutException ignored) { /* Drain pending gestures. */ }
                    }
                } finally {
                    if (peer != null) write(peer, "X", "");
                    if (connected && selection.equals(manual)) rememberPeer(SystemClock.elapsedRealtime());
                    resetPeer(worker != this ? "stopped" : selection.equals(manual) ? "socket/route" : "manual");
                }
            } finally {
                if (lock != null) lock.release();
            }
        }

        private void rememberPeer(long now) {
            previous = peer;
            retryUntil = now + 1500;
        }

        private void resetPeer(String reason) {
            boolean notify = connected;
            connected = false;
            notified = null;
            probing = false;
            pending.clear();
            peer = null;
            peerId = null;
            session = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            timing.reset();
            nextHello = serial = 0;
            if (notify) {
                Log.i("CloudHop", "LAN peer gone (" + protocol + " " + reason + ")");
                main.post(() -> {
                    if (worker == this) {
                        notifiedPeer = null;
                        listener.onPeer(false, "");
                    }
                });
            }
        }

        // CH1 (running) or CR1 (racing) | role | sender nonce | recipient nonce | sequence | kind | payload
        // H discovers roles without disclosing a device name. K pins a unicast session in
        // both directions. D never travels by broadcast. X releases a peer on role change.
        private void write(InetAddress target, String kind, String payload) {
            String dest = kind.equals("H") ? "-" : peerId;
            String data = protocol + "|" + role + "|" + session + "|" + dest + "|" + (++serial) + "|"
                    + kind + "|" + payload;
            byte[] bytes = data.getBytes(StandardCharsets.UTF_8);
            try {
                socket.send(new DatagramPacket(bytes, bytes.length, target, port));
            } catch (IOException | SecurityException | UnsupportedOperationException ignored) {
                // Drivers may block a single discovery method. The remaining paths stay live.
            }
        }

        private void receive(DatagramPacket packet) {
            InetAddress src = packet.getAddress();
            InetAddress hint = forced == null ? preferred : forced;
            if (hint != null && !hint.equals(src)) return;
            if (peer != null && !peer.equals(src)) return;
            String[] f = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8)
                    .split("\\|", 7);
            if (f.length != 7 || !f[0].equals(protocol) || !f[1].equals(camera ? "G" : "C")
                    || f[2].equals(session) || !SESSION_ID.matcher(f[2]).matches()) return;
            long seq;
            try { seq = Long.parseLong(f[4]); } catch (NumberFormatException e) { return; }
            if (seq <= 0) return;
            long now = SystemClock.elapsedRealtime();
            if (f[5].equals("H")) {
                if (!f[3].equals("-") || !f[6].isEmpty()) return;
                if (peer != null) {
                    // Older peers rotate their nonce after just two seconds.
                    // Permit their fresh H from the same address once ours goes
                    // quiet. Data still requires a new two-way handshake.
                    if (!connected || !timing.quiet(now) || f[2].equals(peerId)) return;
                    resetPeer("peer restarted");
                }
                if (camera) {
                    write(src, "H", "");
                } else {
                    peer = src;
                    peerId = f[2];
                    timing.receive(now, seq, false);
                }
                return;
            }
            if (!session.equals(f[3]) || (peer != null && !f[2].equals(peerId))) return;
            boolean keep = f[5].equals("K") && (camera || peer != null) && f[6].length() <= 96;
            boolean drop = peer != null && f[5].equals("X") && f[6].isEmpty();
            boolean data = connected && f[5].equals("D") && validSignal(f[6]);
            long gap = timing.age(now);
            if (!(keep || drop || data) || !timing.receive(now, seq, connected)) return;
            if (drop) { resetPeer("peer exit"); return; }
            if (probing) {
                probing = false;
                Log.i("CloudHop", protocol + " LAN recovered after " + gap + " ms");
            }
            String stamp = session;
            if (keep && !connected) {
                peer = src;
                peerId = f[2];
                previous = null;
                connected = true;
                Log.i("CloudHop", "LAN peer connected (" + protocol + ")");
                String name = f[6].replaceAll("[\\p{Cntrl}\\p{Cf}]", "").trim();
                main.post(() -> {
                    if (worker == this && connected && stamp.equals(session)) {
                        notified = stamp;
                        notifiedPeer = src;
                        listener.onPeer(true, name);
                    }
                });
            } else if (data && timing.acceptData(now)) {
                main.post(() -> {
                    if (worker == this && connected && LanRecovery.fresh(session, stamp, SystemClock.elapsedRealtime(), now))
                        listener.onSignal(f[6]);
                });
            }
        }
    }
}
