package com.cloudhop.game;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.cloudhop.game.RaceSession.Stage.*;

/** Drives the same tick and gesture APIs used by the phone and TV. */
public final class RaceSessionTest {
    private static final float DT=1f/60;
    private final List<String> sounds=new ArrayList<>();
    private final RaceSession s;
    private final HammerRace r;
    private final float startX;

    private RaceSessionTest(boolean handheld,int level){
        s=new RaceSession(handheld,level,sounds::add);
        r=s.race;
        startX=handheld?-1:0; // B supplies a ready flag without a camera coordinate.
    }
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    private void heard(String... expected){
        check(sounds.equals(Arrays.asList(expected)),sounds+" expected "+Arrays.toString(expected));
        sounds.clear();
    }
    private void waiting(int level){
        check(s.stage==WAIT && s.number==0 && !s.dash(),"wait for a fresh start");
        check(r.phase==HammerRace.Phase.RUN && r.level==level && r.time==0 && r.age==0
            && r.x==HammerRace.START && r.passed==0 && !r.dashing,"dirty reset");
    }

    private void start(int fps){
        waiting(r.level);
        int previous=0,firstDigit=-1,announced=0;
        for(int frame=1;frame<=3*fps;frame++){
            int now=Math.round(frame*1000f/fps);
            s.tick((now-previous)*.001f,startX,true);
            previous=now;
            if(firstDigit<0 && s.stage==COUNT){
                firstDigit=now;
                check(now>=320 && now<=321+1000/fps,"start hold at "+now);
            }
            if(s.stage==RUN){
                check(firstDigit>=0 && now-firstDigit>=1950 && now-firstDigit<=1951+1000/fps,"start timing");
                check(s.number==0 && s.ready && r.x==HammerRace.START && !r.dashing,"premature movement");
                heard("count","count","count","start");
                return;
            }
            int expected=firstDigit<0?0:3-(now-firstDigit)/650;
            check(s.number==expected && s.stage==(expected==0?WAIT:COUNT),
                "countdown at "+fps+" fps, "+now+" ms: "+s.number+" expected "+expected);
            if(expected!=0 && expected!=announced){
                announced=expected;
                check(sounds.size()==4-expected,"digit and sound out of sync");
            }
            check(!s.dash() && r.time==0,"gesture or movement during preparation");
            s.tick(0,startX,true);
            check(s.number==expected,"redraw skipped a digit");
        }
        throw new AssertionError("no launch");
    }

    private void leftGate(){
        for(float x:new float[]{-1,Float.NaN,1.1f,.8f,.10f}){
            s.tick(.5f,x,true);
            waiting(1);
        }
        s.tick(.25f,0,true);
        s.tick(.03f,0,false);
        s.tick(.25f,.09f,true);
        waiting(1);
        heard();
        s.tick(.08f,.09f,true);
        check(s.stage==COUNT && s.number==3,"left boundary accepted");
        s.tick(.1f,.14f,true);
        check(s.stage==COUNT && s.number==3,"small sway cancelled countdown");
        s.tick(.1f,.15f,true);
        waiting(1);
        heard("count");
        s.tick(.5f,.10f,true);
        waiting(1);
        heard();
    }

    private void interruptCountdown(){
        s.tick(.34f,startX,true);
        s.tick(.5f,startX,true);
        heard("count");
        s.paused=true;
        s.tick(4,startX,true);
        check(s.stage==PAUSE && s.number==3 && !s.dash(),"pause during countdown");
        s.paused=false;
        s.tick(.10f,startX,true);
        check(s.stage==COUNT && s.number==3,"paused countdown drifted");
        heard();
        s.tick(.06f,startX,true);
        check(s.stage==COUNT && s.number==2,"countdown did not resume");
        s.tick(DT,startX,false);
        waiting(1);
        heard("count");
        start(60);
    }

