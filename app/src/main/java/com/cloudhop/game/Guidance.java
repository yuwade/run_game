package com.cloudhop.game;

/** Only known gesture and state codes cross the LAN. Peer text is never shown verbatim. */
final class Guidance {
    static final String MODES = "在电视或游戏手机上选经典跑酷、限时挑战、动作通关，或在电视选极速闯关";

    static String capturePose(String pose, boolean calibrated) {
        if (!calibrated || "LOST".equals(pose)) return "LOST";
        return "OTHER".equals(pose) || Move.parse(pose) != null ? pose : "LOST";
    }

    static Gait captureGait(String pose, Gait observed) {
        return observed == null || capturePose(pose, true).equals("LOST") ? Gait.IDLE : observed;
    }

    static String packet(String pose, int leaps, String guidance, Gait gait) {
        String current = capturePose(pose, true);
        return "P " + current + " " + leaps + " " + guidance + " " + captureGait(current, gait).name();
    }

    static String code(String hint) {
        switch(hint) {
            case "请正对镜头站直，双膝保持平齐": return "KNEES";
            case "请站直，让肩膀、膝盖和双脚入镜": return "LEGS";
            case "请正对镜头站直，双手自然下垂": return "UPRIGHT";
            case "请让双手和双脚都入镜": return "LIMBS";
            case "请站直，让头和双脚都入镜": return "FEET";
            case "请稍微靠近镜头": return "NEAR";
            case "请移到画面中央": return "CENTER";
            case "保持站立，正在校准": return "CAL";
            case "请在画面中央站直，等待自动校准": return "RESET";
            case "正在启动相机": return "START";
            case "模型加载失败，正在自动重试":
            case "无法使用相机，请检查授权或切换镜头":
            case "相机中断，正在自动重试":
            case "识别中断，正在自动重试": return "ERROR";
            default: return "FRAME";
        }
    }

    private static Move task(String state) {
        if (state.startsWith("ASSIST ")) return Move.parse(state.substring(7));
        return state.startsWith("TASK ") ? Move.parse(state.substring(5)) : null;
    }

    static String gameSignal(String value) {
        switch (value) {
            case "MENU": case "WAIT": case "COUNT": case "STEP": case "CLEAR":
            case "AUTO_COUNT": case "AUTO_CLEAR": case "AUTO_DONE":
            case "ASSIST_CLEAR":
            case "DONE": case "END": case "PAUSE": return value;
            default: return task(value) == null ? "" : value;
        }
    }

    static String visibleState(String remote, long ageMs, String pose) {
        // LAN heartbeats can survive a stalled game. Expire the task independently.
        if (ageMs < 0 || ageMs >= 700) return "";
        if (pose.equals("LOST") && (remote.startsWith("AUTO_") || remote.equals("ASSIST_CLEAR")
                || remote.equals("STEP") || remote.equals("CLEAR")
                || remote.equals("DONE") || remote.equals("COUNT") || task(remote) != null)) return "WAIT";
        return remote;
    }

    static String targetLabel(String state) {
        switch (state) {
            case "MENU": return "选择模式";
            case "WAIT": return "保持站立";
            case "AUTO_COUNT": case "COUNT": return "准备开始";
            case "AUTO_CLEAR": return "动作正确";
            case "ASSIST_CLEAR": return "自动过障";
            case "AUTO_DONE": return "已通过";
            case "STEP": return "原地踏步";
            case "CLEAR": return "踏步过关";
            case "DONE": return "正在通过";
            case "END": return "本局结束";
            case "PAUSE": return "已暂停";
            default:
                Move move = task(state);
                return move != null ? move.label : "等待同步";
        }
    }

    static String poseLabel(String pose, String guidance) {
        if (pose.equals("OTHER")) return "未匹配";
        Move move = pose.equals("LOST") ? null : Move.parse(pose);
        if (move != null) return move.label;
        switch (guidance) {
            case "PERMISSION": return "等待授权";
            case "ERROR": return "相机异常";
            case "START": return "启动相机";
            case "CAL": return "正在校准";
            default: return "等待入镜";
        }
    }

    static String captureTip(String game, String pose, String cameraHint) {
        return captureTip(game,pose,cameraHint,false);
    }

    static String captureTip(String game, String pose, String cameraHint, boolean automatic) {
        if (game.equals("MENU")) return MODES;
        if (pose.equals("LOST")) {
            if ("请让双手和双脚都入镜".equals(cameraHint)) return "手脚都要入镜，头顶和两侧留出空间";
            return cameraHint;
        }
        switch (game) {
            case "WAIT": return "先站直校准，双手自然下垂，等候倒计时";
            case "AUTO_COUNT": return "倒计时结束后自动前行";
            case "AUTO_CLEAR": return "动作正确，正在自动穿过障碍";
            case "ASSIST_CLEAR": return automatic ? "已自动放行，正在穿过障碍" : "已自动放行，请继续迈步通过障碍";
            case "AUTO_DONE": return "已通过，准备下一个动作";
            case "COUNT": return "倒计时结束后，原地踏步或跑步";
            case "STEP": return "双脚交替轻抬，原地踏步或跑步";
            case "CLEAR": return "动作已完成，原地踏步或跑步通过障碍";
            case "DONE": return "继续原地踏步或跑步，保持前进";
            case "END": return "请在游戏端选择下一局";
            case "PAUSE": return "请在游戏端继续游戏";
            case "": return "保持全身入镜，头顶和两侧留出举手、平举的空间";
            default:
                Move target = task(game);
                if (target == null) return "看向游戏画面，跟随提示做动作";
                if (game.startsWith("ASSIST ")) {
                    return (automatic ? "" : "继续迈步，") + "到达障碍时会自动通过，也可提前模仿";
                }
                return target.name().equals(pose) ? "已识别目标动作，等待判定" : (automatic ? target.hint : "可停步做动作 · " + target.hint);
        }
    }

    static String message(String code) {
        switch(code) {
            case "KNEES":return "请正对镜头站直，双膝保持平齐";
            case "LEGS":return "请站直，让肩膀、膝盖和双脚入镜";
            case "UPRIGHT":return "请正对镜头站直，双手自然下垂";
            case "LIMBS":return "请让双手和双脚都入镜";
            case "NEAR":return "请向镜头靠近一点";
            case "CENTER":return "请站在镜头正前方";
            case "CAL":return "正在校准，请保持站立";
            case "RESET":return "请在画面中央站直，等待自动校准";
            case "START":return "采集手机正在打开相机";
            case "PERMISSION":return "请在采集手机上允许使用相机";
            case "ERROR":return "采集手机正在重试，请检查相机权限";
            case "FEET":return "请站直，让头和双脚都入镜";
            default:return "请站在画面中央，让全身入镜";
        }
    }
}
