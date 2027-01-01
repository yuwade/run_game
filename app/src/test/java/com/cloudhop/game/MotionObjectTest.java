package com.cloudhop.game;

/** Feed real Y planes into the steering path, without pose landmarks or Android. */
public final class MotionObjectTest {
    private static final int W=320,H=180;

    private static void check(boolean ok,String reason){
        if(!ok)throw new AssertionError(reason);
    }
    private static void near(float x,float expected,float tolerance,String reason){
        check(Math.abs(x-expected)<=tolerance,reason+" expected "+expected+", got "+x);
    }

    private static final class Camera {
        final int fps;
        final MotionObject tracker;
        final byte[] empty=new byte[W*H],plane=new byte[W*H];
        final int[] sensor=new int[W*H];
        int frame;
        long now;

        Camera(int rotation,int fps){this(rotation,fps,-1);}
        Camera(int rotation,int fps,float initialObject){
            this.fps=fps;
            int width=rotation%180==0?W:H,height=rotation%180==0?H:W;
            tracker=new MotionObject(width,height,rotation);
            // Project sensor pixels into the upright mirrored preview. Drawing
            // then uses preview coordinates just like the range controls.
            for(int y=0;y<height;y++)for(int x=0;x<width;x++){
                int u,v;
                switch(rotation){
                    case 90: u=height-1-y;v=x;break;
                    case 180: u=width-1-x;v=height-1-y;break;
                    case 270: u=y;v=width-1-x;break;
                    default: u=x;v=y;
                }
                sensor[v*W+W-1-u]=y*width+x;
                empty[y*width+x]=(byte)(86+((u/14+v/17)%5)*9);
            }
            for(int i=0;i<=fps/2;i++)check(read(initialObject,false)==-1,"unchanged scene acquired");
        }

        private float submit(){
            now=1000+Math.round(1000f*frame++/fps);
            return tracker.update(plane,now);
        }
        void backgroundOnly(){
            int seed=32;
            for(int exposure:new int[]{0,44,7,-39,0}){
                for(int k=0;k<8;k++){
                    for(int i=0;i<empty.length;i++){
                        seed=seed*1664525+1013904223;
                        plane[i]=(byte)(empty[i]+exposure+(seed>>>29)-4);
                    }
                    check(submit()==-1,"noise or exposure triggered steering");
                }
            }
        }
        private void rect(int x,int y,int width,int height,int luma){
            for(int row=y;row<y+height;row++)for(int col=Math.max(0,x);col<Math.min(W,x+width);col++)
                plane[sensor[row*W+col]]=(byte)luma;
        }
        float read(float center,boolean tall){
            System.arraycopy(empty,0,plane,0,empty.length);
            if(center>=0){
                int x=Math.round(W*center);
                if(tall){
                    rect(x-11,16,22,21,36);
                    rect(x-18,37,36,73,27);
                    rect(x-15,110,11,52,36);
                    rect(x+4,110,11,52,36);
                }else rect(x-8,56,16,18,208);
            }
            return submit();
        }
    }

    private static void sceneChanges(){
        // A target is already present when the lens opens. Once it moves,
        // the revealed patch of wall must not become a competing target.
        Camera c=new Camera(0,30,.73f);
        for(int i=0;i<15;i++){
            float x=c.read(.15f,false);
            if(i>=2)near(x,.15f,.03f,"follow subject, not the wall");
        }
        for(int i=0;i<15;i++)check(c.read(-1,false)==-1,"ghost at initial position");
        // A scene cut or camera shake affecting the entire textured field
        // must not count as another moving object.
        for(int j=0;j<8;j++){
            for(int i=0;i<c.plane.length;i++)
                c.plane[i]=(byte)(((i/10+j)%2==0)?190:28);
            check(c.submit()==-1,"whole scene change moved the car");
        }
        c.frame+=30;
        check(c.read(.26f,false)==-1,"stalled stream used an old reference");
    }

