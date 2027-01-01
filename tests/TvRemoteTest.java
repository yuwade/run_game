package com.cloudhop.game;

import static com.cloudhop.game.TvRemote.Choice.*;
import static com.cloudhop.game.GameView.Page.*;
import static android.view.KeyEvent.*;
import java.util.ArrayDeque;

public final class TvRemoteTest {
    private static final TvRemote remote=new TvRemote();
    private static void expect(TvRemote.Choice choice){
        if(remote.selected!=choice)throw new AssertionError("Expected "+choice+", got "+remote.selected);
    }
    private static final class Endpoint implements RaceLink.Listener {
        final ArrayDeque<String> packets=new ArrayDeque<>();
        final RaceLink.Protocol link;
        int frames,dashes,statuses,level;
        float position;
        String stage;
        RangeMenu.Page setting;
        public void onRangeStep(RangeMenu.Page page){setting=page;}
        boolean handheld,ready;
        Endpoint(boolean controller){link=new RaceLink.Protocol(controller,this,packets::add);}
        void deliver(Endpoint peer){peer.link.receive(packets.remove());}
        public void onConnected(boolean connected){}
        public void onRaceStatus(int level,String stage){
            this.level=level;this.stage=stage;statuses++;
        }
        public void onDrive(boolean handheld,float position,boolean ready,boolean dash){
            this.handheld=handheld;this.position=position;this.ready=ready;frames++;
            if(dash)dashes++;
        }
    }
    // A newly paired race host sends LOST until it receives drive data.
    // Exercise that bootstrap with the real codec, including a dropped exit.
    private static void switchCapture(){
        String host="192.168.0.5";
        CaptureSwitch capture=new CaptureSwitch();
        capture.runner(host,"MENU",1);
        if(!capture.runner(host,"WAIT",141))throw new AssertionError("Initial CH1");
        RunnerModeInfo.Reporter reporter=new RunnerModeInfo.Reporter();
        reporter.request(RunnerModeInfo.REQUEST);
        String label=reporter.poll(143,Runner.Mode.CLASSIC,true,true);
        if(RunnerModeInfo.parse(label).mode!=Runner.Mode.CLASSIC||capture.runner(host,label,143))
            throw new AssertionError("Invalid mode description or metadata treated as task");
        Endpoint pad=new Endpoint(true),tv=new Endpoint(false);
        pad.link.reset(true);tv.link.reset(true);
        for(long at=260;at<=520;at+=130){
            tv.link.status(1,"LOST");
            tv.deliver(pad);
            boolean accepted=capture.race(host,pad.level,pad.stage,at);
            if(accepted!=(at==520))throw new AssertionError("Race handoff timing");
            if(capture.current(true,host,at))pad.link.drive(false,-1,false,false,at);
        }
        if(pad.packets.size()!=1||capture.current(false,host,521))throw new AssertionError("Leaked controls");
        pad.deliver(tv);
        if(tv.ready||tv.position!=-1||tv.handheld)throw new AssertionError("Camera not ready");
        for(RaceSession.Stage stage:RaceSession.Stage.values()){
            long now=650+130L*stage.ordinal();
            tv.link.status(2,stage.name());tv.deliver(pad);
            if(!capture.race(host,pad.level,pad.stage,now))throw new AssertionError("Rejected "+stage);
        }
        pad.link.drive(false,.75f,true,false,1450);
        pad.deliver(tv);
        if(!tv.ready||tv.handheld||tv.position!=.75f)throw new AssertionError("A mode position");
        capture.disconnected(true);
        capture.runner(host,"MENU",1460);
        if(!capture.runner(host,"MENU",1600)||capture.current(true,host,1600))
            throw new AssertionError("Return to TV home");
        System.out.println("CH1 menu and mode info -> CR1 LOST bootstrap and camera -> CH1 menu passed");
    }
    private static void racePackets(){
        Endpoint phone=new Endpoint(true),tv=new Endpoint(false);
        phone.link.drive(false,.5f,true,false,0);
        tv.link.status(1,"WAIT");
        phone.link.reset(true);tv.link.reset(true);
        phone.link.status(1,"RUN");
        tv.link.drive(false,.5f,true,false,0);
        if(!phone.packets.isEmpty()||!tv.packets.isEmpty())throw new AssertionError("Race direction");
        tv.link.status(3,"RUN");tv.deliver(phone);
        if(phone.statuses!=1||phone.level!=3||!"RUN".equals(phone.stage))throw new AssertionError("Status");
        for(float x:new float[]{0,.3172f,1,-1,Float.NaN}){
            phone.link.drive(false,x,true,false,0);phone.deliver(tv);
            if(tv.handheld||!tv.ready||tv.position!=(Float.isNaN(x)?-1:x))throw new AssertionError("Steering");
        }
        phone.link.drive(true,-1,true,true,80);
        phone.packets.clear(); // Lose the initial swipe.
        phone.link.drive(true,-1,true,false,160);
        String duplicate=phone.packets.peek();
        phone.deliver(tv);
        tv.packets.clear(); // Lose the ACK as well.
        tv.link.receive(duplicate);
        phone.link.drive(true,-1,true,false,240);phone.deliver(tv);
        if(tv.dashes!=1||!tv.handheld)throw new AssertionError("Lost or duplicated dash");
        tv.deliver(phone);
        phone.link.drive(true,-1,true,true,320);
        phone.packets.clear();
        tv.deliver(phone); // An old ACK must not consume the next swipe.
        phone.link.drive(true,-1,true,true,400);phone.deliver(tv);tv.deliver(phone);
        phone.link.drive(true,-1,true,true,480);phone.deliver(tv);
        if(tv.dashes!=2)throw new AssertionError("Held dash");
        phone.link.drive(true,-1,true,false,560);phone.deliver(tv);
        phone.link.drive(true,-1,true,true,640);phone.packets.clear();
        phone.link.drive(true,-1,true,false,960);phone.deliver(tv);
        phone.link.drive(true,-1,false,true,1780);phone.deliver(tv);
        if(tv.ready||tv.dashes!=2)throw new AssertionError("Stale or unavailable dash");
        int frames=tv.frames;
        phone.link.range(RangeMenu.Page.LEFT);phone.deliver(tv);
        tv.link.receive("M CLOSED");tv.link.receive("M NoSuchStep");
        if(tv.setting!=RangeMenu.Page.LEFT||tv.frames!=frames||tv.dashes!=2)throw new AssertionError("Range step");
        for(String bad:new String[]{"","D B 0 0 1","D A 0 1 1","D B 10001 1 1","D X 1 1 1",
                "D B 0 1 99999999999999999999","S -1 WAIT","S 1 invalid|stage","P STAND 0 FRAME IDLE"}){
            tv.link.receive(bad);phone.link.receive(bad);
        }
        if(tv.frames!=frames||phone.statuses!=1)throw new AssertionError("Malformed race input");
        phone.link.reset(false);tv.link.reset(false);
        phone.link.drive(true,-1,true,false,2000);
        phone.link.reset(true);tv.link.reset(true);
        phone.link.drive(true,-1,true,true,2080);phone.deliver(tv);
        if(tv.dashes!=3)throw new AssertionError("Race reconnect");
    }
    // Feed identical shoulder or accelerometer samples into the local game
    // and a TV receiving 80 ms steering packets. No hardware or LAN required.
    private static void raceRoundTrip(boolean b,DriveRange range){
        Endpoint phone=new Endpoint(true),tv=new Endpoint(false);
        phone.link.reset(true);
        tv.link.reset(true);
        RaceSession local=new RaceSession(b,1,s->{}),remote=new RaceSession(b,1,s->{});
        DriveControls.Position tracker=new DriveControls.Position();
        DriveControls.Flick flick=new DriveControls.Flick();
        float position=-1;
        boolean won=false;
        for(int ms=0;ms<9000;ms+=20){
            if(!b&&ms%80==0){
                float cx=1-range.left-(range.right-range.left)*Math.max(0,Math.min(1,(ms-3800)/1100f));
                float[][] joints=new float[17][3];
                joints[5]=new float[]{.4f,cx+.09f,.92f};
                joints[6]=new float[]{.4f,cx-.09f,.89f};
                position=range.axis(tracker.update(joints,ms,16f/9));
            }
            float acceleration=ms<3800||ms>=4000?0:ms<3900?2.7f:-2.7f;
            boolean dash=b&&flick.update(ms,1,9.8f,-acceleration,0);
            boolean live=b?flick.ready():position>=0;
            if(dash&&!local.dash())throw new AssertionError("Local swipe");
            if(ms%80==0||dash){
                phone.link.drive(b,position,live,dash,ms);
                if(dash)phone.packets.clear(); // The retry must still clear the level.
                else phone.deliver(tv);
            }
            if(tv.dashes>0){
                if(!remote.dash())throw new AssertionError("Remote swipe");
                tv.dashes=0;
            }
            local.tick(.02f,position,live);
            remote.tick(.02f,tv.position,tv.ready);
            if(ms%140==0)tv.link.status(remote.race.level,remote.stage.name());
            while(!tv.packets.isEmpty())tv.deliver(phone);
            if(local.failures>0||remote.failures>0)throw new AssertionError("Unexpected crash");
            if("WIN".equals(phone.stage)&&local.stage==RaceSession.Stage.WIN)won=true;
        }
        if(!won||phone.level!=2||local.race.level!=2)throw new AssertionError("Round trip "+b);
    }

