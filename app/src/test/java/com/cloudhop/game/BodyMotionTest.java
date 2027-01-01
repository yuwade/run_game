package com.cloudhop.game;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** Standalone deterministic checks, runs on a JDK without an Android device. */
public final class BodyMotionTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    // Anatomical coordinates in standing-height units. From the front, the
    // player's left projects to the RIGHT of the camera frame. The other
    // projection also exercises orientation handling independently of the UI.
    static final class Player {
        final float[][] p = new float[17][3];
        final float aspect, height, sign;
        Player(float aspect,float height,int sign) {
            this.aspect=aspect;
            this.height=height;
            this.sign=sign;
            point(0,0,.075f);
            for (int side=0;side<2;side++) {
                int f=side==0?1:-1;
                point(5+side,f*.105f,.17f);
                point(7+side,f*.135f,.32f);
                point(9+side,f*.14f,.48f);
                point(11+side,f*.075f,.50f);
                point(13+side,f*.067f,.735f);
                point(15+side,f*.06f,.975f);
            }
        }
        Player() { this(.75f,.68f,1); }
        Player point(int i,float x,float y) {
            p[i]=new float[]{.18f+y*height,.5f+sign*x*height/aspect,.86f};
            return this;
        }
        Player up(int side) {
            int f=side==0?1:-1;
            return point(7+side,f*.14f,.035f).point(9+side,f*.13f,-.116f);
        }
        Player leg(int side) {
            int f=side==0?1:-1;
            return point(13+side,f*.12f,.541f).point(15+side,f*.115f,.773f);
        }
        Player horizontal() {
            for (int side=0;side<2;side++) {
                int f=side==0?1:-1;
                point(7+side,f*.263f,.17f).point(9+side,f*.413f,.17f);
            }
            return this;
        }
        Player apart() {
            return point(13,.156f,.75f).point(14,-.156f,.75f)
                    .point(15,.235f,.98f).point(16,-.235f,.98f);
        }
        Player bend(int angle,float hipDrop) {
            float sin=(float)Math.sin(Math.toRadians(angle));
            float cos=(float)Math.cos(Math.toRadians(angle));
            for (int side=0;side<2;side++) {
                int f=side==0?1:-1;
                point(11+side,f*.075f,.50f+hipDrop);
                point(5+side,.33f*sin+f*.105f*cos,.50f+hipDrop-.33f*cos+f*.105f*sin);
            }
            return this;
        }
        Player shift(float offset) {
            for (float[] joint:p) joint[0]+=offset*height;
            return this;
        }
        Player duck() {
            for(int i=5;i<=12;i++) p[i][0]+=.19f*height;
            for(int i=13;i<=14;i++) p[i][0]+=.075f*height;
            return this;
        }
    }

    private static final class Run {
        final BodyMotion m=new BodyMotion();
        int t,dt;
        Run(int dt) { this.dt=dt; }
        BodyMotion.Result step(Player frame) {
            return m.update(frame.p,t+=dt,frame.aspect);
        }
        void expect(Player frame,String action) {
            BodyMotion.Result r=step(frame);
            int elapsed=0;
            while(elapsed<160) {
                r=step(frame);
                elapsed+=dt;
            }
            check(r.pose.equals(action),action+" detected as "+r.pose+" ("+r.hint+")");
            check(r.calibrated && !r.hint.isEmpty(),"calibration retained for "+action);
        }
        void calibrate(Player frame) {
            int start=t;
            while(t-start<850)step(frame);
            expect(frame,"STAND");
        }
    }

    private static void testActions(int dt,float aspect,float height,int sign) {
        Run run=new Run(dt);
        Player stand=new Player(aspect,height,sign);
        run.calibrate(stand);
        for (int side=0;side<2;side++) {
            String limb=side==0?"L":"R";
            run.expect(new Player(aspect,height,sign).up(side),"HAND_"+limb);
            run.expect(new Player(aspect,height,sign).leg(side),"LEG_"+limb);
            for (int leg=0;leg<2;leg++) {
                run.expect(new Player(aspect,height,sign).up(side).leg(leg),
                        "HAND_"+limb+"_LEG_"+(leg==0?"L":"R"));
            }
            // At 90° both shoulders have the same x. Direction must still be
            // taken from the calibrated anatomy, not shoulder order this frame.
            int direction=side==0?1:-1;
            for(int angle:new int[]{45,70,90,98}) {
                run.expect(new Player(aspect,height,sign).bend(direction*angle,.025f),"BEND_"+limb);
            }
            run.expect(stand,"STAND");
        }
        run.expect(new Player(aspect,height,sign).up(0).up(1),"HAND_BOTH");
        run.expect(new Player(aspect,height,sign).horizontal().apart(),"STAR");
        run.expect(stand,"STAND");
    }

    private static void testPartial() {
        Run run=new Run(33);
        Player stand=new Player();
        Player hidden=new Player();
        hidden.p[10][2]=.04f;
        Player[] ambiguous={
            new Player().horizontal(),new Player().apart(),new Player().up(0).up(1).leg(0),
            new Player().point(9,.21f,.18f),new Player().point(15,.1f,.89f),
            new Player().point(9,-.01f,.41f).point(10,.01f,.41f),
            new Player().up(0).point(9,.18f,.065f),
            new Player().bend(27,.12f),hidden
        };
        for(Player p:ambiguous){
            for(int i=0;i<32;i++)check(!run.step(p).calibrated,"reject partial calibration");
        }
        run.calibrate(stand);
        for(Player p:ambiguous)run.expect(p,"OTHER");
        run.expect(stand,"STAND");
        run.expect(new Player().point(15,.124f,.97f).point(16,-.124f,.97f),"OTHER");
        // Left wrist crossing the body must not swap the anatomical side.
        run.expect(new Player().up(0).point(9,-.05f,-.03f),"HAND_L");
        run.expect(stand,"STAND");
        check(run.step(new Player().up(1)).pose.equals("OTHER"),"reject a one-frame hand detection");
        run.expect(stand,"STAND");
        Player rising=new Player().leg(0);
        for(int i=5;i<=12;i++)rising.p[i][0]-=.07f*rising.height;
        for(int i=0;i<8;i++)check(!run.step(rising).pose.equals("JUMP"),"leg is not jump");
        run.expect(rising,"LEG_L");
        Player startStep=new Player().point(13,.10f,.63f).point(15,.10f,.887f).point(16,-.06f,.945f);
        for(int i=5;i<=12;i++)startStep.p[i][0]-=.07f*startStep.height;
        for(int i=0;i<10;i++)check(!run.step(startStep).pose.equals("JUMP"),"weight shift before knee raise");
        run.expect(stand,"STAND");
        Player incomplete=new Player().leg(1);
        incomplete.p[13][2]=.01f;
        run.expect(incomplete,"OTHER");
        run.expect(stand,"STAND");
        Player bad=new Player().up(0);
        bad.p[9][1]=Float.NaN;
        run.expect(bad,"OTHER");
    }

    private static void testMotion(int dt) {
        Run run=new Run(dt);
        Player stand=new Player(),duck=new Player().duck(),jump=new Player().shift(-.10f);
        Player empty=new Player();
        for(float[] p:empty.p)p[2]=0;
        check(run.step(empty).pose.equals("LOST"),"empty scene");
        check(!run.step(duck).calibrated,"do not calibrate when crouching");
        run.calibrate(stand);
        for(int i=0;i<60;i++){
            Player noise=new Player();
            float offset=.012f*(float)Math.sin(i*.4);
            for(int j=5;j<=12;j++)noise.p[j][0]+=offset;
            check(run.step(noise).pose.equals("STAND"),"standing noise");
        }
        Player heelsDown=new Player();
        for(int j=5;j<=12;j++)heelsDown.p[j][0]-=.075f;
        check(!run.step(heelsDown).pose.equals("JUMP"),"reject jump when feet planted");
        check(run.step(jump).pose.equals("JUMP"),"jump on takeoff");
        check(run.step(empty).pose.equals("JUMP"),"brief occlusion");
        for(int i=0;i<60;i++){
            BodyMotion.Result r=run.step(jump);
            if(i*dt>800)check(!r.pose.equals("JUMP"),"no retrigger until landing");
        }
        run.expect(stand,"STAND");
        check(run.step(duck).pose.equals("DUCK"),"crouch");
        check(run.step(duck).pose.equals("DUCK"),"sustained crouch");
        run.expect(stand,"STAND");
        check(run.step(jump).pose.equals("JUMP"),"jump again");
        run.t+=220;
        run.expect(stand,"STAND");
        run.t+=300;
        check(run.step(empty).pose.equals("LOST"),"lost player");
        run.t+=2700;
        check(!run.step(empty).calibrated,"clear stale baseline");
        check(!run.step(stand).calibrated,"need recalibration");
        run.m.reset();
    }

    // Front-facing march. The ankle trails the knee, the trunk bobs, and the
    // supporting foot stays down except for a short running flight phase.
    private static Player stride(int ms,int period,int lead,boolean running) {
        Player frame=new Player(.75f,.63f,lead);
        double phase=Math.PI*ms/period;
        float wave=(float)Math.sin(phase)*lead;
        float delayed=(float)Math.sin(phase-.14)*lead;
        float air=running?Math.max(0,1-3.6f*Math.abs(wave))*Math.min(1,ms/170f):0;
        float bob=running?.02f+.043f*air:.009f*wave*wave;
        for(int i=5;i<=12;i++)frame.p[i][0]-=bob*frame.height;
        for(int s=0;s<2;s++){
            int side=s==0?1:-1;
            float knee=Math.max(0,wave*side)*(running?.115f:.047f);
            float foot=Math.max(0,delayed*side)*(running?.148f:.061f);
            frame.p[13+s][0]-=(knee+air*.035f)*frame.height;
            frame.p[15+s][0]-=(foot+air*.043f)*frame.height;
            frame.p[9+s][0]-=(.075f+.075f*wave*side)*frame.height;
        }
        for(int i=5;i<=16;i++){
            frame.p[i][0]+=.004f*frame.height*(float)Math.sin(i*1.73+ms*.042);
        }
        return frame;
    }

    private static Run calibrated(int dt,int side) {
        Run run=new Run(dt);
        run.calibrate(new Player(.75f,.63f,side));
        return run;
    }

    // A low, relaxed step. On a front view the ankle may barely clear the
    // ground, or the camera may see much less knee motion than heel lift.
    private static Player shortStride(int ms,int period,int lead,float knee,float ankle) {
        Player p=new Player(.75f,.63f,lead);
        double phase=Math.PI*ms/period;
        float wave=lead*(float)Math.sin(phase);
        float delayed=lead*(float)Math.sin(phase-.30);
        for(int s=0;s<2;s++){
            int direction=s==0?1:-1;
            p.p[13+s][0]-=p.height*knee*Math.max(0,direction*wave);
            p.p[15+s][0]-=p.height*ankle*Math.max(0,direction*delayed);
        }
        for(int i=5;i<=16;i++){
            if(i<=12)p.p[i][0]-=p.height*.012f*wave*wave;
            p.p[i][0]+=p.height*.0018f*(float)Math.sin(ms*.043+i*1.21);
        }
        return p;
    }

    private static void testShortStrides(int dt,int period,int lead) {
        for(float[] amplitude:new float[][]{{.021f,.028f},{.009f,.048f},{.046f,.010f}}){
            Run run=calibrated(dt,lead);
            Gait wanted=period<500?Gait.RUN:Gait.WALK;
            int correct=0,total=0;
            String sample=" dt="+dt+" period="+period+" lead="+lead+" knee="+amplitude[0];
            Player p=null;
            for(int t=0;t<=period*12+period/2;t+=dt){
                p=shortStride(t,period,lead,amplitude[0],amplitude[1]);
                BodyMotion.Result r=run.step(p);
                check(!r.pose.equals("JUMP")&&!r.pose.equals("DUCK"),"small step pose"+sample);
                if(t<period*2)check(r.gait==Gait.IDLE,"need a third small step"+sample);
                if(t>=period*3){
                    total++;
                    if(r.gait==wanted)correct++;
                }
            }
            check(correct>=total*.90f,"small "+wanted+sample+" matched "+correct+"/"+total);
            for(int t=dt;t<1400;t+=dt){
                BodyMotion.Result r=run.step(p);
                if(t>=750)check(r.gait==Gait.IDLE,"held small step"+sample);
            }
        }
    }

    private static void testStepDropout(int dt) {
        for(int period:new int[]{380,670})for(int frames=1;frames<=2;frames++){
            Run run=calibrated(dt,1);
            Gait wanted=period<500?Gait.RUN:Gait.WALK;
            String sample=" dt="+dt+" period="+period+" frames="+frames;
            int t=0;
            for(;t<period*5+period/4;t+=dt)
                run.step(shortStride(t,period,1,.021f,.028f));
            check(run.step(shortStride(t,period,1,.021f,.028f)).gait==wanted,"before dropout"+sample);
            for(int i=0;i<frames;i++){
                Player p=shortStride(t+=dt,period,1,.021f,.028f);
                int joint=i==0?15:14;
                p.p[joint][2]=.07f;
                p.p[joint][0]=.02f;
                check(run.step(p).gait==Gait.IDLE,"ignore unreliable sample"+sample);
            }
            int recovered=0;
            for(int elapsed=dt;elapsed<=period*2;elapsed+=dt){
                BodyMotion.Result r=run.step(shortStride(t+=dt,period,1,.021f,.028f));
                if(elapsed==dt)check(r.gait==Gait.IDLE,"no replay after dropout"+sample);
                if(r.gait==wanted&&recovered==0)recovered=elapsed;
            }
            check(recovered>0&&recovered<=period+dt,"recover within next step"+sample+" t="+recovered);
        }
        Run run=inMotion(dt);
        Player hidden=stride(1800,320,1,true);
        hidden.p[14][2]=.01f;
        run.step(hidden);
        Player held=stride(1990,320,1,true);
        for(int t=0;t<1500;t+=dt)
            check(run.step(held).gait==Gait.IDLE,"frozen recovery cannot resume old gait");
    }

    private static void testSmallStepNoise(int dt) {
        Run run=calibrated(dt,1);
        java.util.Random random=new java.util.Random(9886+dt);
        for(int t=0;t<30000;t+=dt){
            Player p=new Player(.75f,.63f,1);
            for(int i=5;i<=16;i++)
                p.p[i][0]+=p.height*(.012f*(2*random.nextFloat()-1)+.009f*(float)Math.sin(t*.02));
            check(run.step(p).gait==Gait.IDLE,"random stationary jitter");
        }
        // Side-to-side rocking produces a changing left/right difference
        // without a meaningful lift relative to the calibrated floor.
        for(int t=0;t<5000;t+=dt){
            Player p=new Player(.75f,.63f,1);
            float tilt=.011f*p.height*(float)Math.sin(t*Math.PI/500);
            for(int i=13;i<=16;i++)p.p[i][0]+=(i%2==0?tilt:-tilt);
            check(run.step(p).gait==Gait.IDLE,"rocking with planted feet");
        }
        for(int side=0;side<2;side++){
            run=calibrated(dt,1);
            for(int t=0;t<6000;t+=dt){
                Player p=shortStride(t,370,1,.022f,.029f);
                p.p[13+side][0]=.18f+.735f*p.height;
                p.p[15+side][0]=.18f+.975f*p.height;
                check(run.step(p).gait==Gait.IDLE,"repeated short lift on one side");
            }
        }
    }

    private static void testCadence(int dt,int period,int lead) {
        boolean fast=period<500;
        Gait wanted=fast?Gait.RUN:Gait.WALK;
        Run run=calibrated(dt,lead);
        int correct=0,observed=0;
        Player frame=null;
        String sample=" period="+period+" dt="+dt+" lead="+lead;
        for(int t=0;t<=period*10+period/2;t+=dt){
            frame=stride(t,period,lead,fast);
            BodyMotion.Result r=run.step(frame);
            if(t<period)check(r.gait==Gait.IDLE,"single step"+sample);
            check(!r.pose.equals("JUMP")&&!r.pose.equals("DUCK"),"spurious "+r.pose+sample+" t="+t);
            if(t>=period*3){
                observed++;
                if(r.gait==wanted)correct++;
            }
        }
        check(correct>=observed*.93f,"unstable "+wanted+sample+" matched "+correct+"/"+observed);
        // Freezing on a raised foot cannot renew the movement watchdog.
        for(int t=dt;t<=1700;t+=dt) {
            BodyMotion.Result r=run.step(frame);
            if(t>=750)check(r.gait==Gait.IDLE,"frozen frame"+sample);
        }
    }

    private static void testStill(int dt) {
        Run run=calibrated(dt,1);
        for(int t=0;t<4500;t+=dt){
            Player p=new Player(.75f,.63f,1);
            for(int i=5;i<=16;i++){
                p.p[i][0]+=p.height*(.011f*(float)Math.sin(t*.035+i*1.62)+.008f*(float)Math.sin(t*.023));
            }
            check(run.step(p).gait==Gait.IDLE,"standing noise");
        }
        for(int side=0;side<2;side++){
            run=calibrated(dt,1);
            for(int t=0;t<5500;t+=dt){
                Player p=new Player(.75f,.63f,1);
                float pulse=.5f*(1-(float)Math.cos(t*Math.PI/330));
                p.p[13+side][0]-=pulse*.14f*p.height;
                p.p[15+side][0]-=pulse*.19f*p.height;
                check(run.step(p).gait==Gait.IDLE,"same leg repeated");
            }
        }
        for(int t=0;t<5000;t+=dt){
            Player p=stride(t,380,1,true);
            // Knee motion without corresponding ankle lift.
            p.p[15][0]=p.p[16][0]=.18f+.975f*p.height;
            check(run.step(p).gait==Gait.IDLE,"knees only");
        }
        for(int t=0;t<5000;t+=dt){
            Player p=stride(t,380,1,true);
            p.p[13][0]=p.p[14][0]=.18f+.735f*p.height;
            check(run.step(p).gait==Gait.IDLE,"ankles only");
        }
        for(Player held:new Player[]{new Player().leg(0),new Player().up(1).leg(1),
                new Player().horizontal().apart(),new Player().up(0),new Player().duck(),
                new Player().bend(85,0),new Player().shift(-.10f)}){
            Run staticPose=new Run(dt);
            staticPose.calibrate(new Player());
            for(int t=0;t<3300;t+=dt)check(staticPose.step(held).gait==Gait.IDLE,"static pose");
        }
    }

    private static Player tilt(Player player){
        for(int i=13;i<=16;i++)player.p[i][0]+=(i%2==0?-.023f:.023f)*player.height;
        return player;
    }

    private static void testCalibrationOffsets(int dt){
        // Left-right bias at rest exceeds the step threshold. An uncorrected
        // detector would treat the return of one raised foot as a second step.
        Run run=new Run(dt);
        run.calibrate(tilt(new Player(.75f,.63f,1)));
        for(int t=0;t<4600;t+=dt){
            Player p=tilt(new Player(.75f,.63f,1));
            float pulse=.5f*(1-(float)Math.cos(t*Math.PI/355));
            p.p[13][0]-=pulse*.13f*p.height;
            p.p[15][0]-=pulse*.17f*p.height;
            check(run.step(p).gait==Gait.IDLE,"tilted neutral is not a step");
        }
        // Irregular frame arrivals and raised hands must not mask the feet.
        int i=0;
        for(int t=0;t<5000;t+=run.dt){
            run.dt=dt+(i++%3-1)*dt/7;
            Player p=tilt(stride(t,680,1,false)).up(0).up(1);
            if(t>2000)check(run.step(p).gait==Gait.WALK,"tilted walk with raised arms");
            else run.step(p);
        }
    }

    private static Run inMotion(int dt) {
        Run run=calibrated(dt,1);
        BodyMotion.Result r=null;
        for(int t=0;t<=1780;t+=dt)r=run.step(stride(t,320,1,true));
        check(r.gait==Gait.RUN,"precondition: running");
        return run;
    }

    private static void testGaitTransitions(int dt) {
        Run run=calibrated(dt,1);
        for(int period:new int[]{720,320,780,410}){
            BodyMotion.Result result=null;
            for(int t=0;t<period*6;t+=dt)result=run.step(stride(t,period,1,period<500));
            check(result.gait==(period<500?Gait.RUN:Gait.WALK),"speed change "+period);
        }
        Player standing=new Player(.75f,.63f,1);
        for(int t=dt;t<1500;t+=dt){
            BodyMotion.Result r=run.step(standing);
            if(t>=750)check(r.gait==Gait.IDLE&&r.pose.equals("STAND"),"halt");
        }
        run=inMotion(dt);
        BodyMotion.Result r=run.step(new Player(.75f,.63f,1).shift(-.11f));
        check(r.pose.equals("JUMP")&&r.gait==Gait.IDLE,"deliberate jump after steps");
        run=inMotion(dt);
        r=run.step(new Player(.75f,.63f,1).duck());
        check(r.pose.equals("DUCK")&&r.gait==Gait.IDLE,"squat stops travel");
        for(int joint:new int[]{5,11,13,14,15,16}){
            run=inMotion(dt);
            Player hidden=stride(1800,320,1,true);
            hidden.p[joint][2]=.01f;
            check(run.step(hidden).gait==Gait.IDLE,"missing joint "+joint);
            check(run.step(stride(1970,320,1,true)).gait==Gait.IDLE,"no old cadence on recovery");
        }
        run=inMotion(dt);
        Player crossed=stride(1800,320,1,true);
        float[] swap=crossed.p[15];
        crossed.p[15]=crossed.p[16];
        crossed.p[16]=swap;
        check(run.step(crossed).gait==Gait.IDLE,"ambiguous ankle assignment");
        run=inMotion(dt);
        Player held=new Player(.75f,.63f,1).leg(0).up(1);
        for(int t=dt;t<=1650;t+=dt){
            r=run.step(held);
            if(t>=750)check(r.gait==Gait.IDLE&&r.pose.equals("HAND_R_LEG_L"),"held obstacle pose");
        }
        run=inMotion(dt);
        Player lost=new Player();
        for(float[] p:lost.p)p[2]=0;
        check(run.step(lost).gait==Gait.IDLE,"pose grace cannot keep moving");
        run.t+=300;
        check(run.step(lost).pose.equals("LOST"),"sustained tracking loss");
        run=inMotion(dt);
        run.t+=500;
        check(run.step(stride(1900,320,1,true)).gait==Gait.IDLE,"frame gap");
        run=inMotion(dt);
        run.m.reset();
        r=run.step(standing);
        check(!r.calibrated&&r.gait==Gait.IDLE,"manual reset");
    }

    private static void testInput(int angle, int[] expected) {
        int w = 640, h = 480;
        byte[] frame = new byte[w * h * 3 / 2];
        Arrays.fill(frame, w * h, frame.length, (byte)128);
        // Each quadrant has a different gray level, in original sensor orientation.
        int[] levels = {16, 89, 162, 235};
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            frame[y * w + x] = (byte)levels[(x >= w/2 ? 1 : 0) + (y >= h/2 ? 2 : 0)];
        }
        MoveNetInput prep = new MoveNetInput(w, h, angle);
        ByteBuffer rgb = prep.convert(frame);
        check(rgb.remaining() == 192 * 192 * 3, "RGB tensor size");
        for (int i = 0; i < 4; i++) {
            int x = (i % 2 == 0 ? 48 : 144), y = (i < 2 ? 48 : 144);
            for (int c = 0; c < 3; c++) {
                int value = rgb.get((y * 192 + x) * 3 + c) & 255;
                check(Math.abs(value - expected[i]) <= 1, "rotation " + angle);
            }
        }
        float[][] points = new float[][]{{.5f, .5f, 1}, {.125f, .125f, 1}, {.03f, .03f, 1}};
        prep.unpad(points);
        check(points[0][0] == .5f && points[0][1] == .5f, "center invariant");
        check(points[1][angle % 180 == 0 ? 0 : 1] == 0, "pad edge maps to zero");
        check(points[2][2] == 0, "ignore padding detection");
    }

    public static void main(String[] args) {
        for(int dt:new int[]{33,65,120}){
            testMotion(dt);
            testActions(dt,.75f,.68f,1);
            testActions(dt,.5625f,.52f,1);
            testActions(dt,.75f,.62f,-1);
        }
        testPartial();
        for(int dt:new int[]{33,50,67,83,100,125}){
            for(int period:new int[]{260,330,430,600,730,820}){
                testCadence(dt,period,1);
                testCadence(dt,period,-1);
            }
            for(int period:new int[]{260,320,420,630,820}){
                testShortStrides(dt,period,1);
                testShortStrides(dt,period,-1);
            }
            testStepDropout(dt);
            testSmallStepNoise(dt);
            testStill(dt);
            testCalibrationOffsets(dt);
            testGaitTransitions(dt);
        }
        testInput(0, new int[]{0,85,170,255});
        testInput(90, new int[]{170,0,255,85});
        testInput(180, new int[]{255,170,85,0});
        testInput(270, new int[]{85,255,0,170});
        System.out.println("Pose, gait (72 regular + 180 small, 8–30 fps), dropout, stop and NV21 checks passed");
    }
}
