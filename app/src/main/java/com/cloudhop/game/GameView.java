package com.cloudhop.game;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.KeyEvent;
import android.view.View;
import java.util.Random;
import static android.view.KeyEvent.*;
import static com.cloudhop.game.TvRemote.Choice;
import com.cloudhop.game.Runner.Mode;
import static com.cloudhop.game.Art.*;

final class GameView extends View implements LanLink.Listener {
    enum Page { HOME, SETTINGS, SKINS, GUIDE, LOBBY, COUNT, RUN, PAUSE, HIT, END }
    private final MainActivity host;
    private final Art a;
    private final ForwardTrack track;
    private final Overlay ui;
    private final Sounds sounds;
    private final Music music;
    private static final String AUTO_KEY="auto_forward", PASS_CLASSIC_KEY="pass_classic", PASS_UNTIMED_KEY="pass_untimed";
    private static final String SKIN_KEY="skin", LEGACY_OCEAN_KEY="ocean_skin";
    private boolean musicEnabled,oldCamera,automatic,classicPass,untimedPass;
    private Gait gait=Gait.IDLE;
    private Mode mode=Mode.CHALLENGE;
    private final LanLink link;
    private final RunnerModeInfo.Reporter modeReporter=new RunnerModeInfo.Reporter();
    private final Runner run;
    private final Countdown countdown=new Countdown();
    private final SharedPreferences prefs;
    private Page page=Page.HOME;
    private boolean active, muted, paired, motion, recover, newBest, simulated;
    private int best, leaps=-1;
    private float w, mid, scale, clock, age, stable, scorePop, blind;
    private long lastTick, lastPacket, nextStatus;
    private String pose="LOST", guidance="FRAME";
    private final Move[] moves=Move.values();
    private Move[] choices;
    private final Random random=new Random();
    private int selected;
    private float wrong;


