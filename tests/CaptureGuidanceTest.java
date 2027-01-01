package com.cloudhop.game;

/** JVM checks for camera cues. No Android instance, real camera or network needed. */
public final class CaptureGuidanceTest {
    private static void check(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }

    private static void gaitMessages() {
        for (Gait gait : Gait.values()) {
            for (String pose : new String[]{"STAND", "OTHER", "HAND_L", "LEG_R", "DUCK", "JUMP"}) {
                String wire = Guidance.packet(pose, 3, "FRAME", gait);
                check(wire.equals("P " + pose + " 3 FRAME " + gait.name()), "independent gait " + wire);
            }
            String calibrating = Guidance.capturePose("STAND", false);
            check(Guidance.packet(calibrating, 1, "CAL", gait).equals("P LOST 1 CAL IDLE"), "reset");
            check(Guidance.packet("LOST", 1, "ERROR", gait).equals("P LOST 1 ERROR IDLE"), "camera error");
            check(Guidance.packet("unknown", 1, "FRAME", gait).equals("P LOST 1 FRAME IDLE"), "bad pose");
        }
        check(Guidance.packet("STAND", 0, "FRAME", null).equals("P STAND 0 FRAME IDLE"), "missing gait");
        for (String state : new String[]{"COUNT", "STEP", "CLEAR", "DONE"}) {
            check(Guidance.visibleState(state, 1, "LOST").equals("WAIT"), "lost " + state);
            check(Guidance.visibleState(state, 700, "STAND").isEmpty(), "expired " + state);
            check(Guidance.captureTip(state, "LOST", "等待校准").equals("等待校准"), "calibrate first");
            check(Guidance.captureTip(state, "STAND", "").contains("原地踏步或跑步"), "step cue " + state);
        }
        for (String state : new String[]{"AUTO_COUNT", "AUTO_CLEAR", "AUTO_DONE"}) {
            check(Guidance.gameSignal(state).equals(state),"automatic game status");
            check(Guidance.visibleState(state, 1, "LOST").equals("WAIT"), "lost " + state);
            check(Guidance.visibleState(state, 700, "STAND").isEmpty(), "expired " + state);
            check(!Guidance.captureTip(state,"STAND","",true).contains("步"),"auto cue");
            check(!Guidance.targetLabel(state).contains("步"),"auto label");
        }
        check(!Guidance.captureTip("TASK DUCK","STAND","",true).contains("停步"),"auto task");
        check(!Guidance.message("ERROR").contains("点"),"hands-free recovery");
        check(Guidance.captureTip("WAIT", "STAND", "").contains("站直校准"), "stand first");
        check(Guidance.captureTip("TASK DUCK", "STAND", "").contains("停步"), "may stop for pose");
        check(Guidance.targetLabel("STEP").equals("原地踏步"), "step to move");
        check(Guidance.targetLabel("CLEAR").equals("踏步过关"), "resume crossing");
    }

    private static void assistMessages() {
        String count = Guidance.captureTip("AUTO_COUNT", "STAND", "", true);
        check(count.contains("自动前行") && !count.contains("动作"), "neutral countdown");
        for (Move move : Move.values()) {
            String state = "ASSIST " + move.name();
            check(Guidance.gameSignal(state).equals(state), "valid assisted target " + move);
            check(Guidance.targetLabel(state).equals(move.label), "assisted target label " + move);
            check(Guidance.visibleState(state, 699, "OTHER").equals(state), "fresh assisted target");
            check(Guidance.visibleState(state, 700, "OTHER").isEmpty(), "expired assisted target");
            check(Guidance.visibleState(state, 1, "LOST").equals("WAIT"), "lost assisted target");
            for (boolean automatic : new boolean[]{false, true}) {
                for (String pose : new String[]{"OTHER", move.name()}) {
                    String tip = Guidance.captureTip(state, pose, "", automatic);
                    check(tip.contains("到达") && tip.contains("自动通过") && tip.contains("提前模仿"),
                            "optional pose before reaching obstacle " + move);
                    check(tip.contains("迈步") == !automatic, "assisted movement cue " + move);
                }
                check(Guidance.captureTip(state, "LOST", "请入镜", automatic).equals("请入镜"),
                        "lost tracking takes priority over assist");
            }
        }
        String clear = "ASSIST_CLEAR";
        check(Guidance.gameSignal(clear).equals(clear), "assisted crossing");
        check(Guidance.visibleState(clear, 699, "STAND").equals(clear), "fresh assisted crossing");
        check(Guidance.visibleState(clear, 700, "STAND").isEmpty(), "stale assisted crossing");
        check(Guidance.visibleState(clear, 1, "LOST").equals("WAIT"), "lost assisted crossing");
        check(Guidance.targetLabel(clear).equals("自动过障"), "automatic pass is not a pose match");
        for (boolean automatic : new boolean[]{false, true}) {
            String tip = Guidance.captureTip(clear, "STAND", "", automatic);
            check(tip.contains("自动放行") && !tip.contains("动作正确"), "assist distinct from early match");
            check(tip.contains("迈步") == !automatic, "assisted crossing locomotion");
            check(Guidance.captureTip(clear, "LOST", "请入镜", automatic).equals("请入镜"),
                    "lost tracking takes priority during crossing");
        }
        check(Guidance.captureTip("AUTO_CLEAR", "DUCK", "", true).contains("动作正确"), "early pose match");
        for (String bad : new String[]{"ASSIST", "ASSIST ", "ASSIST  DUCK", "ASSIST DUCK extra", "ASSIST duck",
                "ASSIST OTHER", "ASSIST LOST", "ASSIST RUN", "ASSIST CLEAR", "ASSIST_CLEAR DUCK", "ASSIST_DONE"}) {
            check(Guidance.gameSignal(bad).isEmpty(), "reject malformed assist " + bad);
        }
    }