    private void interruption(){
        start(60);
        // Test the idle controls separately. A dash already in progress would
        // reject a second gesture even if the pause or signal guard were broken.
        s.paused=true;
        check(!s.dash(),"pause edge before redraw");
        s.tick(1,startX,true);
        check(s.stage==PAUSE && !s.dash(),"gesture while paused at start");
        s.paused=false;
        s.tick(1,startX,false);
        check(s.stage==LOST && !s.dash(),"gesture with stale signal");
        s.tick(0,startX,true);
        check(s.stage==RUN && r.x==HammerRace.START && !r.dashing,"buffered stale gesture");
        heard();
        if(r.dashMode)check(s.dash(),"missing gesture");
        s.tick(.15f,1,true);
        check(r.speed>0 && !s.dash(),"accepted stray gesture while moving");
        heard("vroom");
        float x=r.x,time=r.time,age=r.age,y=r.hammers[0].y,next=r.hammers[0].next;
        if(!r.dashMode){
            for(float invalid:new float[]{-1,1.01f,Float.NaN}){
                s.tick(1,invalid,true);
                check(s.stage==LOST && !s.ready && r.time==time,"invalid camera sample");
            }
        }
        s.tick(5,1,false);
        check(s.stage==LOST && !s.ready && !s.dash(),"missing signal");
        s.paused=true;
        s.tick(4,1,true);
        check(s.stage==PAUSE && !s.dash(),"paused with signal");
        s.paused=false;
        s.tick(2,1,false);
        check(s.stage==LOST && !s.dash(),"resume without signal");
        check(r.time==time && r.age==age && r.x==x && r.hammers[0].y==y
            && r.hammers[0].next==next && r.slams==0 && r.dashing==r.dashMode,"world advanced while frozen");
        s.tick(DT,1,true);
        check(s.stage==RUN && r.x>x && r.time-time<.018f && s.failures==0,"lost input replayed on resume");
        heard();
    }

    private void result(boolean won){
        int level=r.level,failures=s.failures;
        float age=r.age;
        RaceSession.Stage stage=won?WIN:HIT;
        check(s.stage==stage && !s.dash(),"result gesture");
        s.paused=true;
        s.tick(4,startX,true);
        check(s.stage==PAUSE && r.age==age && r.level==level,"result advanced during pause");
        s.paused=false;
        s.tick((won?2.35f:1.95f)-age-.05f,startX,true);
        check(s.stage==stage && !s.dash() && r.level==level,"early reset");
        s.tick(.06f,startX,true);
        waiting(won && level<Integer.MAX_VALUE?level+1:level);
        check(s.failures==failures,"failure counted twice or lost");
        heard();
    }

    private void retry(){
        start(60);
        // Camera steering can now beat the first drop. Time this attempt
        // to put the car under the hammer instead.
        if(!r.dashMode)s.tick(.32f,0,true);
        check(s.dash()==r.dashMode && !s.dash(),"one swipe only in B");
        for(int i=0;i<90 && s.stage==RUN;i++)s.tick(DT,1,true);
        check(s.stage==HIT && s.failures==1 && r.crashIndex==0,"missed crash");
        heard("vroom","crash");
        result(false);
        s.tick(.8f,1,!r.dashMode);
        waiting(3);
        heard();
    }

    private void complete(){
        start(60);
        for(int i=0;i<r.count;i++){
            HammerRace.Hammer h=r.hammers[i];
            float here=(float)i/r.count,there=(float)(i+1)/r.count;
            for(int n=0;n<360 && (h.since<.52f || h.since>.54f);n++)s.tick(DT,here,true);
            check(s.stage==RUN && !h.down && r.passed==i,"waiting for opening");
            check(s.dash()==r.dashMode && !s.dash(),"gesture gating");
            for(int n=0;n<150 && r.x<r.stop(i+1)-.001f;n++)s.tick(DT,there,true);
            check(r.passed==i+1 && !r.dashing,"one obstacle per gesture");
            if(i+1<r.count)check(s.stage==RUN,"premature finish");
        }
        check(s.stage==WIN && r.x==HammerRace.FINISH,"missed finish");
        if(r.level==3){
            check(s.failures==1,"retry lost previous failure");
            if(r.dashMode)heard("slam","vroom","score","slam","vroom","cheer");
            else heard("slam","vroom","slam","cheer");
        }else{
            check(s.failures==0 && sounds.get(sounds.size()-1).equals("cheer"),"last level");
            sounds.clear();
        }
        result(true);
        start(30);
    }

    public static void main(String[] args){
        new RaceSessionTest(false,1).leftGate();
        for(boolean handheld:new boolean[]{false,true}){
            for(int fps:new int[]{15,24,30,60,90,120})new RaceSessionTest(handheld,1).start(fps);
            new RaceSessionTest(handheld,1).interruptCountdown();
            new RaceSessionTest(handheld,1).interruption();
            RaceSessionTest attempt=new RaceSessionTest(handheld,3);
            attempt.retry();
            attempt.complete();
            new RaceSessionTest(handheld,Integer.MAX_VALUE).complete();
        }
        System.out.println("Race sessions passed A/B start, countdown, signal loss, pause, retry, level advance and audio checks");
    }
}
