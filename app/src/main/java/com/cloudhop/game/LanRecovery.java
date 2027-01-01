package com.cloudhop.game;

/** Transport timing in elapsed realtime milliseconds. Never extends the game's input validity. */
final class LanRecovery {
    static final int DISCOVER_MS = 650, RETRY_MS = 180;
    private static final int KEEPALIVE_MS = 300, PROBE_MS = 120, QUIET_MS = 700;
    private static final int JOIN_MS = 1250, LOST_MS = 5000, SETTLE_MS = 50;
    private long seen, highest, inputAfter, nextPing;
    private boolean routeSuspect;

    void reset() {
        seen = highest = inputAfter = nextPing = 0;
        routeSuspect = false;
    }

    long age(long now) { return now - seen; }
    boolean quiet(long now) { return age(now) >= QUIET_MS; }
    boolean expired(long now, boolean connected) {
        return age(now) >= (connected ? LOST_MS : JOIN_MS);
    }

    /** Both roles use one increasing sequence for K and D. A late packet,
     * even a heartbeat, must neither refresh the timeout nor replay movement. */
    boolean receive(long now, long seq, boolean connected) {
        if (seq <= highest) return false;
        if (connected && age(now) >= 400) {
            // A sleeping radio can drain several old datagrams on wake-up.
            // Wait briefly for a new live sample, and answer with a fresh K.
            inputAfter = now + SETTLE_MS;
            nextPing = 0;
        }
        highest = seq;
        seen = now;
        routeSuspect = false;
        return true;
    }

    boolean acceptData(long now) { return now >= inputAfter; }

    boolean ping(long now, boolean connected) {
        if (now < nextPing) return false;
        nextPing = now + (connected && !quiet(now) ? KEEPALIVE_MS : PROBE_MS);
        return true;
    }

    /** A live peer is stronger evidence than a transient change in Android's
     * preferred Network. Confirm a change twice before reopening the socket. */
    boolean rebind(boolean changed, boolean connected, long now) {
        boolean suspect = changed && connected && quiet(now);
        boolean confirmed = suspect && routeSuspect;
        routeSuspect = suspect;
        return changed && (!connected || confirmed);
    }

    /** Never drain a stale pose queue into a newly paired device. */
    static boolean fresh(String current, String queued, long now, long queuedAt) {
        return current != null && current.equals(queued) && now >= queuedAt && now - queuedAt <= 200;
    }
}
