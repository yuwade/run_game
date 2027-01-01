package com.cloudhop.game;

/** Runs on the camera worker. The game explicitly requests a neutral stance in WAIT. */
final class CaptureTracker {
    private BodyMotion tracker = new BodyMotion();
    private BodyMotion candidate, resized;
    private long waitingSince = -1;
    private boolean checked,classic;
    private volatile long waitUntil;

    // Called by the UI thread on game reports, never from the displayed hint
    // (which can also show WAIT when a running game briefly loses the player).
    void gameState(String state, long now) {
        waitUntil = "WAIT".equals(state) ? now + 700 : 0;
    }

    void reset() {
        tracker.reset();
        candidate = resized = null;
        waitingSince = -1;
    }

    BodyMotion.Result update(float[][] points, long now, float aspect) {
        return update(points,now,aspect,false);
    }

    BodyMotion.Result update(float[][] points, long now, float aspect, boolean classicMode) {
        // Profile changes run on the camera worker. Never carry a relaxed
        // standing baseline over to a game that scores individual limbs.
        if(classic!=classicMode){
            classic=classicMode;
            tracker=new BodyMotion(classic);
            candidate=resized=null;
            waitingSince=-1;
        }
        // Don't let a sustained change in the player's distance trigger a
        // gate. Keep the old calibration if the player immediately returns.
        if(tracker.newStandingScale(points)){
            if(resized==null)resized=new BodyMotion(true);
            BodyMotion.Result frame=resized.update(points,now,aspect);
            if(frame.calibrated&&"STAND".equals(frame.pose)&&frame.gait==Gait.IDLE){
                tracker=resized;
                candidate=resized=null;
                waitingSince=-1;
            }
            return frame;
        }
        resized=null;
        BodyMotion.Result current = tracker.update(points, now, aspect);
        if (now >= waitUntil || !current.calibrated) {
            waitingSince = -1;
            candidate = null;
            return current;
        }
        if (waitingSince < 0) {
            waitingSince = now;
            checked = false;
        }
        boolean upright = "STAND".equals(current.pose) && current.gait == Gait.IDLE;
        // A small camera shift can still classify as STAND while putting the
        // feet below the old floor. Refresh once during the usual starting hold.
        if (current.gait != Gait.IDLE) {
            candidate = null;
            return current;
        }
        if (candidate == null) {
            if ((upright && checked) || now - waitingSince < 250) return current;
            candidate = new BodyMotion(classic);
        }
        // Keep the old baseline until a full, steady standing sample passes
        // the normal calibration checks at the player's new position and size.
        BodyMotion.Result fresh = candidate.update(points, now, aspect);
        if (fresh.calibrated && "STAND".equals(fresh.pose) && fresh.gait == Gait.IDLE) {
            tracker = candidate;
            checked = true;
            candidate = null;
            waitingSince = now;
            return fresh;
        }
        return upright ? current : fresh;
    }
}
