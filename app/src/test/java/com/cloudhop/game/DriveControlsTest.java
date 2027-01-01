package com.cloudhop.game;

/** Deterministic camera landmarks and raw accelerometer traces; no Android runtime. */
public final class DriveControlsTest {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }

    private static void near(float got,float expected,float tolerance,String message){
        check(Math.abs(got-expected)<=tolerance,message+" got "+got+" expected "+expected);
    }

    private static float[][] upperBody(float sensorX,boolean hips){
        float[][] pose=new float[17][3];
        pose[5]=new float[]{.35f,sensorX+.09f,.87f};
        pose[6]=new float[]{.36f,sensorX-.09f,.91f};
        if(hips){
            pose[11]=new float[]{.82f,sensorX+.06f,.72f};
            pose[12]=new float[]{.82f,sensorX-.06f,.84f};
        }
        return pose;
    }

    private static final class Camera {
        final DriveControls.Position tracker=new DriveControls.Position();
        int t;
        final int dt;
        Camera(int dt){this.dt=dt;}
        float read(float[][] p){
            return DriveRange.SMALL.axis(tracker.update(p,t+=dt,16f/9));
        }
    }

    private static void position(int dt){
        Camera c=new Camera(dt);
        for(boolean hips:new boolean[]{false,true}){
            for(float sensorX:new float[]{.16f,.28f,.39f,.5f,.61f,.72f,.85f}){
                float[][] p=upperBody(sensorX,hips);
                c.tracker.reset();
                check(c.read(p)<0,"a single frame must not arm steering");
                float expected=Math.max(0,Math.min(1,(.72f-sensorX)/.44f));
                near(c.read(p),expected,.001f,"both camera previews follow mirrored x");
            }
        }
        c.tracker.reset();
        float[][] leaning=upperBody(.54f,true);
        leaning[11][1]-=.08f;
        leaning[12][1]-=.08f;
        c.read(leaning);
        near(c.read(leaning),(.72f-.516f)/.44f,.002f,"hips stabilise a lean");
        for(int bad=0;bad<6;bad++){
            float[][] p=upperBody(.5f,bad!=0);
            if(bad==0)p[5][2]=.04f;
            if(bad==1)p[6][0]=Float.NaN;
            if(bad==2)p[6][1]=p[5][1];
            if(bad==3)p[6][0]=.96f;
            if(bad==4)p[5][1]=1.01f;
            if(bad==5)p=new float[17][3];
            check(c.read(p)<0,"invalid track "+bad);
            check(c.read(upperBody(.5f,false))<0,"reconfirm after loss");
            near(c.read(upperBody(.5f,false)),.5f,.001f,"automatic recovery");
        }
        for(int i=0;i<90;i++){
            float noise=.004f*(float)Math.sin(i*2);
            near(c.read(upperBody(.5f+noise,true)),.5f,.012f,"stationary jitter");
        }
        float x=c.read(upperBody(.4f,true));
        check(x>.59f&&x<=.73f,"fast response without overshoot");
        for(int i=0;i<6;i++)x=c.read(upperBody(.4f,true));
        near(x,.727f,.012f,"settled after lane change");
        check(c.read(upperBody(.83f,false))<0,"reject instantaneous jump");
        near(c.read(upperBody(.83f,false)),0,.001f,"new location confirmed");
        c.t+=500;
        check(c.read(upperBody(.83f,false))<0,"stalled stream loses readiness");
        near(c.read(upperBody(.83f,false)),0,.001f,"recover after stall");
    }

    private static float[][] clipped(float center,boolean hips,boolean eyes){
        float x=1-center;
        float[][] p=upperBody(x,hips);
        // Retain the inside shoulder at each edge of the camera.
        p[x>.5f?5:6][2]=.04f;
        if(eyes){
            p[1]=new float[]{.22f,x+.025f,.86f};
            p[2]=new float[]{.22f,x-.025f,.81f};
        }
        return p;
    }

    private static void sprint(int dt,boolean reverse){
        DriveControls.Position pos=new DriveControls.Position();
        int time=1000;
        float start=reverse?.90f:.10f;
        float end=1-start;
        float[][] standing=upperBody(1-start,true);
        check(pos.update(standing,time,1.6f)<0&&!pos.shoulders(),"first sample");
        near(pos.update(standing,time+=dt,1.6f),start,.001f,"confirmed at edge");
        check(pos.shoulders(),"shoulder pair is calibration eligible");
        // Just two observations across an entire lane change at low frame rates.
        check(pos.update(upperBody(.5f,true),time+=dt,1.6f)<0,"one sudden step needs confirmation");
        float complete=pos.update(upperBody(1-end,true),time+=dt,1.6f);
        near(DriveRange.LARGE.axis(complete),reverse?0:1,0,"fast sweep reaches opposite edge");
        check(pos.shoulders(),"full pose after fast sweep");
        check(pos.update(standing,time+=dt,1.6f)<0,"isolated far detection");
        near(pos.update(upperBody(1-end,true),time+=dt,1.6f),end,.001f,"recover from one outlier immediately");
        check(pos.update(standing,time+=dt,1.6f)<0,"no false motion on alternating detections");
        near(pos.update(standing,time+=dt,1.6f),start,.001f,"two consistent frames at new position");

        float direction=reverse?-1:1;
        float tracked=start;
        int misses=0;
        for(float step:new float[]{.23f,.52f,.80f}){
            float center=start+direction*step;
            float observed=pos.update(clipped(center,true,false),time+=dt,1.6f);
            check(!pos.shoulders(),"hip fallback may not calibrate");
            if(observed<0){misses++;continue;}
            check(direction*(observed-tracked)>0,"monotonic movement");
            tracked=observed;
        }
        check(misses<=1,"continuous fast crossing must not stay blocked");
        near(DriveRange.LARGE.axis(tracked),reverse?0:1,0,"clipped edge reaches finish");
    }

    private static void blur(){
        DriveControls.Position p=new DriveControls.Position();
        p.update(upperBody(.9f,true),1000,1.6f);
        p.update(upperBody(.9f,true),1080,1.6f);
        check(p.update(new float[17][3],1140,1.6f)<0,"blur may not steer");
        check(p.update(clipped(.73f,true,true),1200,1.6f)<0,"edge needs confirmation");
        near(p.update(clipped(.9f,true,true),1260,1.6f),.9f,.002f,"edge reacquisition");
        check(!p.shoulders(),"edge cannot calibrate");
        check(p.update(new float[17][3],1300,1.6f)<0,"exit");
        for(int i=0;i<4;i++)check(p.update(clipped(.85f,true,true),1450+i*60,1.6f)<0,"expired reference");
    }
    private static void interference(){
        blur();
        DriveControls.Position p=new DriveControls.Position();
        int t=5000;
        p.update(upperBody(.5f,true),t+=33,1.6f);
        p.update(upperBody(.5f,true),t+=33,1.6f);
        check(p.update(upperBody(.1f,true),t+=33,1.6f)<0,"reject far right detection");
        near(p.update(upperBody(.5f,true),t+=33,1.6f),.5f,.001f,"return from outlier");
        check(p.update(upperBody(.8f,true),t+=33,1.6f)<0,"return does not confirm left jump");
        near(p.update(upperBody(.5f,true),t+=33,1.6f),.5f,.001f,"return from second outlier");
        p.update(upperBody(.4f,true),t+=33,1.6f);
        float[][] other=upperBody(.15f,true);
        other[5][0]=other[6][0]=.66f;
        check(p.update(other,t+=33,1.6f)<0&&!p.shoulders(),"another body cannot continue a sprint");
        near(p.update(other,t+=33,1.6f),.85f,.001f,"new body can establish fresh track");
    }

    private static void partial(){
        DriveControls.Position p=new DriveControls.Position();
        int t=1000;
        for(int i=0;i<8;i++)
            check(p.update(clipped(.5f,true,true),t+=50,1.6f)<0,"partial pose cannot start alone");
        p.update(upperBody(.5f,true),t+=50,1.6f);
        near(p.update(upperBody(.5f,true),t+=50,1.6f),.5f,.001f,"initial full pose");
        float[][] profile=upperBody(.47f,true);
        profile[5][1]=.48f;profile[6][1]=.46f;
        check(p.update(profile,t+=50,1.6f)>.5f&&!p.shoulders(),"narrow shoulders supported by hips");
        float[][] hips=clipped(.56f,true,false);
        hips[5][2]=hips[6][2]=0;
        check(p.update(hips,t+=50,1.6f)>.52f&&!p.shoulders(),"short hip-only occlusion");
        for(int i=0;i<5;i++)check(p.update(clipped(.64f,false,true),t+=60,1.6f)>=0&&!p.shoulders(),
                "eyes plus shoulder");
        float[][] crossing=clipped(.66f,true,true);
        crossing[5][2]=crossing[6][2]=0;
        check(p.update(crossing,t+=50,1.6f)>.60f,"current hips and eyes when both shoulders are missing");
        check(p.update(hips,t+=50,1.6f)<0,"hip-only time bound");
        check(!p.shoulders(),"weak pose cannot calibrate");
        p.update(upperBody(.4f,true),t+=50,1.6f);
        p.update(upperBody(.4f,true),t+=50,1.6f);
        float[][] mixed=clipped(.60f,true,true);
        mixed[5][1]=.94f;
        mixed[1][2]=mixed[2][2]=0;
        check(p.update(mixed,t+=50,1.6f)<0,"inconsistent hip and shoulder");
        p.update(upperBody(.4f,true),t+=50,1.6f);
        p.update(upperBody(.4f,true),t+=50,1.6f);
        for(int i=0;i<24;i++)check(p.update(clipped(.6f,true,false),t+=100,1.6f)>=0,"recent shoulder reference");
        check(p.update(clipped(.6f,true,false),t+=100,1.6f)<0,"partial observation time bound");
        p.update(upperBody(.4f,true),t+=50,1.6f);
        p.update(upperBody(.4f,true),t+=50,1.6f);
        check(p.update(new float[17][3],t+=50,1.6f)<0&&!p.shoulders(),"true loss cannot coast");
        check(p.update(clipped(.60f,true,true),t+=50,1.6f)<0,"no fallback after loss");
        check(p.update(upperBody(.4f,true),t+=50,1.6f)<0,"loss requires fresh confirmation");
        near(p.update(upperBody(.4f,true),t+=50,1.6f),.60f,.0001f,"recover");
        p.reset();
        check(!p.shoulders()&&p.update(clipped(.6f,true,true),t+=50,1.6f)<0,"reset clears body references");
    }

    private static final class Phone {
        final DriveControls.Flick filter=new DriveControls.Flick();
        final int dt;
        int rotation,time,count;
        Phone(int rotation,int dt){this.rotation=rotation;this.dt=dt;}

        void sample(float right,float up,float out){
            // A slightly tilted grip, with 1 g split between up and out.
            float u=up+8.8f,r=right+.4f;
            float z=out+4.3f+.04f*(float)Math.sin(time*.03);
            float x,y;
            switch(rotation){
                case 1:x=u;y=-r;break;
                case 2:x=-r;y=-u;break;
                case 3:x=-u;y=r;break;
                default:x=r;y=u;
            }
            if(filter.update(time,rotation,x,y,z))count++;
            time+=dt;
        }
        void hold(int duration,float right,float up,float out){
            for(int ms=0;ms<duration;ms+=dt)sample(right,up,out);
        }
        void rest(int duration){hold(duration,0,0,0);}
        void flick(float sign){
            hold(90,2.15f*sign,.3f,-.4f);
            hold(80,-1.95f*sign,-.2f,.2f);
            hold(50,1.95f*sign,.1f,0);
            hold(50,-1.6f*sign,.1f,0);
        }
    }

    private static void flick(int rotation,int dt){
        Phone p=new Phone(rotation,dt);
        p.flick(1);
        check(p.count==0&&!p.filter.ready(),"ignore motion while picking phone up");
        p.rest(500);
        check(p.filter.ready(),"armed after settling");
        p.flick(1);
        check(p.count==1,"one command per rightward flick including rebound");
        p.rest(290);
        p.flick(1);
        check(p.count==2,"a new flick after settling");
        p.rest(360);
        p.flick(-1);
        p.rest(320);
        check(p.count==2,"leftward flick and its positive brake ignored");
        p.hold(90,2,8,0);
        p.hold(90,-2,-7,0);
        p.rest(400);
        p.hold(80,2,0,9);
        p.hold(80,-2,0,-7);
        p.rest(400);
        check(p.count==2,"vertical and depth shocks ignored");
        p.sample(14,0,0);
        p.sample(-12,0,0);
        p.rest(400);
        check(p.count==2,"single sample spike ignored");
        p.hold(450,2.8f,0,0);
        p.rest(1100);
        for(int t=0;t<6000;t+=dt){
            float drift=1.7f*(float)Math.sin(t*.002);
            p.sample(drift+.1f*(float)Math.cos(t),0,0);
        }
        p.rest(700);
        check(p.count==2,"no command from a tilt, drift, or stillness");
        p.flick(1);
        check(p.count==3,"rearmed after drift");
        p.rest(400);
        p.hold(90,2.9f,0,0);
        p.rotation=(rotation+2)%4;
        p.hold(90,-2.9f,0,0);
        check(!p.filter.ready()&&p.count==3,"discard a gesture spanning a rotation");
        p.rest(480);
        p.flick(1);
        check(p.count==4,"rightward gesture after rotation");
        p.rest(400);
        p.hold(80,3,0,0);
        p.time+=400;
        p.sample(-3,0,0);
        check(p.count==4&&!p.filter.ready(),"sensor gap clears old gesture");
        p.rest(450);
        check(p.filter.ready(),"sensor gap recovers");
        // A smooth 240 ms movement, with small incidental pitch and yaw.
        // At 2.5 m/s² peak the displacement is only about 2.3 cm.
        for(int t=0;t<240;t+=dt){
            double cycle=2*Math.PI*t/240;
            p.sample(2.5f*(float)Math.sin(cycle),.41f*(float)Math.cos(cycle),.28f*(float)Math.sin(cycle*2));
        }
        check(p.count==5,"small continuous flick");
        p.rest(440);
        p.hold(80,2.5f,0,0);
        p.sample(Float.NaN,0,0);
        p.sample(-3,0,0);
        check(!p.filter.ready()&&p.count==5,"invalid data disarms gesture");
        p.rest(450);
        p.filter.reset();
        check(!p.filter.ready(),"stop clears readiness");
    }

    public static void main(String[] args){
        for(int dt:new int[]{16,33,50,83,125})position(dt);
        for(int dt:new int[]{16,33,50,83,125,167,250}){sprint(dt,false);sprint(dt,true);}
        partial();
        interference();
        for(int rotation=0;rotation<4;rotation++)
            for(int dt:new int[]{10,16,20,25,33,40,50})flick(rotation,dt);
        System.out.println("Drive controls passed: mirrored upper body, 4–60 fps sprints, partial poses, loss/recovery, 4 sensor rotations, 20–100 Hz");
    }
}
