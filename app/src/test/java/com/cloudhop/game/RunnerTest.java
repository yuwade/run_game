package com.cloudhop.game;

import java.util.EnumSet;
import static com.cloudhop.game.Move.*;
import static com.cloudhop.game.Gait.*;
import com.cloudhop.game.Runner.Mode;

public final class RunnerTest {
    private static void check(boolean condition,String message) {
        if(!condition)throw new AssertionError(message);
    }
    private int scores,crashes,jumps,ducks;
    private final Runner r=new Runner(this::event);
    private long now;
    private void event(String key) {
        if("score".equals(key))scores++;
        if("crash".equals(key))crashes++;
        if("jump".equals(key))jumps++;
        if("duck".equals(key))ducks++;
    }
    private void frame(float dt,Gait input) {
        float before=r.distance,window=r.gate.window;
        boolean stopped=r.failed||r.gate.waiting();
        r.step(dt,input);
        if(stopped||r.gait==IDLE){
            check(r.distance==before,"scenery drift at rest");
            return;
        }
        // A complete approach covers 1,035 course units in one gate window.
        // On a spawn frame the previous window still sets the current speed.
        float expected=dt*r.gait.pace*1035f/window;
        float actual=r.distance-before;
        check(actual>0&&Math.abs(actual-expected)<=Math.ulp(r.distance)+.00001f,
                "scenery speed changed with obstacle depth");
    }
    private void tick(float seconds,int fps,Gait gait) {
        for(int i=0;i<Math.round(seconds*fps);i++)frame(1f/fps,gait);
        now+=Math.round(seconds*1000);
    }
    private void match(Move move,Gait gait) {
        for(int i=0;i<=10;i++)r.sample(move,move==JUMP&&i==0,now+=90,gait);
    }
    private void stationary(float seconds,int fps) {
        Runner.Gate gate=r.gate;
        float d=r.distance,t=r.elapsed,z=gate.z,left=gate.remaining(),stride=r.stride,cross=gate.crossing;
        int score=r.score;
        tick(seconds,fps,IDLE);
        check(!r.moving()&&d==r.distance&&t==r.elapsed&&z==gate.z&&left==gate.remaining()
               &&stride==r.stride&&cross==gate.crossing&&score==r.score&&gate==r.gate&&!r.failed,
               "stationary drift in "+gate.signal());
    }
    private void approach(int fps,Gait gait) {
        check(r.gate.signal().equals("STEP"),"wait for steps");
        for(int i=0;i<fps*3&&r.gate.approaching();i++)frame(1f/fps,gait);
        check(r.gate.signal().equals("TASK "+r.gate.move.name()),"cue after motion");
        check(r.gate.remaining()==r.gate.window,"approach consumes no action time");
    }
    private void fullCourse(Mode mode,int fps){
        scores=crashes=0;
        r.reset(mode,true);
        check(r.mode==mode,"mode selection");
        Move last=null;
        float previous=7;
        for(int lap=0;lap<6;lap++){
            EnumSet<Move> seen=EnumSet.noneOf(Move.class);
            for(int i=0;i<15;i++){
                Runner.Gate g=r.gate;
                Move move=g.move;
                check(Move.parse(move.name())==move,"pose roundtrip");
                check(last!=move,"consecutive repeat "+move);
                if(mode==Mode.CLASSIC){
                    check(move==(r.score%2==0?DUCK:JUMP),"unexpected classic move "+move);
                    seen.add(move);
                }else check(seen.add(move),"repeat within lesson "+move);
                last=move;
                check(g.window<=previous&&g.window>=3&&g.window==6-(r.level()-1)*.5f,"window");
                previous=g.window;
                int prior=r.score;
                match(move,IDLE);
                r.practice(move);
                stationary(2,fps);
                check(!g.open&&r.score==prior,"no pose or button shortcut");
                approach(fps,i%2==0?WALK:RUN);
                for(Move other:Move.values())if(other!=move)match(other,IDLE);
                if(r.needsStillness()){
                    match(move,WALK);
                    match(move,RUN);
                    check(!g.open,"stride mistaken for a held pose");
                }
                r.sample(null,false,now+=90,IDLE);
                check(r.score==prior&&!g.open,"wrong pose opened "+move);
                tick(g.window-.25f,fps,RUN);
                stationary(8,fps);
                if(!mode.timed){
                    tick(2,fps,RUN);
                    check(g.waiting()&&!r.failed,"untimed must wait");
                    float d=r.distance,elapsed=r.elapsed;
                    tick(45,fps,WALK);
                    check(g.waiting()&&r.elapsed==elapsed&&r.distance==d,"wait must freeze");
                }
                if(move==JUMP){
                    r.sample(JUMP,false,now+=90,IDLE);
                    check(!g.open,"jump without takeoff");
                }
                match(move,IDLE);
                check(g.open&&g.signal().equals("CLEAR")&&r.score==prior,"pose unlocks only");
                stationary(5,fps);
                match(move,IDLE);
                tick(.22f,fps,RUN);
                stationary(3,fps);
                tick(.26f,fps,RUN);
                if(move==DUCK)check(r.ducking(),"under the bar");
                if(move==JUMP)check(r.height>145,"over boxes");
                check(r.score==prior,"score before crossing");
                tick(.14f,fps,RUN);
                check(g.passed()&&g.signal().equals("DONE")&&r.score==prior+1&&r.score==scores,"cross once");
                stationary(2,fps);
                match(move,IDLE);
                tick(.7f,fps,RUN);
                stationary(3,fps);
                for(int n=0;g==r.gate&&n<fps*4;n++)frame(1f/fps,WALK);
                check(g!=r.gate&&crashes==0&&r.score==prior+1,"one advance");
            }
            if(mode==Mode.CLASSIC)check(seen.equals(EnumSet.of(DUCK,JUMP)),"classic actions");
            else check(seen.size()==Move.values().length,"coverage");
        }
        check(previous==3&&r.level()==7,"difficulty cap");
    }
    private void automaticCourse(Mode mode,int fps) {
        scores=crashes=0;
        r.reset(mode,true,true);
        for(int i=0;i<15;i++){
            Runner.Gate gate=r.gate;
            check(!r.needsSteps()&&r.signal().equals("TASK "+gate.move.name()),"automatic skips STEP");
            r.practice(gate.move);
            check(!gate.open,"automatic still requires camera poses");
            float distance=r.distance;
            tick(.4f,fps,IDLE);
            check(r.distance>distance&&r.moving()&&gate.remaining()<gate.window,"auto from idle");
            if(!mode.timed){
                tick(9,fps,IDLE);
                distance=r.distance;
                tick(4,fps,IDLE);
                check(!r.failed&&gate.waiting()&&!r.moving()&&distance==r.distance,"wait for pose");
            }
            if(gate.move==JUMP) {
                r.sample(JUMP,false,now+=90,IDLE);
                check(!gate.open,"auto still needs a fresh jump");
            }
            if(r.needsStillness()){
                match(gate.move,RUN);
                check(!gate.open,"walking is not a held pose");
            }
            match(gate.move,IDLE);
            check(gate.open&&r.signal().equals("AUTO_CLEAR")&&r.score==i,"pose alone never scores");
            tick(.35f,fps,IDLE);
            check(r.score==i,"wait for crossing");
            tick(.45f,fps,IDLE);
            check(r.signal().equals("AUTO_DONE")&&r.score==i+1,"automatic crossing");
            for(int n=0;gate==r.gate&&n<4*fps;n++)frame(1f/fps,IDLE);
            check(r.gate!=gate&&r.score==i+1&&scores==r.score&&crashes==0,"advance exactly once");
        }
        if(mode.timed){
            tick(9,fps,IDLE);
            check(r.failed&&crashes==1&&r.score==15,"automatic timeout from idle");
        }
        r.reset(mode,true,false);
        check(r.needsSteps()&&r.signal().equals("STEP"),"step setting restored");
        stationary(8,fps);
    }
    private void enterTask(int fps,Gait input) {
        if(r.needsSteps()){
            check(r.signal().equals("STEP"),"task must wait for approach");
            stationary(7,fps);
            for(int n=0;n<fps*3&&r.gate.approaching();n++)frame(1f/fps,input);
        }
        check(!r.gate.approaching()&&r.gate.remaining()==r.gate.window,"full action window");
        check(r.signal().equals((r.autoPass()?"ASSIST ":"TASK ")+r.gate.move.name()),"task signal");
    }
    // With early=false this course never submits a pose or presses a button.
    // IDLE is the only input throughout practice and automatic travel.
    private void assistedCourse(Mode mode,boolean motion,boolean automatic,boolean early,int fps){
        scores=crashes=jumps=ducks=0;
        r.reset(mode,motion,automatic,true);
        check(r.autoPass()&&r.needsSteps()==(motion&&!automatic),"independent assist settings");
        boolean autoTravel=motion&&automatic;
        EnumSet<Move> seen=EnumSet.noneOf(Move.class);
        int count=mode==Mode.CLASSIC?4:Move.values().length;
        int expectedJumps=0,expectedDucks=0;
        for(int i=0;i<count;i++){
            Runner.Gate g=r.gate;
            seen.add(g.move);
            check(!g.open&&!g.assisted&&!g.passed(),"new gate must start closed");
            Gait input=r.needsSteps()?(i%2==0?WALK:RUN):IDLE;
            float pace=r.needsSteps()?input.pace:RUN.pace;
            enterTask(fps,input);
            tick((early?.35f:g.window-.2f)/pace,fps,input);
            check(!g.open&&!g.assisted&&!r.failed&&g.remaining()>0,"no early assistance");
            check(jumps==expectedJumps&&ducks==expectedDucks,"no premature sound");
            if(r.needsSteps())stationary(8,fps);
            if(early){
                Move wrong=g.move==HAND_L?HAND_R:HAND_L;
                if(motion)match(wrong,IDLE);
                else r.practice(wrong);
                if(motion&&r.needsStillness())match(g.move,RUN);
                check(!g.open&&!g.assisted,"assistance does not accept an incorrect pose early");
                if(motion)match(g.move,IDLE);
                else r.practice(g.move);
                check(g.remaining()>0&&!g.assisted,"correct move wins before assistance");
            }else{
                for(int n=0;n<fps&&!g.open;n++){
                    frame(1f/fps,input);
                    check(g.open==(g.remaining()==0),"unlock on the frame the window expires");
                }
                check(g.remaining()==0&&g.assisted,"assist at window end");
            }
            String cleared=early?(autoTravel?"AUTO_CLEAR":"CLEAR"):"ASSIST_CLEAR";
            check(g.open&&!g.waiting()&&!r.failed&&r.signal().equals(cleared),"unlock signal "+cleared);
            check(r.score==i&&scores==i&&g.crossing==0,"unlock alone cannot score");
            if(r.needsSteps())stationary(3,fps);
            tick(.44f/pace,fps,input);
            check(!g.passed()&&r.score==i&&r.signal().equals(cleared),"wait for actual crossing");
            if(g.move==JUMP){
                expectedJumps++;
                check(r.height>145,"jump over obstacle");
            }
            if(g.move==DUCK){
                expectedDucks++;
                check(r.ducking(),"crouch under obstacle");
            }
            if(r.needsSteps())stationary(3,fps);
            tick(.26f/pace,fps,input);
            check(g.passed()&&r.score==i+1&&scores==i+1,"score on crossing");
            check(g.assisted==!early&&r.signal().equals(autoTravel?"AUTO_DONE":"DONE"),"completion signal");
            if(r.needsSteps())stationary(3,fps);
            for(int n=0;g==r.gate&&n<fps*4;n++)frame(1f/fps,input);
            check(g!=r.gate&&r.score==i+1&&scores==i+1&&crashes==0,"no double crossing");
            check(jumps==expectedJumps&&ducks==expectedDucks,"one sound per jump or crouch");
        }
        check(seen.equals(mode==Mode.CLASSIC?EnumSet.of(DUCK,JUMP):EnumSet.allOf(Move.class)),
                "assist action coverage "+mode);
    }
    private void unassisted(Mode mode,boolean motion,boolean automatic,int fps){
        scores=crashes=jumps=ducks=0;
        // Challenge must reject a saved preference even when explicitly set.
        r.reset(mode,motion,automatic,mode==Mode.CHALLENGE);
        check(!r.autoPass()&&r.needsSteps()==(motion&&!automatic),"assist disabled in "+mode);
        Gait input=r.needsSteps()?RUN:IDLE;
        enterTask(fps,input);
        tick(12,fps,input);
        check(!r.gate.open&&!r.gate.assisted&&scores==0&&r.score==0,"no automatic pass in "+mode);
        if(mode.timed)check(r.failed&&crashes==1,"timeout still crashes in "+mode);
        else check(!r.failed&&crashes==0&&r.gate.waiting(),"untimed still waits");
    }
    private void assistReset(){
        scores=crashes=jumps=ducks=0;
        for(Mode assisted:new Mode[]{Mode.CLASSIC,Mode.UNTIMED})for(Mode other:Mode.values()){
            check(!assisted.assistedKey.equals(other.key),"assistance cannot replace an unassisted record");
            if(assisted!=other)check(!assisted.assistedKey.equals(other.assistedKey),"separate assisted records");
        }
        r.reset(Mode.CLASSIC,true,true,true);
        tick(5.95f,60,IDLE);
        r.sample(DUCK,false,now+=90,IDLE);
        check(!r.gate.open&&ducks==1,"a single crouch sample is incomplete");
        tick(.34f,60,IDLE);
        check(r.gate.assisted&&r.ducking()&&ducks==1,"continue partial crouch without double sound");
        match(DUCK,IDLE);
        check(r.gate.assisted&&r.signal().equals("ASSIST_CLEAR")&&ducks==1,"late input cannot reclaim pass");
        r.reset(Mode.CLASSIC,true,true);
        check(!r.autoPass()&&!r.gate.assisted&&!r.ducking()&&r.signal().equals("TASK DUCK"),
                "three-argument reset clears assistance");
        r.reset(Mode.UNTIMED,false,false,true);
        tick(7,60,IDLE);
        check(r.score==1&&r.gate.assisted,"practice assisted crossing");
        r.reset(Mode.UNTIMED,true);
        check(!r.autoPass()&&!r.gate.assisted&&r.signal().equals("STEP")&&r.score==0&&r.distance==0,
                "two-argument reset clears assistance and progress");
    }
    private void scenery(int fps,Gait gait,boolean early) {
        r.reset(Mode.CLASSIC,true);
        check(r.distance==0,"new course resets scenery");
        approach(fps,gait);
        Runner.Gate first=r.gate;
        if(!early)tick((first.window-.15f)/gait.pace,fps,gait);
        match(DUCK,IDLE);
        check(first.open,"test gate did not open");
        frame(.08f,gait); // GameView's maximum frame duration.
        frame(.08f,IDLE);
        for(int n=0;first==r.gate&&n<fps*5;n++)frame(1f/fps,gait);
        check(first!=r.gate&&r.score==1,"crossing and rest complete");
        frame(.08f,gait);
    }
    private void edgeCases(){
        r.reset(Mode.CHALLENGE,true);
        check(r.level()==1&&r.gate.window==6&&r.score==0,"initial pace");
        check(Move.parse("OTHER")==null&&Move.parse("LOST")==null&&Move.parse(null)==null,"unknown pose");
        check(Gait.parse(null)==IDLE&&Gait.parse("JUMP")==IDLE&&Gait.parse("WALK")==WALK&&Gait.parse("RUN")==RUN,"gait decoding");
        stationary(120,60);
        tick(.45f,60,WALK);
        float slow=r.distance;
        r.reset(Mode.CHALLENGE,true);
        tick(.45f,60,RUN);
        check(slow>0&&slow<r.distance,"pace affects forward motion");
        approach(60,RUN);
        Move first=r.gate.move;
        r.sample(first,false,0,IDLE);
        tick(.6f,30,RUN);
        r.sample(first,false,600,IDLE);
        check(!r.gate.open,"stale packet");
        r.sample(first,false,700,IDLE);
        r.sample(null,false,750,IDLE);
        r.sample(first,false,860,IDLE);
        r.sample(first,false,950,IDLE);
        r.breakHold();
        r.sample(first,false,1140,IDLE);
        check(!r.gate.open,"interrupted hold");
        tick(5.35f,60,RUN);
        stationary(10,60);
        tick(.1f,60,RUN);
        match(first,IDLE);
        tick(12,60,RUN);
        check(r.failed&&r.score==0&&crashes==1,"one crash only, no late pass");
        r.reset(Mode.UNTIMED,false);
        r.practice(HAND_R);
        tick(65,30,IDLE);
        check(!r.failed&&r.gate.waiting()&&r.score==0,"button practice waits on wrong answer");
        r.practice(first);
        tick(1,30,IDLE);
        check(r.score==1,"button practice advances without a camera");
    }
    private void classicEdges(){
        check(Mode.CLASSIC.timed&&Mode.CHALLENGE.timed&&!Mode.UNTIMED.timed,"timed modes");
        check(Mode.CHALLENGE.key.equals("challenge_best")&&Mode.UNTIMED.key.equals("untimed_best")
                &&Mode.CLASSIC.key.equals("classic_best"),"separate records");
        check(Mode.CLASSIC.label.equals("经典跑酷"),"classic label");
        scores=crashes=0;
        r.reset(Mode.CLASSIC,true);
        check(r.gate.move==DUCK&&r.gate.window==6,"classic opens with crouch");
        approach(60,WALK);
        r.sample(DUCK,false,0,IDLE);
        r.sample(DUCK,false,80,IDLE);
        tick(5.95f,60,RUN);
        check(!r.gate.open&&!r.failed,"a partial crouch cannot count");
        tick(.1f,60,RUN);
        match(DUCK,IDLE);
        check(r.failed&&crashes==1&&r.score==0,"classic timeout");
        r.reset(Mode.CLASSIC,false);
        check(!r.failed&&r.gate.move==DUCK&&r.gate.held==0,"classic retry clears hold");
        r.practice(STAND);
        r.practice(JUMP);
        check(!r.gate.open,"practice rejects wrong actions");
        r.practice(DUCK);
        tick(3,60,IDLE);
        check(r.gate.move==JUMP&&r.score==1,"classic second move");
        tick(7,60,IDLE);
        check(r.failed&&crashes==2&&r.score==1,"jump needs takeoff before deadline");
        r.reset(Mode.UNTIMED,true);
        check(r.gate.move==HAND_L&&!r.mode.timed,"lesson restored");
        r.reset(Mode.CLASSIC,true);
        check(r.gate.move==DUCK&&r.score==0&&r.level()==1,"classic reset");
        r.reset(Mode.CHALLENGE,true);
        check(r.gate.move==HAND_L&&r.mode.timed,"timed lesson restored");
    }
    public static void main(String[] args){
        RunnerTest test=new RunnerTest();
        test.edgeCases();
        test.classicEdges();
        test.assistReset();
        for(int fps:new int[]{15,24,30,60,90,120}){
            for(Gait gait:new Gait[]{WALK,RUN}){
                test.scenery(fps,gait,true);
                test.scenery(fps,gait,false);
            }
            for(Mode mode:Mode.values()){
                test.fullCourse(mode,fps);
                test.automaticCourse(mode,fps);
                for(boolean motion:new boolean[]{false,true})for(boolean automatic:new boolean[]{false,true}){
                    test.unassisted(mode,motion,automatic,fps);
                    if(mode==Mode.CHALLENGE)continue;
                    test.assistedCourse(mode,motion,automatic,false,fps);
                    test.assistedCourse(mode,motion,automatic,true,fps);
                }
            }
        }
        System.out.println("Passed 270 automatic gates from IDLE, including delayed untimed poses, held legs and jumps");
        System.out.println("Passed 1620 gates at 15–120 fps, all modes, stop/restart at every phase, no stationary scores");
        System.out.println("Scenery speed passed frame checks including 24 early/late crossings and 80 ms frames");
        System.out.println("Passed 456 assisted crossings without pose input, 456 early manual passes and challenge exclusions");
    }
}
