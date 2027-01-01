package com.cloudhop.game;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

/** One camera follows the game screen. The LAN carries only gestures or position. */
public final class CameraActivity extends Activity implements MotionCamera.Listener,
        MotionCamera.PositionListener, LanLink.Listener, RaceLink.Listener, CapturePanel.Actions {
    private static final int WHITE=0xffffffff, MINT=0xff85f4c7, LEMON=0xffffd567;
    private final Handler handler=new Handler();
    private final CameraRetry retry=new CameraRetry();
    private final CaptureSwitch route=new CaptureSwitch();
    private final RangeMenu ranges=new RangeMenu();
    private MotionCamera camera;
    private CapturePanel panel;
    private DriveInput.Targets targets;
    private LanLink runner;
    private RaceLink race;
    private SharedPreferences prefs;
    private Sounds sounds;
    private AlertDialog rangeDialog;
    private boolean active,requested,waiting,restoreWide,automatic;
    private String pose="LOST",remote="",guidance="START",cameraHint="正在启动相机";
    private Gait gait=Gait.IDLE;
    private RunnerModeInfo mode;
    private long lastFrame,lastPulse,lastGameStatus,modeAt,nextRequest,driveAfter;
    private int rotation,leaps,level;
    private String stage="";
    private float position=-1;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        MainActivity.full(this);
        prefs=getSharedPreferences("cloudhop",0);
        CapturePreferences.load(prefs,ranges);
        runner=new LanLink(this,true,this);
        race=new RaceLink(this,true,this);
        targets=new DriveInput.Targets(this,ranges);
        camera=new MotionCamera(this,this,this,targets);
        if(ranges.lens!=RangeMenu.FRONT)camera.flip();
        restoreWide=ranges.lens==RangeMenu.WIDE;
        panel=new CapturePanel(this,camera,this);
        camera.setLensListener(this::lensChanged);
        setContentView(panel);
        requested=saved!=null&&saved.getBoolean("cameraRequested");
        if(!granted()&&!requested)permission();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        state.putBoolean("cameraRequested",requested);
        super.onSaveInstanceState(state);
    }
    private boolean granted(){return checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;}
    @Override public void permission(){
        if(waiting)return;
        if(requested&&!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)){
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
        }else{
            waiting=requested=true;
            requestPermissions(new String[]{Manifest.permission.CAMERA},42);
        }
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request!=42)return;
        waiting=false;
        if(active)setup();
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)MainActivity.full(this);
    }
    @Override protected void onResume(){
        super.onResume();
        active=true;
        rotation=getWindowManager().getDefaultDisplay().getRotation();
        runner.start();
        race.start();
        setup();
        pulse.run();
    }
    @Override protected void onPause(){
        active=false;
        handler.removeCallbacks(pulse);
        closeRange();
        clearInput();
        camera.stop();
        runner.stop();
        race.stop();
        resetSession();
        super.onPause();
    }
    @Override protected void onDestroy(){
        if(sounds!=null)sounds.release();
        super.onDestroy();
    }

    private void setup(){
        boolean ok=granted();
        clearInput();
        retry.reset();
        lastFrame=SystemClock.elapsedRealtime();
        panel.racing(route.racing());
        panel.showLenses(ok&&camera.isRear(),camera.wideLabel(),camera.isWide());
        panel.authorize.setVisibility(ok?View.GONE:View.VISIBLE);
        guidance=ok?"START":"PERMISSION";
        cameraHint=ok?"正在启动相机":waiting?"等待相机授权":"需要相机权限才能识别动作";
        if(!ok){
            camera.stop();
            panel.authorize.setText(!waiting&&requested&&!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
                    ?"前往设置开启相机":"允许使用相机");
        }
        camera.captureMode(route.racing(),ranges.objects);
        if(ok)camera.start();
    }
    private void clearInput(){
        lastPulse=0;
        pose="LOST";
        gait=Gait.IDLE;
        position=-1;
        targets.show(false,-1);
    }
    private void lensChanged(){
        if(!active)return;
        if(restoreWide&&camera.isRear()&&camera.wideLabel()!=null){
            restoreWide=false;
            camera.setWide(true);
            return;
        }
        restoreWide=false;
        int lens=camera.isRear()?(camera.isWide()?RangeMenu.WIDE:RangeMenu.REAR):RangeMenu.FRONT;
        if(lens!=ranges.lens){
            ranges.lens(lens);
            prefs.edit().putInt("drive_lens",lens).apply();
        }
        panel.showLenses(camera.isRear(),camera.wideLabel(),camera.isWide());
    }
    @Override public void flip(){
        if(!granted()){permission();return;}
        retry.reset();
        restoreWide=false;
        camera.flip();
    }
    @Override public void wide(boolean enabled){
        if(!granted()){permission();return;}
        retry.reset();
        restoreWide=false;
        camera.setWide(enabled);
    }
    @Override public void back(){
        if(ranges.visible())closeRange();
        else finish();
    }
    @Override public void onBackPressed(){back();}
    @Override public void network(){
        MainActivity.network(this,route.racing()?race.transport():runner,ip->{
            closeRange();
            runner.stop();
            race.stop();
            resetSession();
            runner.setPeerAddress(ip);
            race.transport().setPeerAddress(ip);
            if(active){runner.start();race.start();}
        });
    }
    private void follow(LanLink source){
        runner.follow(source);
        race.transport().follow(source);
    }
    private void resetSession(){
        route.reset();
        follow(null);
        clearRunner();
        level=0;
        stage="";
        position=-1;
    }
    private void clearRunner(){
        automatic=false;
        mode=null;
        remote="";
        lastGameStatus=modeAt=nextRequest=0;
        camera.classic(false);
        camera.gameState("",0);
    }
    @Override public void onPeer(boolean connected,String name){
        if(!active)return;
        route.disconnected(false);
        clearRunner();
        if(connected)requestMode(SystemClock.elapsedRealtime());
    }
    private void requestMode(long now){
        if(runner.peerAddress().isEmpty()||now<nextRequest||mode!=null&&now-modeAt<1500)return;
        runner.send(RunnerModeInfo.REQUEST);
        nextRequest=now+2000;
    }
    @Override public void onConnected(boolean connected){
        if(!active)return;
        route.disconnected(true);
        level=0;
        stage="";
        position=-1;
    }
    @Override public void onDrive(boolean handheld,float x,boolean ready,boolean dash){}
    private boolean current(long now){
        boolean racing=route.racing();
        return route.current(racing,(racing?race.transport():runner).peerAddress(),now);
    }
    private void selected(boolean wasRacing,long now){
        driveAfter=now;
        follow(route.racing()?race.transport():runner);
        lastPulse=0;
        position=-1;
        if(wasRacing!=route.racing()){
            closeRange();
            setup();
            android.util.Log.i("CloudHop","Capture switched to "+(route.racing()?"race":"runner"));
        }
        // Always wait for a new camera sample before moving a newly paired game.
        if(!route.racing()){pose="LOST";gait=Gait.IDLE;}
    }
    @Override public void onSignal(String value){
        if(!active)return;
        long now=SystemClock.elapsedRealtime();
        String peer=runner.peerAddress();
        if(peer.isEmpty()||!route.host().isEmpty()&&!route.host().equals(peer))return;
        RunnerModeInfo info=RunnerModeInfo.parse(value);
        if(info!=null){
            mode=info;
            modeAt=now;
            if(!route.racing()&&current(now))useRunnerProfile();
            return;
        }
        boolean wasRacing=route.racing(),live=current(now);
        if(!route.runner(peer,value,now))return;
        if(wasRacing||!live)selected(wasRacing,now);
        remote=value;
        lastGameStatus=now;
        useRunnerProfile();
        camera.gameState(value,now);
        if(value.startsWith("AUTO_"))automatic=true;
        else if(value.equals("COUNT")||value.equals("STEP")||value.equals("MENU"))automatic=false;
    }
    private void useRunnerProfile(){
        // A DUCK or JUMP prompt alone also occurs in both full-body games.
        camera.classic(mode!=null&&mode.mode==Runner.Mode.CLASSIC&&!remote.isEmpty()&&!"MENU".equals(remote));
    }
    @Override public void onRaceStatus(int nextLevel,String nextStage){
        if(!active)return;
        long now=SystemClock.elapsedRealtime();
        boolean wasRacing=route.racing(),live=current(now);
        if(!route.race(race.transport().peerAddress(),nextLevel,nextStage,now))return;
        if(!wasRacing||!live)selected(wasRacing,now);
        level=nextLevel;
        stage=nextStage;
    }

    private void sendPose(long now){
        if(route.racing()||!current(now))return;
        runner.send(Guidance.packet(pose,leaps,guidance,gait));
        lastPulse=now;
    }
    private void sendDrive(long now){
        if(!route.racing()||!current(now))return;
        if(ranges.visible())race.sendRangeStep(ranges.page);
        else{
            boolean ready=position>=0&&now>=lastFrame&&now-lastFrame<RaceStream.DRIVE_MS;
            race.sendDrive(false,ready?position:-1,ready,false);
        }
        lastPulse=now;
    }
    @Override public void onMotion(String next,float displacement,boolean calibrated,String hint,Gait detected){
        if(!active||route.racing())return;
        lastFrame=SystemClock.elapsedRealtime();
        next=Guidance.capturePose(next,calibrated);
        String code=Guidance.code(hint);
        Gait nextGait=Guidance.captureGait(next,detected);
        boolean changed=!pose.equals(next)||!guidance.equals(code)||gait!=nextGait;
        if(!pose.equals(next)&&next.equals("JUMP"))leaps++;
        pose=next;
        gait=nextGait;
        guidance=code;
        cameraHint=hint;
        if(changed||lastFrame-lastPulse>=65)sendPose(lastFrame);
    }
    @Override public void onPreviewStatus(String hint,boolean error){
        if(!active||!route.racing())return;
        clearInput();
        ranges.interrupted();
        lastFrame=SystemClock.elapsedRealtime();
        guidance=error?"ERROR":"START";
        cameraHint=hint;
        sendDrive(lastFrame);
    }
    @Override public void onPreviewPosition(float center,long at,boolean usableForCalibration){
        if(!active||!route.racing()||at<driveAfter)return;
        lastFrame=at;
        guidance="LIVE";
        if(ranges.camera()&&!usableForCalibration)center=-1;
        targets.sample(center,at);
        if(ranges.visible()){
            RangeMenu.Page before=ranges.page;
            ranges.sample(center,at);
            if(before!=ranges.page)sound(ranges.page==RangeMenu.Page.RIGHT?"score":"cheer");
            return;
        }
        position=ranges.active().axis(center);
        sendDrive(SystemClock.elapsedRealtime());
    }

    @Override public void tracking(){
        if(!route.racing()||ranges.visible())return;
        ranges.objects=!ranges.objects;
        prefs.edit().putBoolean("drive_objects",ranges.objects).apply();
        setup();
    }
    @Override public void calibrate(){
        if(!granted()){permission();return;}
        if(!route.racing()){
            onMotion("LOST",0,false,"保持站立，正在校准",Gait.IDLE);
            camera.calibrate();
        }else if(ranges.visible()){
            if(ranges.page==RangeMenu.Page.DONE)CapturePreferences.select(prefs,ranges,RangeMenu.CUSTOM);
            closeRange();
        }else if(ranges.objects){
            camera.clearScene();
            position=-1;
            targets.show(true,-1);
            sendDrive(SystemClock.elapsedRealtime());
        }else{
            startRange();
        }
    }
    private void sound(String name){
        if(!prefs.getBoolean("mute",false)){
            if(sounds==null)sounds=new Sounds(this);
            sounds.play(name);
        }
    }
    private void closeRange(){
        if(rangeDialog!=null){
            rangeDialog.dismiss();
            rangeDialog=null;
        }
        if(sounds!=null)sounds.stopCountdown();
        driveAfter=SystemClock.elapsedRealtime();
        ranges.close();
        position=-1;
    }
    private void startRange(){
        position=-1;
        ranges.preview();
        if("LIVE".equals(guidance))ranges.begin(SystemClock.elapsedRealtime());
        sound("count");
        sendDrive(SystemClock.elapsedRealtime());
    }
    @Override public void range(){
        if(!route.racing())return;
        if(!granted()){permission();return;}
        if(ranges.camera()){startRange();return;}
        position=-1;
        ranges.choose();
        long now=SystemClock.elapsedRealtime();
        if(current(now))race.sendDrive(false,-1,false,false);
        sendDrive(now);
        java.util.ArrayList<String> choices=new java.util.ArrayList<>();
        choices.add("小范围  44%");
        choices.add("标准范围  65%");
        choices.add("大范围  80%");
        if(ranges.saved()!=null)choices.add("使用已存端点  "+RangeMenu.span(ranges.saved())+"%");
        choices.add("重新校准左右端点");
        rangeDialog=new AlertDialog.Builder(this)
            .setTitle("移动距离 · "+ranges.label())
            .setItems(choices.toArray(new String[0]),(dialog,index)->{
                rangeDialog=null;
                if(index==choices.size()-1)startRange();
                else if(CapturePreferences.select(prefs,ranges,index))closeRange();
            })
            .setNegativeButton("取消",(dialog,index)->closeRange())
            .setOnCancelListener(dialog->closeRange()).show();
    }
    private void advanceRange(long now){
        if(!"LIVE".equals(guidance))return;
        if(ranges.page==RangeMenu.Page.PREVIEW)ranges.begin(now);
        if(ranges.page==RangeMenu.Page.COUNT){
            int before=ranges.count;
            ranges.advance(now);
            if(before!=ranges.count&&ranges.count>0)sound("count");
        }
    }
    private final Runnable pulse=new Runnable(){
        @Override public void run(){
            if(!active)return;
            long now=SystemClock.elapsedRealtime();
            int angle=getWindowManager().getDefaultDisplay().getRotation();
            if(angle!=rotation){
                rotation=angle;
                retry.reset();
                if(ranges.camera())ranges.preview();
                camera.retryPreview();
            }
            if(route.expire(now)){
                closeRange();
                resetSession();
            }
            requestMode(now);
            if(!"ERROR".equals(guidance)&&!"PERMISSION".equals(guidance)&&!"START".equals(guidance)
                    &&now-lastFrame>(route.racing()?450:550)){
                clearInput();
                ranges.interrupted();
                guidance="ERROR";
                cameraHint="画面中断，正在自动重试";
            }
            if(retry.retry(now,lastFrame,guidance)){
                if(!granted())setup();
                else if(route.racing())camera.recoverPreview();
                else camera.retryPreview();
            }
            if(route.racing()){
                advanceRange(now);
                if(now-lastPulse>=75)sendDrive(now);
            }else if(pose.equals("LOST")&&now-lastPulse>=75)sendPose(now);
            showConnection(now);
            handler.postDelayed(this,90);
        }
    };

    private static void label(TextView view,String text){
        if(!text.contentEquals(view.getText()))view.setText(text);
    }
    private void showConnection(long now){
        boolean raceMode=route.racing();
        String local=(raceMode?race.transport():runner).localAddress();
        boolean live=current(now);
        String state=live&&!raceMode?Guidance.visibleState(remote,now-lastGameStatus,pose):"";
        RunnerModeInfo detail=live&&!raceMode&&mode!=null&&mode.mode!=null
                &&now-modeAt<1500&&!state.equals("MENU")?mode:null;
        String game=raceMode?"极速闯关":detail!=null?detail.mode.label:state.equals("MENU")||!live?"":"跑酷";
        label(panel.title,game.isEmpty()?"动作采集":"动作采集 · "+game);
        label(panel.status,live?"已连接游戏端  ·  "+route.host()
                :local.isEmpty()?"正在等待局域网":route.host().isEmpty()?"正在寻找游戏端  ·  本机 "+local:"正在重新同步  ·  "+route.host());
        panel.status.setTextColor(live?MINT:LEMON);
        label(panel.networkTip,local.isEmpty()?"请将两台设备接入同一局域网，可用 Wi-Fi 或网线"
                :!live?"手机保持此页，在电视选择游戏即可自动切换"
                :raceMode?"A 镜头体感 · "+(ranges.objects?"移动物体":"人体识别")+" · "+ranges.label()
                :detail!=null?detail.label():state.equals("MENU")?"已开启自动切换，请在游戏端选择模式"
                :"跟随游戏端动作提示 · 点此查看配对设置");
        if(raceMode){
            showRace(live);
            return;
        }
        label(panel.targetTitle,"目标动作");
        label(panel.actionTitle,"当前动作");
        label(panel.stepsTitle,"脚步状态");
        label(panel.target,live?Guidance.targetLabel(state):"等待连接");
        panel.target.setTextColor(state.equals("DONE")||state.equals("AUTO_DONE")?MINT:LEMON);
        label(panel.action,Guidance.poseLabel(pose,guidance));
        panel.action.setTextColor(pose.equals("LOST")||pose.equals("OTHER")?WHITE:MINT);
        label(panel.steps,pose.equals("LOST")?"—":gait.label);
        panel.steps.setTextColor(gait==Gait.IDLE?WHITE:0xff9ce1ff);
        boolean classic=detail!=null&&detail.mode==Runner.Mode.CLASSIC;
        String tip=Guidance.captureTip(state,pose,cameraHint,detail==null?automatic:detail.automatic);
        if(classic&&state.equals("WAIT")&&!pose.equals("LOST"))
            tip=detail.automatic?"正对镜头站直，等候倒计时":"让双脚入镜，站稳后等待倒计时";
        label(panel.info,("ERROR".equals(guidance)||"PERMISSION".equals(guidance))?cameraHint:tip);
        label(panel.calibrate,"重新校准");
    }
    private void showRace(boolean live){
        boolean adjusting=ranges.camera();
        boolean done=ranges.page==RangeMenu.Page.DONE;
        label(panel.range,adjusting?"重新校准端点":"移动距离 · "+RangeMenu.span(ranges.active())+"%");
        label(panel.tracking,ranges.objects?"切到人体识别":"切到移动物体");
        panel.tracking.setEnabled(!ranges.visible());
        panel.tracking.setAlpha(ranges.visible()?.5f:1);
        label(panel.calibrate,done?"保存并使用":adjusting?"取消校准":ranges.objects?"重采背景":"校准端点");
        label(panel.targetTitle,adjusting?"校准步骤":"当前关卡");
        label(panel.actionTitle,adjusting?"画面位置":"控制位置");
        label(panel.stepsTitle,adjusting?"校准进度":"游戏状态");
        float center=adjusting?ranges.center:position;
        label(panel.action,center<0?"等待目标":RangeMenu.percent(center)+"%");
        panel.action.setTextColor(center<0?WHITE:MINT);
        panel.steps.setTextColor(0xff9ce1ff);
        panel.target.setTextColor(LEMON);
        if(adjusting){
            boolean left=ranges.page==RangeMenu.Page.LEFT;
            boolean starting=ranges.page==RangeMenu.Page.COUNT||ranges.page==RangeMenu.Page.PREVIEW;
            label(panel.target,starting?"准备":done?"已完成":left?"左端点":"右端点");
            label(panel.steps,starting?ranges.count+" 秒":RangeMenu.percent(ranges.progress())+"%");
            label(panel.info,!"LIVE".equals(guidance)?cameraHint:done?"范围 "+RangeMenu.span(ranges.result())+"%，点「保存并使用」继续"
                    :starting?"移到左端点，手机保持固定":left?"在左端保持 1.2 秒":"移到右端并保持 1.2 秒，左右至少相隔画面宽度的 20%");
            return;
        }
        label(panel.target,live?"第 "+level+" 关":"等待连接");
        String tip,steps;
        switch(live?stage:""){
            case "WAIT":steps="准备";tip="移动到最左端并停稳，等待倒计时";break;
            case "COUNT":steps="倒计时";tip="倒计时到 1 时可以向右移动";break;
            case "RUN":steps="行驶中";tip="看准落锤时机，左右移动控制赛车";break;
            case "WIN":steps="已通过";tip="准备下一关，请回到左端";break;
            case "HIT":steps="重新挑战";tip="回到左端，准备重试本关";break;
            case "PAUSE":steps="已暂停";tip="请在电视上继续游戏";break;
            case "LOST":steps="等待目标";tip="正在同步位置";break;
            default:steps="等待同步";tip="请在电视上选择游戏";
        }
        label(panel.steps,steps);
        if(!"LIVE".equals(guidance))tip=cameraHint;
        else if(position<0&&live&&!stage.equals("PAUSE"))tip=ranges.objects
                ?"固定手机，让目标从画面左侧移入":"面向镜头，让双肩入镜";
        label(panel.info,tip);
    }
}
