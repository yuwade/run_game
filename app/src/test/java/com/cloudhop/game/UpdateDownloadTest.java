package com.cloudhop.game;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.util.Arrays;
import java.util.stream.Stream;
import javax.net.ssl.HttpsURLConnection;

/** Standalone JVM only. Every HTTP(S) URL is intercepted before a socket can open. */
public final class UpdateDownloadTest {
    private static byte[] body;
    private static int status = 200, opened, closed;
    private static long declared = -1;
    private static String expectedUrl;
    private static final int CUT = 65563; // Not a multiple of the copy buffer or HTTP chunk.
    private static Response[] script;
    private static int attempts, timeouts;

    private static final class Response {
        final int status;
        final byte[] bytes;
        final long length;
        final String range;
        final boolean timeout;

        Response(int status, byte[] bytes, long length, String range, boolean timeout) {
            this.status = status;
            this.bytes = bytes;
            this.length = length;
            this.range = range;
            this.timeout = timeout;
        }
    }

    private static void serve(Response... replies) {
        script = replies;
        attempts = timeouts = 0;
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static final class Reply extends HttpsURLConnection {
        final Response reply;
        final int attempt;

        Reply(URL url) {
            super(url);
            check(url.toString().equals(expectedUrl), "unexpected URL " + url);
            attempt = script == null ? 0 : ++attempts;
            check(attempt <= 3, "unbounded retries");
            // Repeat the last error on any further retries, never supply a silent success.
            reply = script == null ? new Response(status, body, declared, null, false)
                    : script[Math.min(attempt, script.length) - 1];
            opened++;
        }
        @Override public int getResponseCode() {
            check("GET".equals(getRequestMethod()), "GET required");
            check(!getInstanceFollowRedirects() && !getUseCaches(), "redirects or caches enabled");
            check(getConnectTimeout() > 0 && getReadTimeout() > 0, "missing timeout");
            check("identity".equals(getRequestProperty("Accept-Encoding")), "compressed response");
            if (attempt == 1) check(getRequestProperty("Range") == null, "unexpected initial Range");
            if (attempt == 2 && script[0].bytes.length < script[0].length) {
                String expected = "bytes=" + script[0].bytes.length + "-";
                String actual = getRequestProperty("Range");
                check(expected.equals(actual), "expected " + expected + ", got " + actual);
            }
            return reply.status;
        }
        @Override public long getContentLengthLong() { return reply.length; }
        @Override public String getHeaderField(String name) {
            if ("Content-Range".equalsIgnoreCase(name)) return reply.range;
            if ("Content-Length".equalsIgnoreCase(name) && reply.length >= 0) return Long.toString(reply.length);
            return null;
        }
        @Override public InputStream getInputStream() {
            return new FilterInputStream(new ByteArrayInputStream(reply.bytes)) {
                private int result(int n) throws IOException {
                    if (n == -1 && reply.timeout) {
                        timeouts++;
                        throw new SocketTimeoutException("offline interruption");
                    }
                    return n;
                }
                @Override public int read() throws IOException {
                    return result(super.read());
                }
                @Override public int read(byte[] b, int off, int len) throws IOException {
                    return result(super.read(b, off, Math.min(137, len)));
                }
            };
        }
        @Override public void disconnect() { closed++; }
        @Override public boolean usingProxy() { return false; }
        @Override public void connect() {}
        @Override public String getCipherSuite() { return ""; }
        @Override public Certificate[] getLocalCertificates() { return null; }
        @Override public Certificate[] getServerCertificates() { return null; }
    }

    interface Action { void run() throws IOException; }

    private static void fails(Action action, boolean cancelled) throws IOException {
        try {
            action.run();
            throw new AssertionError("expected failure");
        } catch (IOException e) {
            check((e instanceof InterruptedIOException) == cancelled, "wrong failure: " + e);
        }
    }

    private static void manifest() throws IOException {
        expectedUrl = "https://run.31233.cn/api/version.json";
        String json = "{\"说明\":\"新版本\"}";
        body = json.getBytes(StandardCharsets.UTF_8);
        declared = body.length;
        check(UpdateDownload.manifest().equals(json), "UTF-8");
        status = 302;
        fails(UpdateDownload::manifest, false);
        status = 200;
        declared = 16385;
        fails(UpdateDownload::manifest, false);
        declared = -1;
        body = new byte[16384];
        check(UpdateDownload.manifest().length() == 16384, "16 KiB boundary");
        body = new byte[16385];
        fails(UpdateDownload::manifest, false);
        body = new byte[]{(byte)0xff};
        fails(UpdateDownload::manifest, false);
    }

    private static void packages(File target) throws Exception {
        expectedUrl = "https://run.31233.cn/releases/CloudHop-17.apk";
        byte[] apk = new byte[150003];
        for (int i = 0; i < apk.length; i++) apk[i] = (byte)(i * 17);
        StringBuilder hex = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(apk)) hex.append(String.format("%02X", b));
        String hash = hex.toString();
        Action fetch = () -> UpdateDownload.fetch(17, apk.length, hash, target, p -> true);
        int before = opened;
        fails(() -> UpdateDownload.fetch(17, 160L * 1024 * 1024 + 1, hash, target, null), false);
        fails(() -> UpdateDownload.fetch(17, 0, hash, target, null), false);
        fails(() -> UpdateDownload.fetch(0, apk.length, hash, target, null), false);
        fails(() -> UpdateDownload.fetch(17, apk.length, "bad", target, null), false);
        fails(() -> UpdateDownload.fetch(17, apk.length, hash, target, p -> false), true);
        Thread.currentThread().interrupt();
        try {
            fails(fetch, true);
        } finally {
            Thread.interrupted();
        }
        check(opened == before, "invalid or cancelled request should not start");

        // Exactly 160 MiB may start. The short synthetic stream must still be rejected.
        body = apk;
        fails(() -> UpdateDownload.fetch(17, 160L * 1024 * 1024, hash, target, null), false);
        check(opened == before + 1, "160 MiB boundary");
        status = 307;
        fails(fetch, false);
        status = 200;
        declared = apk.length + 1;
        fails(fetch, false);
        declared = -1;
        body = Arrays.copyOf(apk, apk.length - 1);
        fails(fetch, false);
        body = Arrays.copyOf(apk, apk.length + 1);
        fails(fetch, false);
        check(!target.exists(), "partial file published");

        byte[] previous = new byte[apk.length];
        Files.write(target.toPath(), previous);
        body = previous;
        fails(fetch, false); // Same size, wrong digest in both cache and response.
        body = apk;
        for (int stop : new int[]{37, 100}) {
            fails(() -> UpdateDownload.fetch(17, apk.length, hash, target, p -> p < stop), true);
            check(Arrays.equals(Files.readAllBytes(target.toPath()), previous), "previous package lost");
        }
        int[] last = {-1};
        UpdateDownload.fetch(17, apk.length, hash, target, percent -> {
            check(last[0] <= percent && percent <= 100, "progress went backwards");
            last[0] = percent;
            return true;
        });
        check(last[0] == 100 && Arrays.equals(apk, Files.readAllBytes(target.toPath())), "copy failed");
        before = opened;
        fetch.run();
        check(opened == before, "valid cache downloaded again");
        resume(target.toPath(), apk, hash, previous, fetch);
    }

