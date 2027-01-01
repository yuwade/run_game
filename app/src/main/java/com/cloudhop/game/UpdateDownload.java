package com.cloudhop.game;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import javax.net.ssl.HttpsURLConnection;

/** Only fixed release paths are accepted. The caller checks the APK's package and signer. */
final class UpdateDownload {
    static final String BASE = "https://run.31233.cn";
    private static final int MANIFEST_LIMIT = 16 * 1024;
    private static final long APK_LIMIT = 160L * 1024 * 1024;

    interface Progress { boolean keepGoing(int percent); }

    static String url(int code) {
        return BASE + "/releases/CloudHop-" + code + ".apk";
    }

    private static HttpsURLConnection get(String address) throws IOException {
        HttpsURLConnection c = (HttpsURLConnection) new URL(address).openConnection();
        c.setRequestMethod("GET");
        c.setConnectTimeout(10000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setRequestProperty("Cache-Control", "no-cache, no-store");
        c.setRequestProperty("Accept-Encoding", "identity");
        return c;
    }

    private static long length(HttpsURLConnection c) throws IOException {
        int status = c.getResponseCode();
        if (status != 200) throw new IOException("更新服务返回 HTTP " + status);
        return c.getContentLengthLong();
    }

    static String manifest() throws IOException {
        HttpsURLConnection c = get(BASE + "/api/version.json");
        try {
            long declared = length(c);
            if (declared > MANIFEST_LIMIT) throw new IOException("版本信息过大");
            byte[] data = new byte[MANIFEST_LIMIT + 1];
            int used = 0;
            try (InputStream in = c.getInputStream()) {
                int n;
                while ((n = in.read(data, used, data.length - used)) != -1) {
                    used += n;
                    if (used > MANIFEST_LIMIT) throw new IOException("版本信息过大");
                }
            }
            if (used == 0 || (declared >= 0 && used != declared)) throw new IOException("版本信息不完整");
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data, 0, used)).toString();
        } finally {
            c.disconnect();
        }
    }

    private static void check(Progress observer, int percent) throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted() || (observer != null && !observer.keepGoing(percent)))
            throw new Cancelled();
    }

    static final class Failure extends IOException {
        final boolean storage;
        Failure(String reason) { this(reason, false, null); }
        Failure(String reason, boolean storage, Throwable cause) {
            super(reason, cause);
            this.storage = storage;
        }
    }

    private static final class Cancelled extends InterruptedIOException {
        Cancelled() { super("已取消下载"); }
    }

    private static boolean matches(File file, long size, byte[] expected, Progress observer, int percent)
            throws IOException {
        if (!file.isFile() || file.length() != size) return false;
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new Failure("系统无法校验安装包，请使用官网下载地址。");
        }
        byte[] buffer = new byte[64 * 1024];
        try (FileInputStream in = new FileInputStream(file)) {
            long read = 0;
            while (read < size) {
                check(observer, percent);
                int n = in.read(buffer, 0, (int)Math.min(size - read, buffer.length));
                if (n < 0) return false;
                digest.update(buffer, 0, n);
                read += n;
            }
            return in.read() == -1 && MessageDigest.isEqual(digest.digest(), expected);
        }
    }

    // A resumed transfer is only valid for this exact tail of the immutable release.
    // If a server ignores Range and returns 200, replace the partial file from byte zero.
    private static void transfer(int code, long size, File part, Progress observer) throws IOException {
        long offset = part.length();
        if (offset == size) return;
        HttpsURLConnection c = get(url(code));
        try {
            if (offset > 0) c.setRequestProperty("Range", "bytes=" + offset + "-");
            int status = c.getResponseCode();
            if (status == 206 && offset > 0) {
                String range = "bytes " + offset + "-" + (size - 1) + "/" + size;
                if (!range.equals(c.getHeaderField("Content-Range")))
                    throw new Failure("服务器返回的续传位置不符，请重新下载。");
            } else if (status == 200) {
                offset = 0;
            } else {
                throw new Failure("下载服务返回 HTTP " + status + "，请稍后重试。");
            }
            long declared = c.getContentLengthLong();
            if (declared >= 0 && declared != size - offset)
                throw new Failure("安装包大小与版本信息不符，请重新检查更新。");
            try (InputStream in = c.getInputStream()) {
                copy(in, part, offset, size, declared, observer);
            }
        } finally {
            c.disconnect();
        }
    }

    // Separate failures reading the socket from failures writing the app's private file.
    private static void copy(InputStream in, File part, long offset, long size, long declared,
                             Progress observer) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        int last = (int)(offset * 99 / size);
        IOException readError = null;
        try (FileOutputStream out = new FileOutputStream(part, offset > 0)) {
            while (offset < size) {
                int n;
                try {
                    n = in.read(buffer, 0, (int)Math.min(buffer.length, size - offset));
                } catch (IOException error) {
                    readError = error;
                    throw error;
                }
                if (n == -1) {
                    if (declared < 0) throw new Failure("安装包下载不完整，请重新下载。");
                    readError = new EOFException();
                    throw readError;
                }
                out.write(buffer, 0, n);
                offset += n;
                int percent = (int)(offset * 99 / size);
                if (last != percent || Thread.currentThread().isInterrupted()) {
                    check(observer, percent);
                    last = percent;
                }
            }
            try {
                if (in.read() != -1) throw new Failure("下载内容超出安装包大小，已停止更新。");
            } catch (IOException error) {
                readError = error;
                throw error;
            }
            out.getFD().sync();
        } catch (Cancelled | Failure e) {
            throw e;
        } catch (IOException error) {
            if (error == readError) throw error;
            throw diskFailure(part.getParentFile(), size - offset, error);
        }
    }

    private static long available(File parent) {
        try { return parent.getUsableSpace(); }
        catch (SecurityException unsupported) { return 0; }
    }

    private static Failure diskFailure(File parent, long needed, Throwable cause) {
        long free = available(parent);
        if (free > 0 && free < needed)
            return new Failure("存储空间不足，请清理空间后重试。");
        return new Failure("无法保存安装包，请检查设备的可用存储空间。", true, cause);
    }

    private static void download(int code, long size, File part, Progress observer) throws IOException {
        for (int attempt = 1; attempt <= 3; attempt++) {
            check(observer, (int)(part.length() * 99 / size));
            try {
                transfer(code, size, part, observer);
                return;
            } catch (Cancelled | Failure e) {
                throw e;
            } catch (javax.net.ssl.SSLException e) {
                throw new Failure("无法建立安全连接，请检查设备日期、时间和网络。", false, e);
            } catch (IOException e) {
                // Never treat an interrupted or unverified final byte as a complete transfer.
                if (attempt == 3 || part.length() >= size)
                    throw new Failure("下载连接中断，请检查网络后重试。", false, e);
                try {
                    Thread.sleep(400L * attempt);
                } catch (InterruptedException stop) {
                    Thread.currentThread().interrupt();
                    throw new Cancelled();
                }
            }
        }
    }

    static void fetch(int code, long size, String sha256, File target, Progress observer) throws IOException {
        if (code <= 0 || size <= 0 || size > APK_LIMIT || sha256 == null || !sha256.matches("[0-9A-Fa-f]{64}"))
            throw new Failure("安装包版本、大小或校验信息无效。");
        byte[] expected = new byte[32];
        for (int i = 0; i < expected.length; i++)
            expected[i] = (byte)Integer.parseInt(sha256.substring(i * 2, i * 2 + 2), 16);

        check(observer, 0);
        File dest = target.getAbsoluteFile();
        File parent = dest.getParentFile();
        if (parent == null) throw new Failure("安装包保存路径无效。");
        File part = null;
        try {
            // Use java.io for older TV firmware without a fully functional NIO file provider.
            if (!parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory())
                throw diskFailure(parent, size, null);
            File canonical = new File(parent.getCanonicalFile(), dest.getName());
            if (canonical.equals(dest.getCanonicalFile()) && matches(dest, size, expected, observer, 0)) {
                check(observer, 100);
                return;
            }
            long free = available(parent);
            if (free > 0 && free < size) throw new Failure("存储空间不足，请清理空间后重试。");
            part = File.createTempFile(".cloudhop-", ".part", parent);
            download(code, size, part, observer);
            check(observer, 100);
            if (!matches(part, size, expected, observer, 100))
                throw new Failure("安装包内容与发布版本不符，已停止安装，请重新检查更新。");
            check(observer, 100);
            // Same directory on Android. Never delete the previous APK on a failed rename.
            if (!part.renameTo(dest)) throw diskFailure(parent, 0, null);
        } catch (Cancelled | Failure e) {
            throw e;
        } catch (IOException | SecurityException e) {
            throw diskFailure(parent, size, e);
        } finally {
            if (part != null && part.exists()) part.delete();
        }
    }
}
