package com.cloudhop.game;

/** Synthetic shoulder centers in mirrored preview coordinates. */
public final class DriveRangeTest {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }

    private static void near(float actual,float expected,float tolerance){
        check(Math.abs(actual-expected)<=tolerance,"expected "+expected+", got "+actual);
    }

    private static void mapping(DriveRange range,float left,float span){
        near(range.left,left,.00001f);
        near(range.right,left+span,.00001f);
        near(range.axis(0),0,0);
        near(range.axis(1),1,0);
        near(range.axis(left+span*.009f),0,0);
        near(range.axis(left+span*.991f),1,0);
        for(int i=1;i<50;i++){
            float x=i/50f;
            near(range.axis(left+span*x),x,.00001f);
        }
        for(float bad:new float[]{-1,1.01f,Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY})
            near(range.axis(bad),-1,0);
    }

    private static void hold(DriveRange.Calibration c,float x,long start){
        for(int i=0;i<=12;i++)c.sample(x,start+i*100);
    }

    private static void steady(int dt){
        DriveRange.Calibration c=new DriveRange.Calibration();
        long t=0;
        for(int side=0;side<2;side++){
            float center=side==0?.32f:.68f;
            long start=t;
            for(;t-start<1200;t+=dt){
                c.sample(center+.009f*(float)Math.sin(t*.044),t);
                check(c.step()==side&&c.result()==null,"premature capture");
                near(c.progress(),(t-start)/1200f,.0001f);
            }
            c.sample(center,t);
            check(c.step()==side+1,"hold failed at "+dt+" ms");
            near(c.left(),.32f,.004f);
            near(c.progress(),side,0);
            t+=dt;
        }
        DriveRange result=c.result();
        near(result.right,.68f,.004f);
        c.sample(-1,t);
        hold(c,.94f,t+dt);
        check(c.result()==result,"completed endpoints changed before confirmation");
        c.reset();
        check(c.result()==null&&c.step()==0&&c.left()==-1&&c.progress()==0,"reset");
    }

    private static void interrupted(){
        DriveRange.Calibration c=new DriveRange.Calibration();
        for(int i=0;i<30;i++)c.sample(.05f+i*.01f,i*100);
        check(c.step()==0,"slow drift must not count as a hold");
        for(int i=0;i<24;i++)c.sample(i%2==0?.06f:.16f,3000+i*100);
        check(c.step()==0&&c.progress()==0,"unstable hold");
        hold(c,.9f,5500);
        check(c.step()==0&&c.progress()==0,"impossible left edge");
        for(int i=0;i<12;i++)c.sample(.55f,7000+i*100);
        c.sample(.55f,8500);
        check(c.progress()==0&&c.step()==0,"reused stale samples");
        c.sample(.55f,8600);
        c.sample(.55f,8200);
        check(c.progress()==0,"backwards timestamp");
        hold(c,.55f,8200);
        check(c.step()==1,"asymmetric range left capture");
        hold(c,.3f,9500);
        hold(c,.749f,10800);
        check(c.progress()==0&&c.step()==1,"wrong side or too close");
        for(int i=0;i<12;i++)c.sample(.92f,12100+i*100);
        c.sample(-1,13300);
        c.sample(.92f,13400);
        check(c.step()==1&&c.progress()==0,"loss during right capture");
        near(c.left(),.55f,.00001f);
        for(int i=0;i<50;i++)c.sample(.92f,13400);
        check(c.progress()==0,"duplicate timestamp");
        hold(c,.92f,13500);
        mapping(c.result(),.55f,.37f);
    }

    public static void main(String[] args){
        mapping(DriveRange.SMALL,.28f,.44f);
        mapping(DriveRange.NORMAL,.175f,.65f);
        mapping(DriveRange.LARGE,.10f,.80f);
        mapping(DriveRange.custom(.5f,.7f),.5f,.2f);
        mapping(DriveRange.custom(0,1),0,1);
        for(float[] bad:new float[][]{{-.01f,.9f},{.1f,1.1f},{.9f,.6f},{.2f,.2f},{.6f,.7999f},
                                     {Float.NaN,1},{.4f,Float.NaN},{0,Float.POSITIVE_INFINITY}}){
            check(DriveRange.custom(bad[0],bad[1])==null,"accepted invalid saved endpoints");
        }
        for(int dt:new int[]{16,33,67,100,125,250})steady(dt);
        interrupted();
        System.out.println("Drive range presets, off-center calibration, drift, stale input and recovery passed");
    }
}
