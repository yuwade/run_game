package com.cloudhop.game;

/** Project the same short movements at different distances in upright MoveNet space. */
public final class ClassicMotionTest {
    private final float height, aspect, floor;
    private final int dt;
    private final BodyMotion motion;
    private long now=10000;

    private ClassicMotionTest(float height,float aspect,int dt,boolean classic){
        this.height=height;
        this.aspect=aspect;
        this.dt=dt;
        floor=height>.85f?.985f:.74f;
        motion=classic?new BodyMotion(true):new BodyMotion();
    }

    private void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message+" at height "+height+", aspect "+aspect+", "+dt+" ms");
    }

    // Distance to the floor is measured in units of projected standing height.
    // At the closest distance the crown is cropped but both shoulders and feet remain visible.
    private void joint(float[][] p,int id,float x,float aboveFloor,float scale){
        p[id][0]=floor-aboveFloor*scale;
        p[id][1]=.46f+x*scale/aspect;
        p[id][2]=.73f;
    }
    private float[][] standing(float scale,boolean wrists){
        float[][] p=new float[17][3];
        joint(p,0,0,.91f,scale);
        for(int i=0;i<2;i++){
            int side=i==0?1:-1;
            joint(p,5+i,side*.102f,.84f,scale);
            joint(p,7+i,side*.132f,.68f,scale);
            joint(p,9+i,side*.14f,.52f,scale);
            if(!wrists)p[9+i][2]=.04f;
            joint(p,11+i,side*.075f,.50f,scale);
            joint(p,13+i,side*.071f,.25f,scale);
            joint(p,15+i,side*.065f,0,scale);
        }
        return p;
    }
    private float[][] squat(boolean wrists){
        float[][] p=standing(height,wrists);
        for(int j=0;j<=12;j++)p[j][0]+=height*(j<11?.106f:.098f);
        for(int j=13;j<=14;j++)p[j][0]+=height*.038f;
        return p;
    }
    private float[][] jump(boolean wrists){
        float[][] p=standing(height,wrists);
        for(float[] joint:p)joint[0]-=.048f*height;
        return p;
    }
    private BodyMotion.Result frame(float[][] p){
        return motion.update(p,now+=dt,aspect);
    }
    private BodyMotion.Result hold(float[][] p,int millis){
        BodyMotion.Result result;
        long stop=now+millis;
        do{result=frame(p);}while(now<stop);
        return result;
    }
    private void neutral(float[][] p,String action){
        BodyMotion.Result r=frame(p);
        check(!r.pose.equals("DUCK")&&!r.pose.equals("JUMP"),action+" triggered "+r.pose);
    }
    private void play(){
        float[][] stand=standing(height,false);
        BodyMotion.Result r=hold(stand,1040);
        check(r.calibrated&&r.pose.equals("STAND"),"Stand with obscured wrists: "+r.hint);
        check(hold(squat(false),240).pose.equals("DUCK"),"Shallow squat missed");
        check(hold(stand,640).pose.equals("STAND"),"Did not straighten");
        for(int attempt=0;attempt<2;attempt++){
            check(hold(jump(false),160).pose.equals("JUMP"),"Light jump missed");
            check(hold(stand,720).pose.equals("STAND"),"Did not land");
        }
        for(int i=0;i<60;i++){
            // A modest change in camera distance while standing with the feet planted.
            float[][] p=standing(height*(1+.06f*(float)Math.sin(i*.12)),false);
            for(int j=5;j<=16;j++)p[j][0]+=.010f*height*(float)Math.sin(.71*i+j);
            neutral(p,"Standing noise or gradual scale change");
        }
        hold(stand,640);
        for(int i=0;i<48;i++){
            float[][] p=standing(height,false);
            int side=(i/8)%2;
            float stride=(float)Math.sin((i%8)*Math.PI/8)*height;
            p[13+side][0]-=.083f*stride;
            p[15+side][0]-=.071f*stride;
            for(int j=5;j<=12;j++)p[j][0]-=.047f*stride;
            neutral(p,"Alternating steps");
        }
        hold(stand,720);
        for(int side=0;side<2;side++){
            float[][] p=standing(height,false);
            for(int j=5;j<=12;j++)p[j][0]-=.055f*height;
            for(int i=0;i<5;i++)neutral(p,"Planted feet");
            p[13+side][0]-=.14f*height;
            p[15+side][0]-=.13f*height;
            for(int i=0;i<7;i++)neutral(p,"Single raised leg");
            hold(stand,640);
        }
    }
    private void cropped(){
        float[][] close=standing(height,false);
        for(int i=15;i<17;i++){close[i][0]=1.015f;close[i][2]=0;}
        BodyMotion.Result r=hold(close,1200);
        check(r.calibrated&&"STAND".equals(r.pose),"Cropped feet blocked standing");
        float[][] down=squat(false);
        down[15][2]=down[16][2]=0;
        check(hold(down,300).pose.equals("DUCK"),"Cropped shallow squat");
        hold(close,700);
        float[][] hop=standing(height,false);
        hop[15][2]=hop[16][2]=0;
        for(int i=5;i<=12;i++)hop[i][0]-=.078f*height;
        for(int i=0;i<4;i++)neutral(hop,"Upper body only without feet");
        hold(close,720);
        hop[13][0]-=.083f*height;
        for(int i=0;i<4;i++)neutral(hop,"Single raised knee without feet");
        hold(close,720);
        hop[14][0]-=.083f*height;
        check(hold(hop,150).pose.equals("JUMP"),"Cropped two-knee jump");
        check(hold(close,700).pose.equals("STAND"),"Cropped landing");
        for(int i=0;i<50;i++){
            float[][] drift=standing(height,false);
            drift[15][2]=drift[16][2]=0;
            for(int j=5;j<=14;j++)drift[j][0]-=.002f*i*height;
            neutral(drift,"Gradual vertical drift");
        }
    }
    private void profileAndDistance(){
        CaptureTracker tracker=new CaptureTracker();
        BodyMotion.Result answer=null;
        for(float h:new float[]{height,.27f,.82f,.32f}){
            float[][] p=standing(h,false);
            for(int i=5;i<=16;i++)if(p[i][2]>.1f)p[i][2]=.16f;
            for(int i=0;i<30;i++){
                now+=dt;
                tracker.gameState(h==height?"WAIT":"TASK DUCK",now);
                answer=tracker.update(p,now,aspect,true);
                check(!answer.pose.equals("DUCK")&&!answer.pose.equals("JUMP"),"Distance change passed a gate");
            }
            check(answer.calibrated&&answer.pose.equals("STAND"),"Did not settle at "+h);
        }
        for(int i=0;i<24;i++){
            now+=dt;
            tracker.gameState("WAIT",now);
            answer=tracker.update(standing(height,false),now,aspect,false);
        }
        check(!answer.calibrated,"Relaxed baseline leaked out of classic");
        for(int i=0;i<30;i++){
            now+=dt;
            tracker.gameState("WAIT",now);
            answer=tracker.update(standing(height,true),now,aspect,false);
        }
        check(answer.calibrated&&answer.pose.equals("STAND"),"Full-body recalibration failed");
        for(int i=0;i<30;i++){
            now+=dt;
            tracker.gameState("WAIT",now);
            answer=tracker.update(standing(height,false),now,aspect,true);
        }
        check(answer.calibrated&&answer.pose.equals("STAND"),"Failed classic re-entry");
        for(int i=0;i<40;i++){
            now+=dt;
            tracker.gameState("TASK DUCK",now);
            answer=tracker.update(squat(false),now,aspect,true);
            if(i>=4)check("DUCK".equals(answer.pose),"Held duck became a new baseline");
        }
    }
    private void strict(){
        check(!hold(standing(height,false),1200).calibrated,"Other modes accepted missing wrists");
        float[][] stand=standing(height,true);
        check(hold(stand,1100).calibrated,"Regular standing calibration failed");
        for(int i=0;i<6;i++)neutral(squat(true),"Shallow squat outside classic");
        hold(stand,640);
        for(int i=0;i<4;i++)neutral(jump(true),"Light jump outside classic");
    }

    public static void main(String[] args){
        for(float height:new float[]{.245f,.28f,.93f,1.02f}){
            for(float aspect:new float[]{.75f,16f/9}){
                for(int dt:new int[]{40,80})new ClassicMotionTest(height,aspect,dt,true).play();
            }
        }
        for(int dt:new int[]{33,65,100}){
            new ClassicMotionTest(1.02f,.75f,dt,true).cropped();
            new ClassicMotionTest(.62f,.75f,dt,true).profileAndDistance();
        }
        new ClassicMotionTest(.62f,.75f,40,false).strict();
        System.out.println("Classic near/far calibration, shallow squats, light jumps, false positives and mode isolation passed");
    }
}