    GameView(MainActivity host){
        super(host);
        this.host=host;
        prefs=host.getSharedPreferences("cloudhop",0);
        muted=prefs.getBoolean("mute",false);
        a=new Art(host);
        readSettings();
        ui=new Overlay(a,host.television);
        motion=host.television;
        track=new ForwardTrack(a);
        sounds=new Sounds(host);
        music=new Music(host);
        link=new LanLink(host,false,this);
        run=new Runner(this::event);
        setFocusable(true);setClickable(true);
    }
    private void readSettings(){
        automatic=prefs.getBoolean(AUTO_KEY,true);
        classicPass=prefs.getBoolean(PASS_CLASSIC_KEY,false);
        untimedPass=prefs.getBoolean(PASS_UNTIMED_KEY,false);
        String saved=prefs.getString(SKIN_KEY,null);
        if(saved==null){
            // The two-skin release stored only the ocean flag.
            Choice previous=prefs.getBoolean(LEGACY_OCEAN_KEY,false)?Choice.OCEAN:Choice.GRASS;
            a.setSkin(previous);
            if(prefs.contains(LEGACY_OCEAN_KEY))saveSkin(previous);
        }else a.setSkin(TvRemote.savedSkin(saved));
    }
    private void saveSkin(Choice skin){
        prefs.edit().putString(SKIN_KEY,skin.name()).putBoolean(LEGACY_OCEAN_KEY,skin==Choice.OCEAN).apply();
    }
    private boolean autoPass(Mode selectedMode){
        return (selectedMode==Mode.CLASSIC&&classicPass)||(selectedMode==Mode.UNTIMED&&untimedPass);
    }
    private int bestFor(Mode selectedMode){
        return prefs.getInt(autoPass(selectedMode)?selectedMode.assistedKey:selectedMode.key,0);
    }
    void shortcut(String action){
        if("com.cloudhop.game.RUN".equals(action))activate(Choice.CHALLENGE);
        else if("com.cloudhop.game.UNTIMED".equals(action))activate(Choice.UNTIMED);
        else if("com.cloudhop.game.CLASSIC".equals(action))activate(Choice.CLASSIC);
        else if("com.cloudhop.game.PRACTICE".equals(action))start(false);
    }
    void resume(){
        active=true;
        muted=prefs.getBoolean("mute",false);
        if(menuPage())readSettings();
        musicEnabled=prefs.getBoolean("music",!muted);
        updateMusic();
        if(motion)link.start();
        lastTick=0;invalidate();
    }
    void suspend(){
        active=false;
        updateMusic();
        if(page==Page.RUN||page==Page.COUNT)go(Page.PAUSE);
        disconnect();
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!focused)sounds.stopCountdown();
    }
    void release(){link.stop();sounds.release();music.release();}
    private boolean menuPage(){
        return page==Page.HOME||page==Page.SETTINGS||page==Page.SKINS||page==Page.GUIDE;
    }
    private void updateMusic(){
        Music.Track track=Music.Track.OFF;
        if(active&&musicEnabled){
            if(page==Page.RUN)track=Music.Track.RACE;
            else if(menuPage()||page==Page.COUNT||
                    (page==Page.LOBBY&&!recover))track=Music.Track.MENU;
        }
        music.play(track,page==Page.COUNT&&!muted);
    }
    private void disconnect(){
        link.stop();
        onPeer(false,"");
    }
    private void go(Page next){
        if(page==Page.COUNT)countdown.cancel();
        if((page==Page.COUNT||page==Page.RUN)&&next!=Page.RUN)sounds.stopCountdown();
        page=next;age=stable=blind=0;nextStatus=0;
        modeReporter.changed();
        if(next!=Page.RUN)run.breakHold();
        ui.remote.enter(next);
        updateMusic();
    }
    private void home(){
        recover=false;
        motion=host.television;
        if(motion)link.start();else disconnect();
        go(Page.HOME);
    }
    private void lobby(Mode selectedMode){
        mode=selectedMode;
        best=bestFor(mode);
        motion=true;recover=false;
        if(active)link.start();
        go(Page.LOBBY);
    }
    private void start(boolean withMotion){
        motion=withMotion;
        if(!motion)disconnect();
        run.reset(mode,motion,automatic,autoPass(mode));
        scorePop=0;newBest=false;
        if(!motion){
            choices=mode==Mode.CLASSIC?new Move[]{Move.DUCK,Move.JUMP}:new Move[3];
            options();
        }
        prepare(3);
    }
    private void prepare(int seconds){
        recover=motion&&!ready();
        go(recover?Page.LOBBY:Page.COUNT);
        if(!recover)countdown.begin(seconds);
    }
    boolean atHome(){return page==Page.HOME;}
    boolean back(){
        if(page==Page.HOME)return false;
        if(page==Page.SETTINGS||page==Page.SKINS){closeOptions();return true;}
        if(page==Page.RUN||page==Page.COUNT)go(Page.PAUSE);
        else if(page==Page.PAUSE&&!host.television)prepare(2);
        else home();
        return true;
    }
    private void sound(String name){if(!muted)sounds.play(name);}
    private void event(String name){
        sound(name);
        if(name.equals("score")){
            scorePop=.72f;nextStatus=0;
            if(motion&&!simulated&&run.score>best){
                newBest=true;best=run.score;
                prefs.edit().putInt(run.autoPass()?mode.assistedKey:mode.key,best).apply();
            }
        }
        if(name.equals("crash"))go(Page.HIT);
    }
    private boolean ready(){
        return paired&&!pose.equals("LOST")&&SystemClock.elapsedRealtime()-lastPacket<520;
    }
    @Override public void onPeer(boolean connected,String name){
        modeReporter.reset();
        // A replacement peer can connect before the next draw. Discard the old
        // count immediately so recovery always gets a new two-second sequence.
        if(active&&motion&&!connected&&(page==Page.COUNT||page==Page.RUN)){
            recover=true;
            go(Page.LOBBY);
        }
        // The LAN regression client identifies itself so test runs never set records.
        simulated=connected&&"CloudHop-test".equals(name);
        oldCamera=false;
        gait=Gait.IDLE;
        paired=connected;leaps=-1;pose="LOST";guidance="FRAME";stable=0;lastPacket=nextStatus=0;
        run.breakHold();
    }
    @Override public void onSignal(String value){
        if(!active||!motion||!paired)return;
        if(modeReporter.request(value)){
            reportMode(SystemClock.elapsedRealtime());
            return;
        }
        if(!value.startsWith("P "))return;
        String[] parts=value.split(" ");
        if(parts.length==3||parts.length==4){
            oldCamera=true;gait=Gait.IDLE;pose="LOST";
            run.breakHold();
            return;
        }
        if(parts.length!=5)return;
        int n;
        try{n=Integer.parseInt(parts[2]);}catch(NumberFormatException e){return;}
        Move move=Move.parse(parts[1]);
        if(n<0||(move==null&&!parts[1].equals("LOST")&&!parts[1].equals("OTHER")))return;
        oldCamera=false;
        guidance=parts[3];
        pose=parts[1];lastPacket=SystemClock.elapsedRealtime();
        gait=pose.equals("LOST")?Gait.IDLE:Gait.parse(parts[4]);
        boolean jumped=leaps>=0&&n>leaps&&!pose.equals("LOST");
        leaps=n;
        if(page==Page.RUN&&host.hasWindowFocus())run.sample(move,jumped,lastPacket,gait);
        else if(jumped&&page==Page.END&&age>.9f)start(true);
    }
    private void reportMode(long now){
        if(!motion||!paired)return;
        String packet=modeReporter.poll(now,menuPage()?null:mode,automatic,autoPass(mode));
        if(packet!=null)link.send(packet);
    }
    private void report(long now){
        if(!motion||!paired||now<nextStatus)return;
        nextStatus=now+140;
        String report;
        switch(page){
        case HOME:case GUIDE:case SETTINGS:case SKINS:report="MENU";break;
        case RUN:report=run.signal();break;
        case HIT:case END:report="END";break;
        case COUNT:report=automatic?"AUTO_COUNT":"COUNT";break;
        case PAUSE:report="PAUSE";break;
        default:report="WAIT";
        }
        link.send(report);
    }
    private void update(float dt,long now){
        clock+=dt;age+=dt;
        // Refresh even during a short tracking interruption or a paused game.
        reportMode(now);
        if(!host.hasWindowFocus()){
            if(page==Page.LOBBY)stable=0;
            if(page==Page.RUN||(page==Page.COUNT&&countdown.digit()>0))go(Page.PAUSE);
            report(now);
            return;
        }
        if(motion&&(page==Page.RUN||page==Page.COUNT)){
            if(ready())blind=0;
            else {
                if(blind==0)sounds.stopCountdown();
                blind+=dt;
                if(!paired||blind>.34f){recover=true;go(Page.LOBBY);}
                else {run.gait=Gait.IDLE;run.breakHold();return;}
            }
        }
        switch(page){
        case LOBBY:
            stable=ready()&&gait==Gait.IDLE&&pose.equals("STAND")?stable+dt:0;
            if(stable>=1.15f){if(recover)prepare(2);else start(true);}
            break;
        case RUN:
            wrong=Math.max(0,wrong-dt);
            scorePop=Math.max(0,scorePop-dt);
            Runner.Gate previous=run.gate;
            // Never coast on stale gait samples while the LAN heartbeat is still live.
            if(motion&&now-lastPacket>=300){
                run.gait=Gait.IDLE;
                run.breakHold();
            }else run.step(dt,gait);
            if(previous!=run.gate){
                if(!motion)options();
                nextStatus=0;
            }
            break;
        case HIT:
            if(age>.68f){event("end");go(Page.END);}
            break;
        default:break;
        }
        // Include a countdown entered from LOBBY on this very frame.
        if(page==Page.COUNT){
            switch(countdown.frame(dt)){
            case COUNT:sound("count");break;
            case START:go(Page.RUN);event("start");break;
            default:break;
            }
        }
        report(now);
    }
    @Override protected void onSizeChanged(int width,int height,int oldW,int oldH){
        if(height<=0||width<=0)return;
        scale=Math.min(height/540f,width/920f);
        w=width/scale;mid=w/2;lastTick=0;
    }
    @Override protected void onDraw(Canvas canvas){
        if(scale<=0)return;
        long now=SystemClock.elapsedRealtime();
        float dt=lastTick==0?0:Math.min(.08f,(now-lastTick)*.001f);
        lastTick=now;
        if(active)update(dt,now);
        canvas.drawColor(INK);
        canvas.save();
        canvas.translate(0,(getHeight()-540*scale)/2);
        canvas.scale(scale,scale);
        canvas.clipRect(0,0,w,540);
        a.bind(canvas,w,clock);
        if(menuPage()){
            a.menuScene(clock*12);
            if(page==Page.HOME)ui.menu(paired,muted,musicEnabled,bestFor(Mode.CHALLENGE),
                bestFor(Mode.UNTIMED),bestFor(Mode.CLASSIC),!link.localAddress().isEmpty(),automatic,classicPass,untimedPass);
            else if(page==Page.SETTINGS)ui.settings(automatic,classicPass,untimedPass);
            else if(page==Page.SKINS)ui.skins();
            else ui.guide();
        }else{
            track.world(540,page==Page.LOBBY&&!recover?0:run.distance);
            if(page==Page.LOBBY){
                track.readyFox();
                String help=oldCamera?"请把采集手机更新到 1.9 或更高版本":
                    !ready()?Guidance.message(guidance):pose.equals("STAND")&&gait==Gait.IDLE?
                    (automatic?"保持站立，倒计时后自动前行":"保持站立，倒计时后原地踏步或跑步"):
                    mode==Mode.CLASSIC?"正对镜头站直，双膝保持平齐":"请正对镜头站直，双手自然下垂";
                ui.lobby(mode,paired,recover,ready(),help,link.localAddress(),stable,best,automatic,autoPass(mode));
            }else if(page==Page.COUNT){
                track.readyFox();
                ui.hud(run,muted,musicEnabled,motion,best);
                if(countdown.digit()>0)a.headline(""+countdown.digit(),mid,163,119,GOLD);
                a.rect(mid,277,454,52,26,NIGHT);
                String tip=motion?(automatic?"自动前行，跟着示范做动作":"原地走或跑才前进，停步可做动作"):host.television?
                    "左右选择示范动作，按确认键提交":"点击下方与示范匹配的动作";
                if(!motion&&mode==Mode.CLASSIC)
                    tip=host.television?"方向键 ↓ 下蹲    ↑ 跳跃":"左侧下蹲，右侧跳跃";
                if(run.autoPass())tip=run.needsSteps()?"原地走跑前进，到达障碍自动通过":"自动前行，到达障碍自动通过";
                a.text(tip,mid,276,22,WHITE);
            }else{
                track.race(run,page==Page.RUN&&run.moving(),page==Page.HIT||page==Page.END,age,scorePop);
                if(page==Page.RUN){
                    ui.hud(run,muted,musicEnabled,motion,best);
                    ui.task(run,motion,ready(),pose,guidance);
                    if(!motion)ui.practice(choices,selected,wrong>0&&!run.autoPass(),run.gate.open);
                }else if(page!=Page.HIT)ui.summary(page==Page.END,newBest,motion,run,best);
            }
        }
        canvas.restore();
        if(active)postInvalidateOnAnimation();
    }
    private void options(){
        wrong=0;
        if(mode==Mode.CLASSIC){selected=host.television?0:-1;return;}
        selected=host.television?1:-1;
        int correct=random.nextInt(3);
        for(int i=0;i<3;i++){
            if(i==correct){choices[i]=run.gate.move;continue;}
            Move pick;
            do{pick=moves[random.nextInt(moves.length)];}
            while(pick==run.gate.move||(i>0&&pick==choices[0])||(i>1&&pick==choices[1]));
            choices[i]=pick;
        }
    }
    private void choose(int i){
        if(motion||run.gate.open||i<0||i>=choices.length)return;
        selected=i;
        if(choices[i]==run.gate.move)run.practice(choices[i]);
        else wrong=.62f;
    }
    private void toggleSound(){
        muted=!muted;
        prefs.edit().putBoolean("mute",muted).putBoolean("music",musicEnabled).apply();
        if(muted)sounds.stopCountdown();
        if(page==Page.COUNT)updateMusic();
    }
    private void toggleMusic(){
        musicEnabled=!musicEnabled;
        prefs.edit().putBoolean("music",musicEnabled).apply();
        updateMusic();
    }
    private void closeOptions(){
        Choice origin=page==Page.SKINS?Choice.SKIN:Choice.SETTINGS;
        go(Page.HOME);
        ui.remote.selected=origin;
    }
    private void activate(Choice choice){
        switch(choice){
        case CHALLENGE:case UNTIMED:case CLASSIC:
            ui.remote.remember(choice);
            lobby(choice==Choice.CHALLENGE?Mode.CHALLENGE:choice==Choice.CLASSIC?Mode.CLASSIC:Mode.UNTIMED);break;
        case SETTINGS:
            go(Page.SETTINGS);
            ui.remote.selected=automatic?Choice.AUTO:Choice.STEPS;
            break;
        case SKIN:
            go(Page.SKINS);
            ui.remote.selected=a.skin();
            break;
        case GRASS:case OCEAN:case VOLCANO:case POLAR:case GALAXY:
            a.setSkin(choice);
            saveSkin(choice);
            closeOptions();
            break;
        case AUTO:case STEPS:
            automatic=choice==Choice.AUTO;
            prefs.edit().putBoolean(AUTO_KEY,automatic).apply();
            break;
        case PASS_CLASSIC:
            classicPass=!classicPass;
            prefs.edit().putBoolean(PASS_CLASSIC_KEY,classicPass).apply();
            break;
        case PASS_UNTIMED:
            untimedPass=!untimedPass;
            prefs.edit().putBoolean(PASS_UNTIMED_KEY,untimedPass).apply();
            break;
        case HELP:go(Page.GUIDE);break;
        case UPDATE:host.checkUpdates();break;
        case RACE:host.openRace();break;
        case CAMERA:host.openCamera();break;
        case CLOSE:if(page==Page.GUIDE)go(Page.HOME);else closeOptions();break;
        case SOUND:toggleSound();break;
        case MUSIC:toggleMusic();break;
        case NETWORK:MainActivity.network(host,link);break;
        case PRACTICE:if(recover)home();else start(false);break;
        case HOME:home();break;
        case PLAY:if(page==Page.PAUSE)prepare(2);else start(motion);break;
        }
    }
    boolean remote(KeyEvent event){
        int key=event.getKeyCode();
        boolean ok=TvRemote.confirm(key),dir=TvRemote.directional(key);
        if(key==KEYCODE_BUTTON_B){
            if(event.getAction()==KeyEvent.ACTION_UP)host.onBackPressed();
            return true;
        }
        if(!ok&&!dir&&key!=KEYCODE_MEDIA_PLAY_PAUSE&&key!=KEYCODE_BUTTON_START)return false;
        if(event.getAction()!=KeyEvent.ACTION_DOWN||event.getRepeatCount()>0)return true;
        if(page==Page.HIT)return true;
        if(page==Page.RUN&&!motion&&(dir||ok)){
            if(ok)choose(selected);
            else if(mode==Mode.CLASSIC&&(key==KEYCODE_DPAD_UP||key==KEYCODE_DPAD_DOWN))
                choose(key==KEYCODE_DPAD_DOWN?0:1);
            else{
                int delta=key==KEYCODE_DPAD_RIGHT||key==KEYCODE_DPAD_DOWN?1:-1;
                selected=Math.floorMod(selected+delta,choices.length);
            }
        }else if(page==Page.RUN||page==Page.COUNT){
            if(!dir)go(Page.PAUSE);
        }else if(dir)ui.remote.move(page,key);
        else if(ok)activate(ui.remote.selected);
        else if(page==Page.PAUSE)prepare(2);
        return true;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(scale<=0||e.getActionMasked()!=MotionEvent.ACTION_DOWN)return true;
        float x=e.getX()/scale,y=(e.getY()-getHeight()*.5f)/scale+270;
        Choice item=ui.pick(page,x,y);
        if(item!=null){ui.remote.selected=item;activate(item);}
        else if(page==Page.RUN||page==Page.COUNT){
            if(Math.abs(y-54)<38&&Math.abs(x-w+80)<34)go(Page.PAUSE);
            else if(Math.abs(y-54)<38&&Math.abs(x-w+148)<34)toggleSound();
            else if(Math.abs(y-54)<38&&Math.abs(x-w+216)<34)toggleMusic();
            else if(page==Page.RUN&&!motion&&Math.abs(y-480)<36)
                choose(Math.round((x-mid)/218+(choices.length-1)*.5f));
        }
        return true;
    }
}