    private static void texturedBackground(){
        // A solid toy obscures the texture of furniture behind it. Interior
        // texture loss must not reject the object or make the wall the target.
        Camera c=new Camera(0,60);
        for(int size:new int[]{1,3,5,9,16,32,64}){
            for(int j=0;j<H;j++)for(int i=0;i<W;i++)
                c.empty[j*W+i]=(byte)(((i/size+j/size)&1)==0?70:145);
            c.tracker.reset();
            check(c.read(-1,false)==-1,"new background");
            for(int i=0;i<65;i++){
                float x=.10f+.8f*Math.min(1,i/18f);
                near(c.read(x,false),x,.025f,"solid object on a pattern "+size);
            }
            for(int i=0;i<7;i++)check(c.read(-1,false)<0,"wall became a false target "+size);
        }
    }

    private static void track(int angle,int fps,boolean tall){
        Camera c=new Camera(angle,fps);
        String name=angle+" degrees "+fps+" fps "+(tall?"silhouette":"block");
        for(int i=0;i<3*fps;i++){
            float x=c.read(.1f,tall);
            if(i>=fps/3)near(x,.1f,.03f,"hold "+name);
        }
        int count=Math.round(fps*.3f);
        for(int i=1;i<=count;i++){
            float target=.1f+.8f*i/count;
            float x=c.read(target,tall);
            if(i*2>=count)near(x,target,.11f,"sprint "+name);
        }
        for(int i=0;i<fps/4;i++)near(c.read(.9f,tall),.9f,.04f,"brake "+name);
        for(int i=1;i<=count;i++){
            float target=.9f-.8f*i/count;
            float x=c.read(target,tall);
            if(i*2>=count)near(x,target,.11f,"reverse "+name);
        }
        for(int i=1;i<=fps*2;i++){
            float target=.1f+.4f*i/(fps*2);
            near(c.read(target,tall),target,.045f,"slow move "+name);
        }
        for(int i=0;i<3*fps;i++)near(c.read(.5f,tall),.5f,.03f,"midway hold "+name);
        for(int i=0;i<fps;i++){
            float x=c.read(-1,tall);
            if(i>=fps/6)check(x==-1,"empty room retained old target "+name);
        }
    }

    private static void calibrateAndRace(int fps){
        Camera c=new Camera(0,fps);
        DriveRange.Calibration capture=new DriveRange.Calibration();
        for(int i=0;i<2*fps;i++)capture.sample(c.read(.14f,false),c.now);
        check(capture.step()==1,"left calibration");
        for(int i=0;i<fps;i++)capture.sample(c.read(.14f+.68f*i/fps,false),c.now);
        check(capture.step()==1,"motion counted as right hold");
        for(int i=0;i<2*fps;i++)capture.sample(c.read(.82f,false),c.now);
        check(capture.step()==2,"right calibration");
        DriveRange range=capture.result();
        near(range.left,.14f,.02f,"left endpoint");
        near(range.right,.82f,.02f,"right endpoint");

        RaceSession game=new RaceSession(false,1,sound->{});
        for(int i=0;i<4*fps;i++){
            float axis=range.axis(c.read(.14f,false));
            game.tick(1f/fps,axis,axis>=0);
        }
        check(game.stage==RaceSession.Stage.RUN&&game.race.slams==1,"start gate or first strike");
        // Move after the first hammer lifts. Only the image can move the car.
        int count=Math.round(.4f*fps);
        for(int i=1;i<=fps;i++){
            float axis=range.axis(c.read(.14f+.70f*Math.min(1f,(float)i/count),false));
            game.tick(1f/fps,axis,axis>=0);
            if(i==count/2)check(game.race.x>HammerRace.START+80,"car lagged behind object");
        }
        check(game.stage==RaceSession.Stage.WIN&&game.failures==0,"object-controlled crossing");
    }

    public static void main(String[] args){
        new Camera(0,30).backgroundOnly();
        texturedBackground();
        sceneChanges();
        for(int fps:new int[]{15,30,60}){
            for(int angle:new int[]{0,90,180,270}){
                track(angle,fps,false);
                track(angle,fps,true);
            }
            calibrateAndRace(fps);
        }
        System.out.println("Motion object tracking passed rotations, exposure, holds, sprints, calibration and racing");
    }
}