    // From synthetic camera observations through the actual steering protocol
    // to the TV car. The mid-point of a fast crossing must start moving the car
    // before the player has reached the far edge, even on a slow camera.
    private static void quickCrossing(int interval,boolean drop){
        Endpoint phone=new Endpoint(true),tv=new Endpoint(false);
        phone.link.reset(true);tv.link.reset(true);
        DriveControls.Position tracker=new DriveControls.Position();
        RaceSession game=new RaceSession(false,1,s->{});
        int steps=drop?4:2;
        int first=-1,finish=-1;
        for(int t=-4000;t<=steps*interval+500;t+=5){
            if(t%interval==0){
                float x=.9f-.8f*Math.min(1,Math.max(0,t/(float)(steps*interval)));
                float[][] joints=new float[17][3];
                joints[5]=new float[]{.35f,x+.075f,.92f};
                joints[6]=new float[]{.36f,x-.075f,.89f};
                joints[1]=new float[]{.22f,x+.025f,.82f};
                joints[2]=new float[]{.22f,x-.025f,.84f};
                joints[11]=new float[]{.76f,x+.05f,.70f};
                joints[12]=new float[]{.76f,x-.05f,.76f};
                float axis=DriveRange.LARGE.axis(tracker.update(joints,t+5000,16f/9));
                phone.link.drive(false,axis,axis>=0,false,t+5000);
                if(drop&&t==interval)phone.packets.clear();
                else phone.deliver(tv);
            }
            game.tick(.005f,tv.position,tv.ready);
            if(t==0&&game.stage!=RaceSession.Stage.RUN)throw new AssertionError("Not at start");
            if(first<0&&game.race.x>HammerRace.START)first=t;
            if(game.stage==RaceSession.Stage.WIN){finish=t;break;}
        }
        if(first!=(drop?2:1)*interval||first>=steps*interval||finish<0||finish>steps*interval+210)
            throw new AssertionError("Late car at "+interval+" ms/frame, start "+first+", finish "+finish);
        System.out.println("Simulated sprint, camera step "+interval+"ms, dropped first move "+drop+
                ", player "+steps*interval+"ms, car starts "+first+"ms, finishes "+finish+"ms");
    }

