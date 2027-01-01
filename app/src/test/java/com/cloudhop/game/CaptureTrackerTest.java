package com.cloudhop.game;

import com.cloudhop.game.BodyMotionTest.Player;

/** Exercise the raw camera-side game-state reports without Android or a live camera. */
public final class CaptureTrackerTest {
    private final CaptureTracker tracker = new CaptureTracker();
    private final int interval;
    private long now = 10000;

    CaptureTrackerTest(int ms) { interval = ms; }
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private BodyMotion.Result hold(String state, Player player, long ms) {
        long stop = now + ms;
        BodyMotion.Result r;
        do {
            now += interval;
            if (state != null) tracker.gameState(state, now);
            r = tracker.update(player.p, now, player.aspect);
        } while (now < stop);
        return r;
    }
    private static boolean ready(BodyMotion.Result r) {
        return r.calibrated && r.pose.equals("STAND") && r.gait == Gait.IDLE;
    }
    private void simulate() {
        Player first = new Player();
        Player moved = new Player().shift(.155f);
        Player smaller = new Player(.75f,.46f,1).shift(.32f);
        check(ready(hold("MENU",first,1800)), "ordinary initial calibration");
        check(ready(hold("WAIT",first,2800)), "repeated WAIT must not reset stable player");
        hold("MENU",first,500);
        Player slight = new Player().shift(.052f);
        BodyMotion.Result refreshed = hold("WAIT",slight,1900);
        check(ready(refreshed) && Math.abs(refreshed.displacement)<.006f, "realign floor even if standing");
        check(!ready(hold("TASK DUCK",moved,2400)), "no resetting a live obstacle");
        check(!ready(hold("WAIT",moved,200)), "do not accept a short shift");
        check(!ready(hold(null,moved,2100)), "stale WAIT must expire");
        check(ready(hold("WAIT",moved,2600)), "stationary player at a new position");
        check(ready(hold("COUNT",moved,1500)), "countdown retains new baseline");
        check(!ready(hold("TASK DUCK",first.duck(),2200)), "crouching never becomes neutral mid-task");
        check(!ready(hold("WAIT",first,2800)), "held squat cannot start the game");
        check(!ready(hold("WAIT",new Player().up(0),2700)), "raised hand is not a neutral stance");
        check(!ready(hold("WAIT",new Player().leg(0),2200)), "one raised leg cannot start the game");
        Player occluded = new Player();
        occluded.p[16][2] = 0;
        check(!ready(hold("WAIT",occluded,2800)), "both feet required");
        check(ready(hold("WAIT",smaller,3400)), "different player or camera distance");
        check(hold("TASK HAND_R",new Player(.75f,.46f,1).up(1).shift(.32f),800).pose.equals("HAND_R"),
                "gestures after a new calibration");
        tracker.reset();
        check(!ready(hold("WAIT",moved,300)), "manual reset still collects samples");
        check(ready(hold("WAIT",moved,1750)), "calibration survives frequent WAIT");
        check(!ready(hold("TASK STAND",new Player().shift(-.065f),2400)), "no auto-neutral on a standing gate");
    }
    public static void main(String[] args) {
        for(int ms:new int[]{33,70,125,240})new CaptureTrackerTest(ms).simulate();
        System.out.println("Camera calibration checks passed for new player, new position, stale WAIT, occlusion and held gestures");
    }
}
