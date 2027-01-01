package com.cloudhop.game;

import java.util.Random;

/** Logical 960 x 540 side view. The host owns preparation, result animations and reset. */
final class HammerRace {
    enum Phase { RUN, CRASH, WIN }

    static final float START=94, FINISH=866, GROUND=397, RADIUS=48, CAR_W=104, CAR_H=64;
    static final float MAX_SPEED=3600, DASH_SPEED=500;
    // Rate of closing the remaining camera error. Ease into a new target
    // over the last few frames, keeping fine adjustments free of a long tail.
    private static final float FOLLOW_RATE=48, MIN_SPEED=440;
    private static final float ROAD=FINISH-START;
    private static final double STEP=1.0/240;
    final boolean dashMode;
    Phase phase;
    int level, count, passed, slams, crashIndex;
    float x, speed, time, age;
    boolean dashing;
    Hammer[] hammers;
    private double clock, position;

    static final class Hammer {
        final float center, travel, pivotY=GROUND-340;
        final boolean moving, rotating;
        float x, y, pivotX, spot, spin, period, next, since;
        boolean down;
        int hits;
        private static final double HOLD=.24, RISE=.50, FALL=.48;
        private final int side;
        private final float base, spread, rpm;
        private final Random rhythm;
        private double impact;

        Hammer(int level,int i,float center){
            this.center=center;
            side=(i&1)==0?1:-1;
            moving=level>=7;
            rotating=level>=6;
            travel=level==7?64:moving?17:0;
            // Retry the same rhythm after a crash. Later levels vary even after
            // the tempo cap, without ever reducing the safe crossing interval.
            rhythm=new Random(1000003L*level+104729L*i);
            float difficulty=Math.min(1,Math.max(0,(level-8)/24f));
            rpm=36+6*i+18*difficulty;
            switch(level){
                case 1:base=4;spread=0;break;
                case 2:case 3:base=3;spread=0;break;
                case 4:base=2.95f-.28f*i;spread=0;break;
                case 5:base=2.72f-.19f*i;spread=.32f;break;
                case 6:base=2.50f-.19f*i;spread=.19f;break;
                case 7:base=2.22f-.19f*i;spread=.20f;break;
                default:base=2.10f-.11f*i-.22f*difficulty;spread=.16f;
            }
            period=interval();
            if(level<=2)impact=.80;
            else if(level==3)impact=.46+1.50*i;
            else if(level==7)impact=.45+.95*i;
            else impact=.36+(level>=8?.47:.58)*i;
            advance(0);
        }
        private float interval(){
            return base+spread*(2*rhythm.nextFloat()-1);
        }
        private static double smooth(double t){
            t=Math.max(0,Math.min(1,t));
            return t*t*(3-2*t);
        }

        /** A telescoping boom swings in alternating directions. The carriage
         * moves only at full lift, then locks over the mark before the drop. */
        private boolean advance(double now){
            boolean strike=now+1e-7>=impact;
            if(strike){
                hits++;
                period=interval();
                impact+=period;
            }
            double remaining=impact-now;
            double cycle=Math.max(0,period-remaining);
            next=(float)remaining;
            since=hits==0?-1:(float)cycle;
            int direction=(hits&1)==0?side:-side;
            double shift=smooth((cycle-HOLD-RISE)/(period-HOLD-RISE-FALL));
            pivotX=spot=center+(float)(direction*travel*(1-2*shift));

            // A short rest on the road, a smooth lift, then an accelerating fall.
            double lift=hits==0?1:smooth((cycle-HOLD)/RISE);
            if(remaining<FALL){
                double t=remaining/FALL;
                lift=t*(2-t);
            }
            double length=GROUND-RADIUS-pivotY-180*lift;
            double swing=travel==17?.49:.63;
            double angle=direction*swing*Math.sin(Math.PI*cycle/period)*lift*lift*lift;
            x=pivotX+(float)(length*Math.sin(angle));
            y=pivotY+(float)(length*Math.cos(angle));
            spin=(float)((rotating?side*now*rpm*6:0)-Math.toDegrees(angle))%360;
            down=y+RADIUS>=GROUND-CAR_H;
            return strike;
        }

        private boolean touches(float carX){
            if(!down)return false;
            // Distance to the nearest point on the car body, including its roof corners.
            float dx=Math.max(0,Math.abs(x-carX)-CAR_W/2);
            float dy=Math.max(0,GROUND-CAR_H-y);
            return dx*dx+dy*dy<=RADIUS*RADIUS;
        }
    }

    HammerRace(boolean dashMode){
        this.dashMode=dashMode;
        reset(1);
    }
    void reset(int level){
        this.level=Math.max(1,level);
        count=this.level<=2?1:this.level==3||this.level==7?2:3;
        hammers=new Hammer[count];
        for(int i=0;i<count;i++)hammers[i]=new Hammer(this.level,i,(stop(i)+stop(i+1))/2);
        phase=Phase.RUN;
        passed=slams=0;
        crashIndex=-1;
        position=x=START;
        clock=speed=time=age=0;
        dashing=false;
    }

    /** Segment boundaries are safe for an indefinite wait, even on moving levels. */
    float stop(int i){return START+ROAD*i/count;}

    boolean dash(){
        if(!dashMode || dashing || phase!=Phase.RUN)return false;
        dashing=true;
        return true;
    }

    void tick(float dt,float target){
        if(!(dt>0) || !Float.isFinite(dt))return;
        if(phase!=Phase.RUN){age+=dt;return;}
        double goal=position;
        if(dashMode){
            if(dashing)goal=stop(passed+1);
        }else if(Float.isFinite(target)){
            goal=START+ROAD*Math.max(0,Math.min(1,target));
        }

        // Advance both the head and car even on a long frame. At most 2.1 px
        // of car travel and 3.2 px of vertical drop separate collision tests.
        double end=clock+dt,previous=position;
        while(clock<end){
            double delta=goal-position;
            float limit=dashMode?DASH_SPEED:
                    (float)Math.min(MAX_SPEED,Math.max(MIN_SPEED,Math.abs(delta)*FOLLOW_RATE));
            double step=Math.min(STEP,end-clock);
            if(limit>DASH_SPEED)step=Math.min(step,STEP*DASH_SPEED/limit);
            clock+=step;
            time=age=(float)clock;
            if(Math.abs(delta)<=limit*step){
                position=goal;
                speed=0;
            }else{
                speed=delta>0?limit:-limit;
                position+=speed*step;
            }
            x=(float)position;
            for(Hammer h:hammers)if(h.advance(clock))slams++;
            for(int i=0;i<count;i++){
                if(hammers[i].touches(x)){
                    crashIndex=i;
                    finish(Phase.CRASH,end);
                    return;
                }
            }
            if(dashMode){
                if(dashing && position==goal){
                    passed++;
                    dashing=false;
                }
            }else{
                // In tracking mode reversing is allowed. Report the current
                // number cleared, not a score that can be farmed by reversing.
                passed=0;
                for(Hammer h:hammers){
                    if(x>=h.center+h.travel+CAR_W/2+RADIUS+8)passed++;
                }
            }
            if(position>=FINISH){
                finish(Phase.WIN,end);
                return;
            }
        }
        // A short camera adjustment may finish inside one render frame.
        // Let the engine sound and wheel animation see that movement too.
        if(!dashMode)speed=(float)((position-previous)/dt);
    }

    private void finish(Phase result,double end){
        phase=result;
        age=(float)(end-clock);
        speed=0;
        dashing=false;
    }
}