    public static void main(String[] args) {
        gaitMessages();
        assistMessages();
        String[] gestures = {"STAND", "HAND_L", "HAND_R", "HAND_BOTH", "STAR",
                "BEND_L", "BEND_R", "LEG_L", "LEG_R", "HAND_L_LEG_R", "HAND_R_LEG_L",
                "HAND_L_LEG_L", "HAND_R_LEG_R", "JUMP", "DUCK"};
        for (String pose : gestures) {
            String task = "TASK " + pose;
            check(Guidance.capturePose(pose, true).equals(pose), "camera " + pose);
            check(Guidance.capturePose(pose, false).equals("LOST"), "calibration " + pose);
            check(Guidance.gameSignal(task).equals(task), "task " + pose);
            check(Guidance.targetLabel(task).equals(Move.valueOf(pose).label), "target label " + pose);
            check(Guidance.poseLabel(pose, "FRAME").equals(Guidance.targetLabel(task)), "pose label " + pose);
            check(Guidance.visibleState(task, 699, pose).equals(task), "fresh " + pose);
            check(Guidance.visibleState(task, 700, pose).isEmpty(), "stale " + pose);
            check(Guidance.visibleState(task, 10, "LOST").equals("WAIT"), "lost camera " + pose);
        }
        for (String pose : new String[]{"LOST", "OTHER"}) {
            check(Guidance.capturePose(pose, true).equals(pose), "camera status " + pose);
            check(Guidance.gameSignal("TASK " + pose).isEmpty(), "not a valid target " + pose);
        }
        for (String state : new String[]{"WAIT", "MENU", "COUNT", "STEP", "CLEAR", "PAUSE", "DONE", "END"})
            check(Guidance.gameSignal(state).equals(state), "protocol " + state);
        for (String bad : new String[]{"TASK", "TASK ", "TASK  HAND_L", "TASK JUMP extra", "TASK duck", "TASK RUN", "STEP extra", "unknown"})
            check(Guidance.gameSignal(bad).isEmpty(), "unknown message " + bad);
        check(Guidance.capturePose("JUMP invalid", true).equals("LOST"), "malformed camera pose");
        check(Guidance.visibleState("DONE", 700, "STAND").isEmpty(), "old success");
        for (String pose : new String[]{"LOST", "STAND"}) {
            String menu = Guidance.captureTip("MENU", pose, "FRAME");
            check(menu.equals(Guidance.MODES) && menu.contains("电视") && menu.contains("手机")
                    && menu.contains("经典跑酷") && menu.contains("限时挑战") && menu.contains("动作通关"),
                    "all game modes before and after calibration");
        }
        for (int i = 0; i < 6; i++) {
            String move = i % 2 == 0 ? "DUCK" : "JUMP";
            String task = Guidance.gameSignal("TASK " + move);
            check(Guidance.targetLabel(task).equals(Move.valueOf(move).label), "classic gate " + i);
            check(Guidance.targetLabel("DONE").equals("正在通过"), "classic gate passed");
        }
        System.out.println("Capture guidance passed for 3 modes, 15 targets, 3 gaits and 2 tracking states");
    }
}
