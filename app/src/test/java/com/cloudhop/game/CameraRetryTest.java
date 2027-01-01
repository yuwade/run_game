package com.cloudhop.game;

/** Offline tests using the same monotonic milliseconds as the camera watchdog. */
public final class CameraRetryTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void stalled() {
        CameraRetry retry = new CameraRetry();
        check(!retry.retry(550, 0, "ERROR"), "report tracking loss before reopening");
        check(!retry.retry(1599, 0, "ERROR"), "short stall");
        check(retry.retry(1600, 0, "ERROR"), "first restart");
        check(!retry.retry(1600, 0, "ERROR"), "one attempt per deadline");
        for (long now = 1690; now < 4800; now += 90)
            check(!retry.retry(now, 0, "ERROR"), "90 ms pulse must not queue restarts");
        check(retry.retry(4800, 0, "ERROR"), "second restart");
        check(!retry.retry(11199, 0, "ERROR"), "backoff 6.4 seconds");
        check(retry.retry(11200, 0, "ERROR"), "third restart");
        for (long due = 24000; due <= 49600; due += 12800) {
            check(!retry.retry(due - 1, 0, "ERROR"), "early retry at cap");
            check(retry.retry(due, 0, "ERROR"), "bounded backoff");
        }
    }

    private static void starting() {
        CameraRetry retry = new CameraRetry();
        for (long now = 5000; now < 9000; now += 90)
            check(!retry.retry(now, now, "START"), "allow slow startup");
        check(retry.retry(9000, 9000, "START"), "repeated START cannot extend startup");
        check(!retry.retry(9090, 9050, "START"), "new attempt launching");
        check(!retry.retry(10900, 9200, "ERROR"), "explicit failure retains backoff");
        check(retry.retry(12200, 9200, "ERROR"), "retry explicit failure");
        check(!retry.retry(12290, 12200, "START"), "second relaunch");
        check(!retry.retry(16290, 12200, "ERROR"), "startup timeout cannot clear longer backoff");
        check(retry.retry(18600, 12200, "ERROR"), "retry after startup timeout");
        retry.reset();
        check(!retry.retry(23000, 20000, "START"), "fresh startup window");
        check(retry.retry(24050, 20000, "ERROR"), "timeout already converted to ERROR");
    }

    private static void recovery() {
        CameraRetry retry = new CameraRetry();
        check(!retry.retry(60000, 0, "PERMISSION"), "no permission");
        check(!retry.retry(60900, 61000, "ERROR"), "future timestamp");
        check(retry.retry(62600, 61000, "ERROR"), "permission granted, camera failed");
        check(!retry.retry(62700, 62700, "FRAME"), "recovered frame");
        check(retry.retry(64300, 62700, "ERROR"), "normal delay after recovery");
        check(!retry.retry(64400, 64400, "CAL"), "calibration frames are valid");
        check(retry.retry(66000, 64400, "ERROR"), "normal delay after calibration");
        retry.reset();
        check(retry.retry(67700, 66100, "ERROR"), "resume resets history");
        check(!retry.retry(69000, 69000, "ERROR"), "new error callback");
        check(!retry.retry(70599, 69000, "ERROR"), "both cooldown and last frame matter");
        check(retry.retry(70900, 69000, "ERROR"), "both deadlines reached");
    }

    public static void main(String[] args) {
        stalled();
        starting();
        recovery();
        System.out.println("Camera retry checks passed for startup, stalls, backoff and recovery");
    }
}
