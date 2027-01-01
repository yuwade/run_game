package com.cloudhop.game;

import java.util.Random;
import static com.cloudhop.game.Move.*;

/** A matching pose can open a gate early. Score only on crossing, including assisted gates. */
final class Runner {
    enum Mode {
        CHALLENGE(true,"限时挑战","challenge_best"),
        UNTIMED(false,"动作通关","untimed_best"),
        CLASSIC(true,"经典跑酷","classic_best");

        final boolean timed;
        final String label, key, assistedKey;
        Mode(boolean timed,String label,String key) {
            this.timed=timed;
            this.label=label;
            this.key=key;
            this.assistedKey=key+"_assisted";
        }
    }
    interface Events { void onEvent(String name); }
    private static final Move[] LESSON = {
        HAND_L, HAND_R, HAND_BOTH, DUCK, STAND, JUMP, STAR, LEG_L, LEG_R,
        BEND_L, BEND_R, HAND_L_LEG_R, HAND_R_LEG_L, HAND_L_LEG_L, HAND_R_LEG_R
    };
    private static final float FAR=1160, STOP=125, EXIT=-212, FLIGHT=1.04f;
    private static final float LEAD=190, CROSS=.56f, FINISH=1.02f;
    static final class Gate {
        final Move move;
        final float window;
        float z=FAR, time, held;
        boolean open, assisted;
        float crossing;
        private float launch;
        Gate(Move move, float window){this.move=move;this.window=window;}
        float remaining(){return Math.max(0,window-time);}
        boolean approaching(){return z>FAR;}
        float approachProgress(){return Math.max(0,Math.min(1,(FAR+LEAD-z)/LEAD));}
        boolean waiting(){return !open && time>=window;}
        boolean passed(){return crossing>=CROSS;}
        float holdGoal(){return move==STAND?.72f:move==DUCK?.12f:.23f;}
        float progress(){return open?1:Math.min(1,held/holdGoal());}
        String signal(){
            if(approaching())return "STEP";
            if(!open)return "TASK "+move.name();
            return passed()?"DONE":"CLEAR";
        }
    }
    private final Events events;
    private final Random random=new Random();
    private final Move[] order=LESSON.clone();
    private int cursor;
    private float duckTime, rest;
    private long firstMatch=-1,lastMatch=-1;
    private boolean motion;
    private boolean automatic, autoPass;
    Gate gate;
    float distance, flight, height, stride, elapsed;
    int score;
    boolean failed;
    Gait gait=Gait.IDLE;
    Mode mode=Mode.CHALLENGE;

