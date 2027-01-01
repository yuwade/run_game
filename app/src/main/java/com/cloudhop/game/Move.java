package com.cloudhop.game;

/** Left and right are always the player's own, also in the mirrored demonstration. */
enum Move {
    STAND("站立", "双脚并拢，双手自然下垂"),
    HAND_L("举左手", "左手举过头顶"),
    HAND_R("举右手", "右手举过头顶"),
    HAND_BOTH("双手举起", "两手同时举过头顶"),
    STAR("分腿平举", "双腿分开，双臂水平展开"),
    BEND_L("向左侧弯", "向左弯腰 90°，量力而行"),
    BEND_R("向右侧弯", "向右弯腰 90°，量力而行"),
    LEG_L("抬左腿", "抬起左膝，双手放下"),
    LEG_R("抬右腿", "抬起右膝，双手放下"),
    HAND_L_LEG_R("左手＋右腿", "举左手，同时抬右膝"),
    HAND_R_LEG_L("右手＋左腿", "举右手，同时抬左膝"),
    HAND_L_LEG_L("左手＋左腿", "举左手，同时抬左膝"),
    HAND_R_LEG_R("右手＋右腿", "举右手，同时抬右膝"),
    JUMP("跳跃", "双脚同时离地"),
    DUCK("下蹲", "屈膝蹲下，身体降低");

    final String label;
    final String hint;

    Move(String label, String hint) {
        this.label = label;
        this.hint = hint;
    }

    static Move parse(String name) {
        if (name == null) return null;
        for (Move move : ALL) if (move.name().equals(name)) return move;
        return null;
    }
    private static final Move[] ALL = values();
}
