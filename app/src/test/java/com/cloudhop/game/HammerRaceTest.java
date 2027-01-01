package com.cloudhop.game;

import static com.cloudhop.game.HammerRace.*;
import static com.cloudhop.game.HammerRace.Phase.*;

/** Offline checks for a 960 x 540 road. Uses only the controls available to the player. */
public final class HammerRaceTest {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    private static void near(float actual,float expected,float tolerance){
        check(Math.abs(actual-expected)<=tolerance,actual+" vs "+expected);
    }
    private static float target(float center){
        return (center-START)/(FINISH-START);
    }
    private static void rhythm(){
        HammerRace r=new HammerRace(false);
        check(r.level==1 && r.phase==RUN && r.count==1,"first level");
        for(int level=1;level<=2;level++){
            r.reset(level);
            Hammer h=r.hammers[0];
            float interval=level==1?4:3;
            near(h.period,interval,0);
            check(h.since<0 && !h.down && h.next>0,"initial warning");
            r.tick(h.next,0);
            for(int i=1;i<=5;i++){
                check(h.hits==i && r.slams==i && h.down,"one impact per period");
                near(h.x,h.spot,.001f);
                near(h.y,GROUND-RADIUS,.001f);
                near(h.next,interval,.001f);
                r.tick(interval,0);
            }
        }
        r.reset(3);
        r.tick(r.hammers[0].next+.01f,0);
        for(int i=0;i<10;i++){
            check(r.slams==i+1 && r.hammers[i%2].down && !r.hammers[1-i%2].down,"alternate");
            r.tick(1.5f,0);
        }
        r.reset(4);
        check(r.count==3 && r.hammers[0].period>r.hammers[1].period
            && r.hammers[1].period>r.hammers[2].period,"different speeds");
        r.reset(5);
        float first=r.hammers[0].period;
        r.tick(.6f,0);
        float second=r.hammers[0].period;
        check(first!=second,"irregular interval");
        r.reset(5);
        near(r.hammers[0].period,first,0);
        r.tick(.6f,0);
        near(r.hammers[0].period,second,0);
        r.reset(6);
        float spin=r.hammers[0].spin;
        r.tick(.25f,0);
        check(r.hammers[0].rotating && Math.abs(r.hammers[0].spin-spin)>20,"rotation");
        r.reset(7);
        Hammer moving=r.hammers[0];
        r.tick(moving.next+.01f,0);
        float mark=moving.spot;
        r.tick(moving.next+.01f,0);
        check(moving.moving && Math.abs(moving.spot-mark)>100,"changing landing positions");
    }
    private static void clearance(int level){
        HammerRace r=new HammerRace(false);
        r.reset(level);
        near(r.stop(0),START,0);
        near(r.stop(r.count),FINISH,0);
        for(int frame=0;frame<1800;frame++){
            r.tick(1f/90,0);
            check(r.phase==RUN && r.x==START,"start must be safe");
            int strikes=0;
            for(int i=0;i<r.count;i++){
                Hammer h=r.hammers[i];
                check(h.period>=1.499f && h.next>0 && h.next<=h.period+.001f,"tempo cap");
                if(h.hits>0)near(h.since+h.next,h.period,.001f);
                strikes+=h.hits;
                check(h.pivotY<h.y && h.y+RADIUS<=GROUND,"head below hinge, above ground");
                check(Math.abs(h.spot-h.center)<=h.travel+.001f,"mark outside its rail");
                if(i>0)check(h.x-r.hammers[i-1].x>2*RADIUS,"neighboring heads overlap");
                check(h.down==(h.y+RADIUS>=GROUND-CAR_H),"incorrect warning phase");
                if(h.down){
                    float gap=CAR_W/2+RADIUS;
                    check(h.x-r.stop(i)>gap && r.stop(i+1)-h.x>gap,"unsafe stop at "+level);
                }
                if(h.y+RADIUS==GROUND)near(h.x,h.spot,.001f);
            }
            check(strikes==r.slams,"dropped impact event");
        }
    }

    private static void tracking(){
        HammerRace r=new HammerRace(false);
        check(!r.dash(),"A ignores gestures");
        r.tick(.1f,2);
        near(r.x,START+.1f*MAX_SPEED,.001f);
        check(r.speed>0,"forward");
        float x=r.x;
        r.tick(.2f,target(x));
        near(r.x,x,.001f);
        r.tick(.04f,-1);
        check(r.speed<0 && r.x<x,"reverse");
        r.tick(1.1f,-1);
        near(r.x,START,0);
        r.tick(1.4f,.7f);
        check(r.phase==RUN && r.passed==1,"clear");
        r.tick(1.4f,0);
        check(r.phase==RUN && r.passed==0 && r.x==START,"reverse across a clear road");

        // A grazing roof corner must not collide with the square around the head.
        r.reset(1);
        r.tick(.73f,target(r.hammers[0].spot-96));
        check(r.phase==RUN && r.hammers[0].down,"corner false positive");
        r.tick(.10f,target(r.x));
        check(r.phase==CRASH,"real corner contact");
        r.reset(1);
        r.tick(12,target(r.hammers[0].spot-101));
        check(r.phase==RUN && r.slams==3,"park just outside the impact area");
    }

