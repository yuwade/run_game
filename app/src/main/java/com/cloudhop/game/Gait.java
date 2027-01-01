package com.cloudhop.game;

/** Forward motion is independent of the pose used to unlock an obstacle. */
enum Gait {
    IDLE("停步",0f), WALK("走路",.78f), RUN("跑步",1f);
    final String label;
    final float pace;
    Gait(String label,float pace){this.label=label;this.pace=pace;}

    static Gait parse(String token){
        if("WALK".equals(token))return WALK;
        if("RUN".equals(token))return RUN;
        return IDLE;
    }
}