    Runner(Events events){this.events=events;}
    void reset(Mode mode,boolean motion) {
        reset(mode,motion,false);
    }
    void reset(Mode mode,boolean motion,boolean automatic) {
        reset(mode,motion,automatic,false);
    }
    void reset(Mode mode,boolean motion,boolean automatic,boolean autoPass) {
        this.mode=mode;
        this.autoPass=autoPass&&(mode==Mode.CLASSIC||mode==Mode.UNTIMED);
        this.motion=motion;
        this.automatic=motion&&automatic;
        gait=needsSteps()?Gait.IDLE:Gait.RUN;
        score=cursor=0;
        failed=false;
        elapsed=flight=height=distance=duckTime=stride=rest=0;
        System.arraycopy(LESSON,0,order,0,LESSON.length);
        spawn();
    }
    boolean needsSteps(){return motion&&!automatic;}
    boolean autoPass(){return autoPass;}
    String signal(){
        if(autoPass&&!gate.approaching()&&!gate.open)return "ASSIST "+gate.move.name();
        if(gate.assisted&&!gate.passed())return "ASSIST_CLEAR";
        if(automatic&&gate.open)return gate.passed()?"AUTO_DONE":"AUTO_CLEAR";
        return gate.signal();
    }
    int level(){return 1+Math.min(6,(int)(elapsed/30));}
    private Move nextMove(){
        if(mode==Mode.CLASSIC)return score%2==0?DUCK:JUMP;
        if(cursor==order.length){
            for(int i=order.length-1;i>0;i--){
                int j=random.nextInt(i+1);
                Move temp=order[i];order[i]=order[j];order[j]=temp;
            }
            if(order[0]==gate.move){
                Move temp=order[0];order[0]=order[1];order[1]=temp;
            }
            cursor=0;
        }
        return order[cursor++];
    }
    private void spawn(){
        gate=new Gate(nextMove(),6f-(level()-1)*.5f);
        if(needsSteps())gate.z+=LEAD;
        breakHold();
    }
    boolean moving(){return gait!=Gait.IDLE&&!gate.waiting()&&!failed;}
    boolean ducking(){return flight<=0&&duckTime>0;}
    void breakHold(){
        firstMatch=lastMatch=-1;
        if(gate!=null)gate.held=0;
    }
    boolean needsStillness(){
        switch(gate.move){
        case STAND:case LEG_L:case LEG_R:case HAND_L_LEG_L:case HAND_R_LEG_R:
        case HAND_L_LEG_R:case HAND_R_LEG_L:return true;
        default:return false;
        }
    }
    // Walking often looks like a single raised leg in one frame. A planted
    // posture must be observed separately from the alternating steps.
    void sample(Move pose,boolean jumped,long nowMs,Gait gait){
        if(failed||gate.open||gate.approaching())return;
        if(jumped&&flight<=0){flight=FLIGHT;duckTime=0;events.onEvent("jump");}
        if(!jumped&&pose==DUCK&&flight<=0){
            if(!ducking())events.onEvent("duck");
            duckTime=.34f;
        }
        if(gate.move==JUMP){
            if(jumped)unlock();
            return;
        }
        if(jumped||pose!=gate.move||(needsStillness()&&gait!=Gait.IDLE)){
            breakHold();
            return;
        }
        if(firstMatch<0||nowMs-lastMatch>380||nowMs<lastMatch)firstMatch=nowMs;
        lastMatch=nowMs;
        gate.held=(nowMs-firstMatch)*.001f;
        if(gate.held>=gate.holdGoal())unlock();
    }
    void practice(Move choice){
        if(motion||failed||gate.open||choice!=gate.move)return;
        if(choice==JUMP)events.onEvent("jump");
        if(choice==DUCK)events.onEvent("duck");
        unlock();
    }
    private void unlock(){
        gate.open=true;
        gate.launch=gate.z;
    }
    private void assist(){
        gate.assisted=true;
        unlock();
        // The ordinary crossing animation supplies the crouch or jump. Don't
        // repeat the cue if the player just started the same action.
        if(gate.move==DUCK&&!ducking())events.onEvent("duck");
        if(gate.move==JUMP&&flight<=0)events.onEvent("jump");
    }
    void step(float dt,Gait input) {
        if(failed)return;
        // Apply the setting to travel only. sample() always sees the physical gait.
        gait=needsSteps()?input:Gait.RUN;
        duckTime=Math.max(0,duckTime-dt);
        flight=Math.max(0,flight-dt);
        float t=flight/FLIGHT;
        height=4*174*t*(1-t);
        if(!moving())return;
        elapsed+=dt;
        float travel=dt*gait.pace;
        // The crossing animation can accelerate a gate from any launch depth.
        // Keep the scenery at the player's pace through every phase.
        float advance=travel*(FAR-STOP)/gate.window;
        distance+=advance;
        stride+=travel*(11+.62f*level());
        if(gate.approaching()){
            gate.z=Math.max(FAR,gate.z-advance);
        }else if(!gate.open){
            gate.time=Math.min(gate.window,gate.time+travel);
            gate.z=FAR-(FAR-STOP)*gate.time/gate.window;
            if(gate.waiting()){
                if(autoPass)assist();
                else if(mode.timed){
                    failed=true;
                    events.onEvent("crash");
                }
            }
        }else if(gate.crossing<FINISH){
            // Align the crossing pose with the obstacle even after a long
            // stationary hold. Crossing does not require jumping a second time.
            boolean wasAcross=gate.passed();
            gate.crossing=Math.min(FINISH,gate.crossing+travel);
            float f=gate.crossing;
            gate.z=f<CROSS?gate.launch*(1-f/CROSS):EXIT*(f-CROSS)/(FINISH-CROSS);
            if(gate.move==DUCK){flight=height=0;duckTime=.12f;}
            if(gate.move==JUMP){
                flight=FLIGHT-f;
                t=flight/FLIGHT;
                height=4*174*t*(1-t);
            }
            if(!wasAcross&&gate.passed()){
                score++;
                events.onEvent("score");
            }
        }else{
            rest+=travel;
            if(rest>=Math.max(.55f,1.55f-.16f*(level()-1))){rest=0;spawn();}
        }
    }
}
