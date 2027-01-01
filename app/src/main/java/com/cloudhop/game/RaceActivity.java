package com.cloudhop.game;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.Toast;
import static com.cloudhop.game.RaceSession.Stage;

/** A local player drives exactly the same game as a paired TV. */
public final class RaceActivity extends Activity implements DriveInput.Listener,RaceLink.Listener {
    enum Screen { SETUP, LOCAL, PAD, TV, PRACTICE }
    Screen screen=Screen.SETUP;
    boolean tv,handheld,connected,running,muted,hasMusic;
    int choice,remoteLevel;
    String status="",remoteStage="";
    RaceSession session;
    private RaceView view;
    private DriveInput input;
    private RaceLink link;
    private Music music;
    private Sounds sounds;
    private Screen permissionTarget;
    final RangeMenu ranges=new RangeMenu();
    RangeMenu.Page remoteRange=RangeMenu.Page.CLOSED;
    private final RaceStream stream=new RaceStream();
    private SharedPreferences prefs;
    private long lastSend;
    // Local, coarse game diagnostics for separating tracking loss, packet
    // gaps and the start gate. Never log camera frames or raw landmarks.
    private long summaryStart,previousSample,maxGap;
    private int samples,validSamples,low,high;
    private void reportDrive(long now,boolean valid){
        if(handheld)return;
        if(samples==0){summaryStart=now;low=11;high=-1;}
        if(previousSample!=0)maxGap=Math.max(maxGap,now-previousSample);
        previousSample=now;
        samples++;
        if(valid&&position>=0){
            validSamples++;
            int lane=Math.round(position*10);
            low=Math.min(low,lane);
            high=Math.max(high,lane);
        }
        if(now-summaryStart<2000)return;
        String stage=session==null?remoteStage:session.stage.name();
        String car=session==null?"":(" car="+Math.round(10*(session.race.x-HammerRace.START)/
                (HammerRace.FINISH-HammerRace.START)));
        android.util.Log.i("CloudHopRace",screen+" "+stage+" valid="+validSamples+"/"+samples+
                " gapMs="+maxGap+" lanes="+(high<0?"none":low+".."+high)+car);
        samples=validSamples=0;
        maxGap=0;
    }
    boolean syncing;
    private boolean signal;
    private Music.Track playing;
    private boolean quiet;
    private float position=-1;
    float livePosition(){return syncing||remoteRange!=RangeMenu.Page.CLOSED||
            !(screen==Screen.TV?signal:input.ready())?-1:position;}
    float pulse;

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        MainActivity.full(this);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        tv=getIntent().getBooleanExtra("tv",false);
        prefs=getSharedPreferences("cloudhop",0);
        CapturePreferences.load(prefs,ranges);
        muted=prefs.getBoolean("mute",false);
        hasMusic=prefs.getBoolean("music",!muted);
        music=new Music(this);
        sounds=new Sounds(this);
        input=new DriveInput(this,this,ranges);
        view=new RaceView(this);
        FrameLayout frame=new FrameLayout(this){
            @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
                super.onSizeChanged(w,h,oldw,oldh);
                placePreview(w,h);
            }
        };
        frame.addView(view);
        frame.addView(input);
        setContentView(frame);
        change(tv?Screen.TV:Screen.SETUP);
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)MainActivity.full(this);
    }

    private boolean readsInput(){return screen==Screen.PAD||screen==Screen.LOCAL;}
    boolean preview(){
        if(ranges.visible())return ranges.camera();
        return readsInput()&&!handheld&&(session==null||!session.paused);
    }
    DriveInput rearInput(){return preview()&&input.rear()?input:null;}
    private void placePreview(int w,int h){
        input.setVisibility(preview()?View.VISIBLE:View.GONE);
        if(w==0||h==0||!preview())return;
        float scale=Math.min(w/960f,h/540f);
        boolean pad=screen==Screen.PAD||ranges.camera();
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(
            Math.round((pad?490:154)*scale),Math.round((pad?294:108)*scale));
        p.leftMargin=Math.round((w-960*scale)/2+(pad?57:27)*scale);
        p.topMargin=Math.round((h-540*scale)/2+(pad?110:95)*scale);
        input.setLayoutParams(p);
    }

    private void refreshInput(){
        samples=validSamples=0;
        previousSample=maxGap=0;
        position=-1;
        lastSend=0;
        sounds.stopCountdown();
        boolean need=preview()||(!ranges.visible()&&readsInput()&&handheld&&(session==null||!session.paused));
        if(!need)input.stop();
        placePreview(view.getWidth(),view.getHeight());
        if(need&&running)input.start(handheld);
        view.resetClock();
    }
    void trackingMode(boolean objects){
        if(screen!=Screen.SETUP||handheld||tv||ranges.visible())return;
        ranges.objects=objects;
        prefs.edit().putBoolean("drive_objects",objects).apply();
    }
    void background(){
        if(preview()&&ranges.objects)input.background();
    }
    void openRanges(){
        if(tv||handheld)return;
        if(screen==Screen.PAD&&connected)link.sendDrive(false,-1,false,false);
        ranges.choose();
        refreshInput();
    }
    void customize(){
        if(!ranges.visible())return;
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.CAMERA},49);
            return;
        }
        ranges.preview();
        refreshInput();
    }
    void beginCalibration(){
        ranges.begin(SystemClock.elapsedRealtime());
        sound("count");
    }
    void selectRange(int index){
        if(CapturePreferences.select(prefs,ranges,index))refreshInput();
    }
    void exitRange(){
        if(ranges.camera())ranges.choose();else ranges.close();
        refreshInput();
    }

    void play(Screen dest){
        if(!handheld&&(dest==Screen.LOCAL||dest==Screen.PAD)&&
                checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            permissionTarget=dest;
            requestPermissions(new String[]{Manifest.permission.CAMERA},48);
        }else change(dest);
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==49&&ranges.visible()){
            if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)customize();
            else Toast.makeText(this,"校准需要相机权限，仍可选择三档预设",Toast.LENGTH_LONG).show();
            return;
        }
        if(code!=48||permissionTarget==null)return;
        Screen next=permissionTarget;
        permissionTarget=null;
        if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)change(next);
        else Toast.makeText(this,"镜头体感需要相机权限，可在应用设置中开启或选择 B 右挥冲刺",Toast.LENGTH_LONG).show();
    }

    private void change(Screen next){
        disconnect();
        screen=next;
        choice=0;
        position=-1;
        status=remoteStage="";
        pulse=remoteLevel=0;
        lastSend=0;
        session=null;
        link=null;
        if(screen==Screen.LOCAL||screen==Screen.TV||screen==Screen.PRACTICE)
            session=new RaceSession(screen==Screen.PRACTICE||handheld,1,this::sound);
        if(screen==Screen.TV||screen==Screen.PAD)
            link=new RaceLink(this,screen==Screen.PAD,this);
        placePreview(view.getWidth(),view.getHeight());
        connect();
    }
    private void connect(){
        if(!running)return;
        if(link!=null)link.start();
        refreshInput();
    }
    private void disconnect(){
        input.stop();
        if(link!=null)link.stop();
        stream.reset();
        samples=validSamples=0;
        previousSample=maxGap=0;
        remoteRange=RangeMenu.Page.CLOSED;
        signal=connected=syncing=false;
        sounds.stopCountdown();
    }
    private void sound(String name){if(!muted&&running)sounds.play(name);}
    void flip(){position=-1;input.flip();}
    void network(){if(link!=null)MainActivity.network(this,link.transport());}
    void leave(){
        if(screen==Screen.SETUP||screen==Screen.TV)finish();
        else change(tv?Screen.TV:Screen.SETUP);
    }
    void pauseGame(){
        if(session==null)return;
        session.paused=!session.paused;
        choice=0;
        if(session.paused){
            sounds.stopCountdown();
            input.stop();
        }else if(screen==Screen.LOCAL)input.start(handheld);
        placePreview(view.getWidth(),view.getHeight());
        view.resetClock();
    }
    void press(){
        if(screen==Screen.PRACTICE||screen==Screen.LOCAL&&handheld&&input.ready())session.dash();
    }

    @Override public void onLens(int lens){
        if(ranges.lens==lens)return;
        position=-1;
        ranges.lens(lens);
        prefs.edit().putInt("drive_lens",lens).apply();
    }
    @Override public void onPosition(float center,long at){
        if(ranges.visible()){
            RangeMenu.Page old=ranges.page;
            ranges.sample(center,at);
            if(old!=ranges.page)sound(ranges.page==RangeMenu.Page.RIGHT?"score":"cheer");
            position=-1;
        }else{
            position=ranges.active().axis(center);
            reportDrive(at,input.ready());
            // Forward camera samples as soon as they arrive. Rendering and
            // heartbeat ticks are independent of camera inference cadence.
            if(screen==Screen.PAD&&running&&connected&&!handheld){
                long now=SystemClock.elapsedRealtime();
                link.sendDrive(false,position,input.ready(),false);
                lastSend=now;
            }
        }
    }
    @Override public void onFlick(){
        pulse=.36f;
        if(!running||!handheld)return;
        if(screen==Screen.PAD){
            if(stream.current(SystemClock.elapsedRealtime(),RaceStream.STATUS_MS)&&"RUN".equals(remoteStage))
                link.sendDrive(true,-1,true,true);
        }else if(screen==Screen.LOCAL)session.dash();
    }
    @Override public void onInputStatus(String hint){status=hint;}
    @Override public void onConnected(boolean paired){
        connected=paired;
        signal=false;
        stream.connection(paired,SystemClock.elapsedRealtime());
        remoteRange=RangeMenu.Page.CLOSED;
        lastSend=0;
        remoteStage="";
        remoteLevel=0;
        choice=0;
    }
    @Override public void onDrive(boolean b,float x,boolean ready,boolean dash){
        if(screen!=Screen.TV||!connected)return;
        if(handheld!=b){
            boolean paused=session.paused;
            handheld=b;
            session=new RaceSession(b,session.race.level,this::sound);
            session.paused=paused;
        }
        long now=SystemClock.elapsedRealtime();
        boolean fresh=stream.current(now,RaceStream.DRIVE_MS);
        stream.sample(now);
        remoteRange=RangeMenu.Page.CLOSED;
        position=x;
        signal=ready;
        reportDrive(now,ready);
        if(fresh&&ready&&dash&&b)session.dash();
    }
    @Override public void onRangeStep(RangeMenu.Page page){
        if(screen!=Screen.TV||!connected)return;
        stream.sample(SystemClock.elapsedRealtime());
        signal=false;
        remoteRange=page;
    }
    @Override public void onRaceStatus(int level,String stage){
        if(screen==Screen.PAD){
            stream.sample(SystemClock.elapsedRealtime());
            remoteStage=stage;
            remoteLevel=level;
        }
    }
    boolean waiting(){return screen==Screen.TV&&stream.waiting(SystemClock.elapsedRealtime());}
    void step(float dt){
        long now=SystemClock.elapsedRealtime();
        pulse=Math.max(0,pulse-dt);
        if(ranges.page==RangeMenu.Page.COUNT){
            int before=ranges.count;
            ranges.advance(now);
            if(before!=ranges.count&&ranges.count>0)sound("count");
        }
        if(screen==Screen.PAD){
            syncing=stream.recovering(now)||connected&&!stream.current(now,RaceStream.STATUS_MS);
            if(connected&&now-lastSend>=70){
                if(ranges.visible())link.sendRangeStep(ranges.page);
                else link.sendDrive(handheld,position,input.ready(),false);
                lastSend=now;
            }
        }
        if(session!=null){
            boolean wasSyncing=syncing;
            syncing=screen==Screen.TV&&!waiting()&&!stream.current(now,RaceStream.DRIVE_MS);
            if(syncing!=wasSyncing&&screen==Screen.TV){
                android.util.Log.i("CloudHopRace",syncing?"Waiting for fresh drive data":"Drive wait ended");
            }
            boolean hold=ranges.visible()||remoteRange!=RangeMenu.Page.CLOSED||syncing;
            if(!waiting()&&!hold){
                boolean ready=screen==Screen.PRACTICE||(screen==Screen.LOCAL?input.ready():signal);
                session.tick(dt,position,ready);
            }
            if(screen==Screen.TV&&connected&&now-lastSend>=130){
                link.sendStatus(session.race.level,hold?"LOST":session.stage.name());
                lastSend=now;
            }
        }
        Music.Track track=Music.Track.OFF;
        if(hasMusic&&screen!=Screen.PAD&&!ranges.visible()&&!syncing&&remoteRange==RangeMenu.Page.CLOSED){
            if(screen==Screen.SETUP||waiting())track=Music.Track.MENU;
            else if(!session.paused)track=session.stage==Stage.COUNT||session.stage==Stage.WAIT
                    ?Music.Track.MENU:Music.Track.RACE;
        }
        boolean counting=session!=null&&session.stage==Stage.COUNT&&!muted;
        if(track!=playing||quiet!=counting){
            playing=track;
            quiet=counting;
            music.play(track,counting);
        }
    }

    @Override public void onBackPressed(){
        if(ranges.visible()){exitRange();return;}
        if(session==null||waiting()||session.paused)leave();
        else pauseGame();
    }
    @Override public boolean onKeyDown(int code,KeyEvent e){
        if(!tv)return super.onKeyDown(code,e);
        boolean direction=code==KeyEvent.KEYCODE_DPAD_LEFT||code==KeyEvent.KEYCODE_DPAD_RIGHT
                ||code==KeyEvent.KEYCODE_DPAD_UP||code==KeyEvent.KEYCODE_DPAD_DOWN;
        if(direction||code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER
                ||code==KeyEvent.KEYCODE_BUTTON_A||code==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE){
            if(e.getRepeatCount()>0)return true;
            if(!waiting()&&!session.paused&&(syncing||remoteRange!=RangeMenu.Page.CLOSED))return true;
            if(direction){
                if(waiting()||session.paused)choice=1-choice;
                else if(code==KeyEvent.KEYCODE_DPAD_UP)pauseGame();
            }else if(waiting()){
                if(choice==0)network();else play(Screen.PRACTICE);
            }else if(session.paused){
                if(choice==0)pauseGame();else leave();
            }else if(screen==Screen.PRACTICE&&code!=KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)press();
            else pauseGame();
            return true;
        }
        return super.onKeyDown(code,e);
    }
    @Override protected void onResume(){
        super.onResume();
        running=true;
        connect();
    }
    @Override protected void onPause(){
        running=false;
        ranges.interrupted();
        if(session!=null&&!ranges.visible()&&!waiting()&&session.stage==Stage.RUN&&!session.paused)pauseGame();
        disconnect();
        playing=null;
        music.play(Music.Track.OFF);
        super.onPause();
    }
    @Override protected void onDestroy(){
        sounds.release();
        music.release();
        super.onDestroy();
    }
}