    private static void objectOnTv(int fps){
        Endpoint phone=new Endpoint(true),tv=new Endpoint(false);
        phone.link.reset(true);tv.link.reset(true);
        MotionObject tracker=new MotionObject(320,180,0);
        RaceSession game=new RaceSession(false,1,s->{});
        byte[] plane=new byte[320*180];
        int stride=60/fps;
        for(int frame=0;frame<=300;frame++){
            if(frame%stride==0){
                java.util.Arrays.fill(plane,(byte)90);
                if(frame>=15){
                    // Mirrored sensor image. No pose points or model.
                    float across=Math.min(1,Math.max(0,(frame-240)/18f));
                    int x=Math.round(320*(.90f-.81f*across));
                    for(int row=55;row<80;row++)
                        java.util.Arrays.fill(plane,row*320+x-10,row*320+x+10,(byte)195);
                }
                long t=Math.round(frame*1000f/60);
                float axis=DriveRange.LARGE.axis(tracker.update(plane,t));
                phone.link.drive(false,axis,axis>=0,false,t);
                if(frame/stride%7==4)phone.packets.clear();
                else phone.deliver(tv);
            }
            game.tick(1f/60,tv.position,tv.ready);
            if(frame==240&&game.stage!=RaceSession.Stage.RUN)throw new AssertionError("Missed start at "+fps);
            if(frame==252&&game.race.x<HammerRace.START+70)throw new AssertionError("Object not followed at "+fps);
        }
        if(game.stage!=RaceSession.Stage.WIN)throw new AssertionError("Missed object on TV at "+fps);
    }