    private static void followCamera(){
        HammerRace r=new HammerRace(false);
        for(int fps:new int[]{8,12,24,30,60,120}){
            // If the camera reacquires the player on the far side, the car
            // must follow immediately and reach the finish before the first hit.
            r.reset(1);
            float dt=1f/fps;
            for(int frame=0;frame<fps&&r.phase==RUN;frame++){
                float old=r.x;
                r.tick(dt,1);
                check(r.x>old && r.x-old<=dt*MAX_SPEED+.001f,"teleport or stall on reacquisition");
            }
            check(r.phase==WIN && r.time<.28f && r.slams==0,"slow full-width response at "+fps);

            // Simulate 10 Hz camera updates during a 400 ms crossing.
            r.reset(1);
            for(int frame=0;frame<fps&&r.phase==RUN;frame++){
                float sample=Math.min(1,(frame*10/fps)*.25f);
                r.tick(dt,sample);
                check(r.x<=START+sample*(FINISH-START)+.001f,"overshot camera");
            }
            check(r.phase==WIN && r.time<.54f+dt,"fell behind rapid motion at "+fps);

            // Fine control remains stable and changing direction has no inertia.
            r.reset(1);
            r.tick(dt,target(START+3));
            near(r.x,START+3,.001f);
            check(r.speed>0,"small move invisible to wheel animation");
            r.tick(dt,target(START+3));
            near(r.speed,0,.001f);
            r.tick(dt,target(START+120));
            float x=r.x;
            r.tick(dt,0);
            check(r.speed<0 && r.x<x && r.x>=START,"late reversal");
        }

        // A reversed full-width target must not tunnel through a grounded
        // hammer on a single long frame either.
        r.reset(1);
        r.tick(.8f,.9f);
        check(r.phase==RUN && r.passed==1 && r.hammers[0].down,"failed early opening");
        r.tick(.3f,0);
        check(r.phase==CRASH && r.x>r.hammers[0].x,"tunnelled through hammer in reverse");
    }

    private static void crash(boolean dash,int level){
        HammerRace r=new HammerRace(dash);
        float contact=-1;
        for(float dt:new float[]{3f,1f/8,1f/30,1f/60,1f/144}){
            r.reset(level);
            check(r.phase==RUN && r.crashIndex==-1 && r.x==START && r.age==0 && r.slams==0,"retry");
            if(dash)check(r.dash() && !r.dash(),"cannot buffer extra gestures");
            else r.tick(r.hammers[0].next,0); // Sprint into a hammer already on the road.
            for(int i=0;i<300 && r.phase==RUN;i++)r.tick(dt,1);
            check(r.phase==CRASH && r.crashIndex==0 && !r.dashing && !r.dash(),"missed fast collision");
            Hammer hit=r.hammers[r.crashIndex];
            float dx=Math.max(0,Math.abs(hit.x-r.x)-CAR_W/2);
            float dy=Math.max(0,GROUND-CAR_H-hit.y);
            check(dx*dx+dy*dy<=RADIUS*RADIUS,"hit does not match drawn head");
            if(contact<0)contact=r.time;
            near(r.time,contact,.005f);
            float age=r.age,car=r.x,y=hit.y,clock=r.time;
            r.tick(.5f,0);
            near(r.age,age+.5f,.001f);
            check(r.x==car && hit.y==y && r.time==clock && r.speed==0,"crash must freeze the world");
        }
    }

    /** Wait for a visible strike and react after the head lifts. Travel to the
     * next stop, then allow multiple new strikes while parked there. */
    private static void solve(boolean dash,int level,int fps){
        HammerRace r=new HammerRace(dash);
        r.reset(level);
        float dt=1f/fps;
        String context=(dash?"B":"A")+" level "+level+" fps "+fps;
        for(int i=0;i<r.count;i++){
            float here=r.stop(i),there=r.stop(i+1);
            float hold=dash?1:target(here);
            Hammer h=r.hammers[i];
            r.tick(5.2f,hold);
            near(r.x,here,.001f);
            check(r.phase==RUN && !r.dashing && r.passed==i,context+" parked");
            for(int k=0;k<6*fps && (h.since<.52f || h.since>.52f+dt);k++)r.tick(dt,hold);
            check(!h.down && h.since>=.52f && h.since<=.52f+dt,context+" missed opening");
            if(dash)check(r.dash() && !r.dash(),context+" start dash");
            for(int k=0;k<3*fps && r.phase==RUN && r.passed<=i+1;k++){
                float old=r.x;
                r.tick(dt,dash?0:target(there));
                check(r.x>=old && r.x-old<=(dash?DASH_SPEED:MAX_SPEED)*dt+.001f,context+" speed");
                if(Math.abs(r.x-there)<.001f)break;
            }
            check(r.phase!=CRASH && r.passed==i+1 && !r.dashing,context+" cannot pass "+i);
            near(r.x,there,.001f);
        }
        check(r.phase==WIN && r.x==FINISH && r.speed==0 && !r.dash(),context+" finish");
        float age=r.age,clock=r.time;
        r.tick(.9f,0);
        near(r.age,age+.9f,.001f);
        check(r.time==clock && r.phase==WIN && r.level==level,context+" result frame");
        if(level<Integer.MAX_VALUE){
            r.reset(level+1);
            check(r.phase==RUN && r.x==START && r.passed==0 && r.time==0 && r.level==level+1,"next level");
        }
    }

    public static void main(String[] args){
        rhythm();
        tracking();
        followCamera();
        for(int level:new int[]{1,2,3,4,5,6,7,8,16,32,99,Integer.MAX_VALUE}){
            clearance(level);
            crash(false,level);
            crash(true,level);
        }
        for(int i=1;i<=50;i++){
            int level=i==49?1000:i==50?Integer.MAX_VALUE:i;
            for(int fps:new int[]{8,24,30,60,120}){
                solve(false,level,fps);
                solve(true,level,fps);
            }
        }
        System.out.println("Hammer Race passed 500 A/B runs, timing, stops, collisions, retries and frame-rate checks");
    }
}