    private static void contents(Path target, byte[] expected) throws IOException {
        check(Arrays.equals(Files.readAllBytes(target), expected), "wrong package or previous file lost");
        try (Stream<Path> entries = Files.list(target.getParent())) {
            check(entries.allMatch(target::equals), "temporary download file leaked");
        }
    }

    private static void rejected(Path target, byte[] previous, Action action, Response... replies) throws IOException {
        serve(replies);
        fails(action, false);
        check(attempts >= replies.length, "failure before exercising the simulated reply");
        contents(target, previous);
    }

    private static void resume(Path target, byte[] apk, String hash, byte[] previous, Action fetch) throws IOException {
        int size = apk.length, end = size - 1;
        byte[] prefix = Arrays.copyOf(apk, CUT);
        byte[] tail = Arrays.copyOfRange(apk, CUT, size);
        String range = "bytes " + CUT + "-" + end + "/" + size;
        Response timeout = new Response(200, prefix, size, null, true);
        Response partial = new Response(206, tail, tail.length, range, false);
        Response full = new Response(200, apk, size, null, false);

        Files.write(target, previous);
        serve(timeout, partial);
        fetch.run();
        check(timeouts == 1 && attempts == 2, "read timeout did not resume once");
        contents(target, apk);
        fetch.run();
        fetch.run();
        check(attempts == 2, "cache hit opened a connection");

        // A 200 reply ignores Range. Even the wrong bytes from the first attempt
        // must be discarded, including their contribution to the SHA-256 digest.
        Files.write(target, previous);
        byte[] badPrefix = prefix.clone();
        badPrefix[0] ^= 1;
        serve(new Response(200, badPrefix, size, null, true), full);
        fetch.run();
        check(timeouts == 1 && attempts == 2, "200 fallback did not restart cleanly");
        contents(target, apk);

        Files.write(target, previous);
        rejected(target, previous, fetch, new Response(206, apk, size, "bytes 0-" + end + "/" + size, false));
        // Every suffix below would produce the expected digest if blindly appended.
        for (String bad : new String[]{null, "bytes " + (CUT + 1) + "-" + end + "/" + size,
                "bytes " + CUT + "-" + (end - 1) + "/" + size,
                "bytes " + CUT + "-" + end + "/" + (size + 1), "bytes " + CUT + "-" + end + "/*"}) {
            rejected(target, previous, fetch, timeout, new Response(206, tail, tail.length, bad, false));
        }
        byte[] badTail = tail.clone();
        badTail[badTail.length - 1] ^= 1;
        rejected(target, previous, fetch, timeout, new Response(206, badTail, tail.length, range, false));
        // Known-length EOF is retryable. Even the third reply fails to provide
        // the last byte, so exhausting the three attempts must keep the old APK.
        rejected(target, previous, fetch,
                new Response(200, prefix, size, null, false),
                new Response(206, Arrays.copyOf(tail, tail.length - 1), tail.length, range, false),
                new Response(206, new byte[0], 1, "bytes " + end + "-" + end + "/" + size, false));
        byte[] corrupt = apk.clone();
        corrupt[0] ^= 1;
        rejected(target, previous, fetch, timeout, new Response(200, corrupt, size, null, false));
        rejected(target, previous, fetch, timeout, new Response(200, Arrays.copyOf(apk, end), -1, null, false));
        for (int code : new int[]{403, 302, 307}) {
            rejected(target, previous, fetch, new Response(code, apk, size, null, false));
        }

        // A file used as the parent must fail without disturbing its contents.
        serve(full);
        fails(() -> UpdateDownload.fetch(17, size, hash, target.resolve("blocked.apk").toFile(), null), false);
        check(attempts == 0, "requested a package without a writable parent");
        contents(target, previous);

        for (int stop : new int[]{10, 70, 100}) {
            serve(timeout, partial);
            fails(() -> UpdateDownload.fetch(17, size, hash, target.toFile(), p -> p < stop), true);
            check(attempts == (stop == 10 ? 1 : 2), "cancellation retried at " + stop);
            contents(target, previous);
        }
    }

    public static void main(String[] args) throws Exception {
        URL.setURLStreamHandlerFactory(protocol -> {
            if (!protocol.equals("https") && !protocol.equals("http")) return null;
            return new URLStreamHandler() {
                @Override protected URLConnection openConnection(URL url) { return new Reply(url); }
            };
        });
        manifest();
        Path dir = Files.createTempDirectory(Paths.get("build"), "update-test-");
        Path target = dir.resolve("update.apk");
        try {
            packages(target.toFile());
            check(opened == closed, "connection not released");
        } finally {
            Files.deleteIfExists(target);
            Files.delete(dir); // Fails if any temporary file leaked.
        }
        System.out.println("Offline update checks passed for limits, resume, status, SHA-256, cache, storage and cancellation");
    }
}
