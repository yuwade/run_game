package com.cloudhop.game;

/** Camera restart timing. Both timestamps are elapsed realtime in milliseconds. */
final class CameraRetry {
    private static final long STALL_MS = 1600, START_MS = 4000, MAX_DELAY_MS = 12800;
    private long startup = -1, lastAttempt = -1, delay = STALL_MS;

    void reset() {
        startup = lastAttempt = -1;
        delay = STALL_MS;
    }

    /** Each true result reserves one restart, even if its callback is asynchronous. */
    boolean retry(long now, long lastFrame, String guidance) {
        if (now < lastFrame || guidance == null) return false;
        if ("START".equals(guidance)) {
            // Repeated opening notifications are not new frames. Give each attempt
            // one startup window without letting notifications postpone it forever.
            if (startup < 0) startup = Math.max(lastFrame, lastAttempt);
            if (now - startup < START_MS) return false;
        } else {
            startup = -1;
            if ("PERMISSION".equals(guidance)) return false;
            if (!"ERROR".equals(guidance)) {
                // A fresh inference is recovery, even if no person is in the frame.
                if (lastFrame >= lastAttempt) reset();
                return false;
            }
            if (now - lastFrame < STALL_MS) return false;
        }
        if (lastAttempt >= 0 && now - lastAttempt < delay) return false;
        lastAttempt = now;
        startup = -1;
        delay = Math.min(MAX_DELAY_MS, delay * 2);
        return true;
    }
}