    private static void skins(){
        for(TvRemote.Choice mode:new TvRemote.Choice[]{CHALLENGE,UNTIMED,CLASSIC}){
            remote.selected=mode;
            remote.move(GameView.Page.HOME,KEYCODE_DPAD_RIGHT);expect(TvRemote.Choice.SETTINGS);
            remote.move(GameView.Page.HOME,KEYCODE_DPAD_DOWN);expect(SKIN);
            remote.move(GameView.Page.HOME,KEYCODE_DPAD_RIGHT);expect(SKIN);
            remote.move(GameView.Page.HOME,KEYCODE_DPAD_UP);expect(TvRemote.Choice.SETTINGS);
            remote.move(GameView.Page.HOME,KEYCODE_DPAD_DOWN);expect(SKIN);
            remote.move(GameView.Page.HOME,KEYCODE_DPAD_LEFT);expect(mode);
            remote.enter(GameView.Page.HOME);expect(mode);
        }
        TvRemote.Choice[] skins={GRASS,OCEAN,VOLCANO,POLAR,GALAXY};
        for(int i=0;i<skins.length;i++){
            TvRemote.Choice current=skins[i];
            if(TvRemote.savedSkin(current.name())!=current)throw new AssertionError("Restore "+current);
            remote.selected=current;
            remote.move(SKINS,KEYCODE_DPAD_UP);expect(CLOSE);
            remote.move(SKINS,KEYCODE_DPAD_UP);expect(CLOSE);
            remote.move(SKINS,KEYCODE_DPAD_DOWN);expect(current);
            remote.move(SKINS,KEYCODE_DPAD_DOWN);expect(current);
            remote.move(SKINS,KEYCODE_DPAD_RIGHT);expect(skins[Math.min(i+1,skins.length-1)]);
            remote.selected=current;
            remote.move(SKINS,KEYCODE_DPAD_LEFT);expect(skins[Math.max(0,i-1)]);
        }
        if(TvRemote.savedSkin("SETTINGS")!=GRASS||TvRemote.savedSkin("unknown")!=GRASS)
            throw new AssertionError("Invalid skin setting");
        // Narrow landscape, TV, phone and wider tablet. Coordinates are relative to the centre.
        for(float[] layout:new float[][]{{920,164},{960,172},{1024,184.8f},{1200,220},{1460,248}}){
            float width=layout[0],step=layout[1];
            for(int i=0;i<skins.length;i++){
                float centre=(i-2)*step;
                for(int y:new int[]{203,270,281,291,339,349}){
                    for(float x:new float[]{centre,centre-step/2+15,centre+step/2-15}){
                        if(Overlay.skinAt(width,x,y)!=skins[i])
                            throw new AssertionError("Tap "+skins[i]+" at "+x+","+y+" width "+width);
                    }
                }
                if(Overlay.skinAt(width,centre,123)!=null||Overlay.skinAt(width,centre,417)!=null)
                    throw new AssertionError("Vertical margin activated a skin");
            }
            for(int i=0;i<=skins.length;i++){
                float gap=(i-2.5f)*step;
                for(int dx=-3;dx<=3;dx++)
                    if(Overlay.skinAt(width,gap+dx,270)!=null)throw new AssertionError("Tap outside card at "+gap);
            }
            if(Overlay.skinAt(width,316,75)!=null||Overlay.skinAt(width,0,457)!=null)
                throw new AssertionError("Skin header or footer activated a skin");
        }
        remote.remember(CHALLENGE);
    }
    public static void main(String[] args) {
        racePackets();
        switchCapture();
        for(int fps:new int[]{15,30,60})objectOnTv(fps);
        for(int dt:new int[]{100,125}){quickCrossing(dt,false);quickCrossing(dt,true);}
        for(DriveRange range:new DriveRange[]{DriveRange.SMALL,DriveRange.NORMAL,DriveRange.LARGE,DriveRange.custom(.13f,.63f)})
            raceRoundTrip(false,range);
        raceRoundTrip(true,DriveRange.LARGE);
        remote.enter(GameView.Page.HOME);
        expect(CHALLENGE);
        skins();
        remote.enter(GameView.Page.HOME);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_RIGHT);expect(TvRemote.Choice.SETTINGS);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_LEFT);expect(CHALLENGE);
        remote.selected=AUTO;
        remote.move(GameView.Page.SETTINGS,KEYCODE_DPAD_RIGHT);expect(STEPS);
        remote.move(GameView.Page.SETTINGS,KEYCODE_DPAD_LEFT);expect(AUTO);
        remote.move(GameView.Page.SETTINGS,KEYCODE_DPAD_UP);expect(CLOSE);
        remote.move(GameView.Page.SETTINGS,KEYCODE_DPAD_DOWN);expect(AUTO);
        remote.move(GameView.Page.SETTINGS,KEYCODE_DPAD_DOWN);expect(PASS_CLASSIC);
        remote.move(GameView.Page.SETTINGS,KEYCODE_DPAD_RIGHT);expect(PASS_UNTIMED);
        remote.move(GameView.Page.SETTINGS,KEYCODE_DPAD_DOWN);expect(PASS_UNTIMED);
        remote.move(GameView.Page.SETTINGS,KEYCODE_DPAD_UP);expect(STEPS);
        remote.move(GameView.Page.SETTINGS,KEYCODE_DPAD_DOWN);expect(PASS_UNTIMED);
        remote.move(GameView.Page.SETTINGS,KEYCODE_DPAD_LEFT);expect(PASS_CLASSIC);
        remote.move(GameView.Page.SETTINGS,KEYCODE_DPAD_UP);expect(AUTO);
        remote.enter(GameView.Page.HOME);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_UP);expect(UPDATE);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_UP);expect(UPDATE);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_RIGHT);expect(CHALLENGE);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_LEFT);expect(RACE);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_LEFT);expect(RACE);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_UP);expect(UPDATE);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_DOWN);expect(RACE);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_RIGHT);expect(CHALLENGE);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_LEFT);expect(RACE);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_DOWN);expect(CHALLENGE);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_DOWN); expect(UNTIMED);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_DOWN);expect(CLASSIC);
        remote.remember(CLASSIC);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_RIGHT);expect(TvRemote.Choice.SETTINGS);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_DOWN);expect(SKIN);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_DOWN);expect(CLASSIC);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_DOWN);expect(HELP);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_RIGHT);expect(MUSIC);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_RIGHT);expect(SOUND);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_LEFT);expect(MUSIC);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_LEFT);expect(HELP);
        remote.enter(GUIDE);expect(CLOSE);
        remote.enter(GameView.Page.HOME);expect(CLASSIC);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_UP);expect(UNTIMED);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_UP);expect(CHALLENGE);
        remote.move(GameView.Page.HOME,KEYCODE_DPAD_UP);expect(UPDATE);
        remote.enter(GameView.Page.HOME);expect(CLASSIC);
        remote.enter(LOBBY);expect(PRACTICE);
        remote.move(LOBBY,KEYCODE_DPAD_RIGHT);expect(NETWORK);
        remote.move(LOBBY,KEYCODE_DPAD_LEFT);expect(PRACTICE);
        for(GameView.Page screen:new GameView.Page[]{END,PAUSE}){
            remote.enter(screen);expect(PLAY);
            remote.move(screen,KEYCODE_DPAD_LEFT);expect(TvRemote.Choice.HOME);
            remote.move(screen,KEYCODE_DPAD_RIGHT);expect(PLAY);
        }
        if(!TvRemote.confirm(KEYCODE_DPAD_CENTER)||!TvRemote.confirm(KEYCODE_ENTER)
                ||TvRemote.confirm(KEYCODE_HOME)||TvRemote.directional(KEYCODE_VOLUME_UP))
            throw new AssertionError("D-pad routing");
        if(!Guidance.MODES.contains("电视"))throw new AssertionError("TV guidance");
        System.out.println("TV focus, skins, capture prompts and local/remote race input with packet loss passed");
    }

}
