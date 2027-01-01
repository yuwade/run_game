package com.cloudhop.game;

import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import static com.cloudhop.game.RaceArt.*;
import static com.cloudhop.game.RaceActivity.Screen;
import static com.cloudhop.game.RaceSession.Stage;

final class RaceView extends View {
    private final RaceActivity host;
    private final RaceArt a;
    private long last;
    private float time,scale=1,ox,oy;
    private static final String[] LEVELS={"","海湾初试","加速落锤","双锤交替","三重考验","变速节拍","旋转重锤","移动落点"};
    // Shared drawing and hit bounds, directly below each camera preview's controls.
    private static final float LOCAL_X=104,LOCAL_Y=289,LOCAL_HALF=82;
    private static final float PAD_X=302,PAD_Y=442,PAD_HALF=133;

    RaceView(RaceActivity host){
        super(host);
        this.host=host;
        a=new RaceArt(host);
        setClickable(true);
    }
    void resetClock(){
        last=0;
        postInvalidateOnAnimation();
    }
    @Override protected void onDraw(Canvas c){
        long now=SystemClock.elapsedRealtime();
        float dt=last==0||!host.running?0:Math.min(.12f,(now-last)*.001f);
        last=now;
        time+=dt;
        if(host.running)host.step(dt);
        scale=Math.min(getWidth()/960f,getHeight()/540f);
        ox=(getWidth()-scale*960)/2;
        oy=(getHeight()-scale*540)/2;
        c.save();
        c.translate(ox,oy);
        c.scale(scale,scale);
        a.circuit(c,time,ox/scale,oy/scale);
        if(host.ranges.visible())drawRanges();
        else if(host.screen==Screen.SETUP||host.waiting())setup();
        else if(host.screen==Screen.PAD)pad();
        else game(host.session);
        c.restore();
        if(host.running)postInvalidateOnAnimation();
    }

    private void panel(float x,float y,float w,float h){
        a.box(x-4,y+5,w+8,h+7,34,0x760b2340);
        a.box(x-4,y-4,w+8,h+8,34,WHITE);
        a.box(x,y,w,h,30,0xffc2ddee);
        a.box(x,y,w,h-6,30,0xfff7fcff);
    }
    private void button(String label,float x,float y,float w,boolean primary,boolean focus){
        if(focus)a.box(x-w/2-7,y-34,w+14,73,26,0xff11c2ef);
        a.box(x-w/2,y-24,w,55,19,primary?0xffb93d24:0xff055a9a);
        a.box(x-w/2,y-26,w,51,19,primary?0xffff7825:0xff098ee0);
        a.box(x-w/2+2,y-25,w-4,25,17,primary?0xffffa72b:0xff2faaf1);
        a.box(x-w/2+19,y-23,w-38,2,1,0x75ffffff);
        a.label(label,x,y+2,23,primary?0xffb74520:0xff0061ae);
        a.label(label,x,y,23,WHITE);
    }
    private void pill(String label,float x,float y,float w){
        a.box(x-w/2,y-21,w,44,22,0xe610304d);
        a.fit(label,x,y,19,w-14,WHITE);
    }
    private void lenses(boolean pad){
        DriveInput input=host.rearInput();
        if(input==null)return;
        float x=pad?PAD_X:LOCAL_X,y=pad?PAD_Y:LOCAL_Y,half=pad?PAD_HALF:LOCAL_HALF;
        a.box(x-half,y-22,2*half,44,22,0xf510304d);
        String label=input.wideLabel();
        if(label==null){
            a.fit("设备未开放广角",x,y,17,half*2-16,0xffc1dfef);
            return;
        }
        boolean wide=input.isWide();
        a.box(x+(wide?-half:0)+3,y-19,half-6,38,19,AQUA);
        a.fit(pad?label+" 广角":label,x-half/2,y,19,half-15,wide?INK:WHITE);
        a.fit(pad?"1× 标准":"1×",x+half/2,y,19,half-15,wide?WHITE:INK);
    }
    private boolean tapLenses(float x,float y,boolean pad){
        DriveInput input=host.rearInput();
        if(input==null||input.wideLabel()==null)return false;
        float cx=pad?PAD_X:LOCAL_X,cy=pad?PAD_Y:LOCAL_Y;
        if(Math.abs(y-cy)>25||Math.abs(x-cx)>(pad?PAD_HALF:LOCAL_HALF))return false;
        input.setWide(x<cx);
        return true;
    }
    private void back(){pill("‹  返回",75,44,103);}
    private void tab(boolean b,float x){
        boolean active=host.handheld==b;
        a.box(x-89,136,178,62,17,active?BLUE:0xffd8e9f3);
        a.box(x-86,139,172,56,15,active?0xffe4f7ff:0xfff1f7fc);
        a.oval(x-57,167,18,18,active?BLUE:0xff89a3ba);
        a.label(b?"B":"A",x-57,167,21,WHITE);
        a.label(b?"右挥冲刺":"镜头体感",x+17,167,21,active?INK:0xff56728d);
        if(active){
            a.oval(x+81,139,12,12,BLUE);
            a.line(x+75,139,x+80,144,3,WHITE);
            a.line(x+78,144,x+88,134,3,WHITE);
        }
    }
    private void trackingChoice(){
        boolean objects=host.ranges.objects;
        a.box(520,204,360,36,18,0xffd9eaf4);
        a.box(objects?522:700,206,178,32,16,NAVY);
        a.label("移动物体",611,222,18,objects?WHITE:NAVY);
        a.label("人体识别",789,222,18,objects?NAVY:WHITE);
    }
    private void distanceRow(){
        a.box(520,245,360,49,16,0xffb1d7ee);
        a.box(522,247,356,45,14,0xffe0f5ff);
        a.label("移动距离",585,269,20,INK);
        a.fit(host.ranges.label(),752,269,20,184,BLUE);
        a.line(850,262,858,270,4,BLUE);
        a.line(850,278,858,270,4,BLUE);
    }
    private void rangeCard(float x,int preset,DriveRange range){
        boolean picked=host.ranges.selected()==preset;
        a.box(x-100,149,200,149,21,picked?BLUE:0xffcbdfed);
        a.box(x-97,152,194,142,18,picked?0xffe3f7ff:WHITE);
        a.label(RangeMenu.NAMES[preset],x,182,21,INK);
        a.label(RangeMenu.span(range)+"%",x,222,34,picked?BLUE:NAVY);
        a.box(x-75,259,150,8,4,0xffd4e4ee);
        float l=x-75+150*range.left,r=x-75+150*range.right;
        int color=picked?BLUE:0xff629dba;
        a.box(l,259,r-l,8,4,color);
        a.oval(l,263,7,7,color);a.oval(r,263,7,7,color);
        if(picked)checkmark(x+81,164);
    }
    private void checkmark(float x,float y){
        a.oval(x,y,14,14,BLUE);
        a.line(x-7,y,x-1,y+6,3,WHITE);
        a.line(x-2,y+6,x+8,y-5,3,WHITE);
    }
    private String lensName(){
        return host.ranges.lens==RangeMenu.FRONT?"前置镜头":host.ranges.lens==RangeMenu.WIDE?"后置广角":"后置 1×";
    }
    private static String endpoints(DriveRange range){
        return "左端 "+RangeMenu.percent(range.left)+"%    右端 "+RangeMenu.percent(range.right)+"%";
    }
    private void drawRanges(){
        RangeMenu m=host.ranges;
        if(m.camera()){calibration(m);return;}
        panel(118,36,724,457);
        pill("‹  返回",204,83,106);
        a.label("移动距离",480,80,31,INK);
        a.label("百分比表示移动范围占画面宽度的比例，数值越大，移动距离越长",480,120,17,0xff506c86);
        rangeCard(260,0,DriveRange.SMALL);
        rangeCard(480,1,DriveRange.NORMAL);
        rangeCard(700,2,DriveRange.LARGE);
        DriveRange saved=m.saved();
        boolean picked=m.selected()==RangeMenu.CUSTOM;
        a.box(160,319,640,100,20,picked?BLUE:0xffcee4f1);
        a.box(163,322,634,94,17,picked?0xffe3f7ff:0xffedf7fc);
        if(picked)checkmark(180,330);
        a.fit("自定义  ·  "+lensName(),298,350,21,247,INK);
        a.fit(saved==null?"按场地大小设置左右端点":endpoints(saved),298,387,18,255,NAVY);
        if(saved!=null)button(picked?"使用当前":"使用已存",517,366,146,false,false);
        button(saved==null?"校准左右端点":"重新校准",saved==null?651:693,366,saved==null?237:165,true,false);
        a.label("默认大范围 80%    ·    选择后自动保存    ·    各镜头分别记录端点",480,455,17,0xff47647e);
    }
    private void calibration(RangeMenu m){
        back();
        pill("自定义移动距离   ·   "+lensName(),480,44,345);
        pill("切换镜头",858,44,144);
        a.box(51,104,502,306,9,WHITE);
        lenses(true);
        if(m.objects&&m.page==RangeMenu.Page.PREVIEW)pill("重采背景",89,442,135);
        panel(579,100,334,348);
        int x=746;
        if(m.page==RangeMenu.Page.PREVIEW){
            a.label("校准左右端点",x,150,27,INK);
            a.label(m.objects?"先移到左端，再移到右端":"先站到左端，再走到右端",x,205,21,BLUE);
            a.label(m.objects?"两端各停留 1.2 秒":"双肩入镜，各站稳 1.2 秒",x,248,20,NAVY);
            a.label("开始后有 4 秒准备时间",x,287,19,NAVY);
            button("开始校准",x,375,257,true,false);
        }else if(m.page==RangeMenu.Page.COUNT){
            a.label("准备移到左端",x,160,26,INK);
            a.oval(x,256,65,65,BLUE);
            a.label(""+m.count,x,255,74,WHITE);
            a.label(m.objects?"固定手机，从左侧移入目标":"面向镜头，保持双肩入镜",x,378,20,NAVY);
        }else if(m.page==RangeMenu.Page.DONE){
            DriveRange r=m.result();
            a.label("校准完成",x,149,27,INK);
            a.label("移动范围  "+RangeMenu.span(r)+"%",x,205,29,BLUE);
            a.label(endpoints(r),x,247,20,NAVY);
            button("保存并使用",x,317,256,true,false);
            button("重新校准",x,390,256,false,false);
        }else{
            boolean right=m.page==RangeMenu.Page.RIGHT;
            a.label(right?"第 2 步   ·   右端":"第 1 步   ·   左端",x,148,21,BLUE);
            a.label(right?"请移到右端":"请移到左端",x,200,28,INK);
            String hint=m.center<0?(m.objects?"请在镜头前移动目标":"保持双肩入镜"):right&&m.center<m.left()+DriveRange.MIN_SPAN?
                "请再往右移动":!right&&m.center>1-DriveRange.MIN_SPAN?"请再往左移动":"请停稳 1.2 秒";
            a.label(hint,x,245,20,NAVY);
            a.box(x-128,281,256,16,8,0xffd3e6f1);
            float w=m.progress()*256;
            if(w>0)a.box(x-128,281,w,16,8,BLUE);
            button("重新开始",x,375,244,false,false);
        }
        String tip=m.page==RangeMenu.Page.DONE?"确认后保存到当前镜头":m.center<0?host.status:
                "两端至少相隔画面宽度的 20%    ·    记录成功后会有提示音";
        a.fit(tip,480,505,20,869,WHITE);
    }
    private void tapRanges(float x,float y){
        RangeMenu m=host.ranges;
        if(!m.camera()){
            if(x>137&&x<271&&y>47&&y<117){host.exitRange();return;}
            if(y>=145&&y<=302){
                for(int i=0;i<3;i++)if(Math.abs(x-260-i*220)<=102){host.selectRange(i);return;}
            }
            if(y>=319&&y<=419&&x>=160&&x<=800){
                if(m.saved()==null||x>=603)host.customize();
                else host.selectRange(RangeMenu.CUSTOM);
            }
            return;
        }
        if(tapLenses(x,y,true))return;
        if(m.objects&&m.page==RangeMenu.Page.PREVIEW&&x>14&&x<162&&y>412&&y<471){
            host.background();return;
        }
        if(y<86&&x<149){host.exitRange();return;}
        if(y<86&&x>766){host.flip();return;}
        if(x<603||x>890)return;
        if(m.page==RangeMenu.Page.DONE){
            if(y>281&&y<354)host.selectRange(RangeMenu.CUSTOM);
            else if(y>=354&&y<430)host.beginCalibration();
        }else if(m.page!=RangeMenu.Page.COUNT&&y>329&&y<421)host.beginCalibration();
    }

    private void remoteCalibration(){
        switch(host.remoteRange){
            case COUNT: notice("准备校准左端","将目标移到活动区域左端");break;
            case LEFT: notice("请移到左端","保持目标入镜，停稳 1.2 秒");break;
            case RIGHT: notice("左端已记录，请移到右端","保持目标入镜，停稳 1.2 秒");break;
            case DONE: notice("左右端点已记录","请在手机上点「保存并使用」");break;
            case PREVIEW: notice("准备校准移动距离","请在手机上点「开始校准」");break;
            default: notice("正在设置移动距离","请在手机上选择移动范围");
        }
    }
    private void trackerBar(){
        float pos=host.livePosition();
        a.box(336,22,288,46,22,0xeb10304d);
        a.label(pos<0?"未识别":"位置",380,45,17,pos<0?GOLD:WHITE);
        a.box(425,42,174,6,3,0xff547b99);
        if(pos>=0){
            float x=425+174*pos;
            a.box(425,42,174*pos,6,3,AQUA);
            a.oval(x,45,9,9,AQUA);a.oval(x,45,4,4,WHITE);
        }
    }

    private void setup(){
        if(!host.tv)back();
        a.title(251,144+3*sin(2*time),400);
        a.hero(253,435,318);
        panel(488,57,424,398);
        boolean television=host.tv;
        a.label(television?"等待手机连接":"选择操控方式",700,99,28,INK);
        for(int j=-1;j<=1;j+=2)for(int i=0;i<3;i++){
            float x=700+j*(119+12*i);
            a.line(x-4,106,x+4,91,6,i==0?RED:i==1?AMBER:GOLD);
        }
        if(television){
            for(int i=0;i<3;i++)a.oval(678+22*i,158,6,6,sin(time*4-i)>0?BLUE:0xffc2ddee);
            a.label("手机与电视连接同一局域网",700,207,22,INK);
            a.fit("手机点「动作采集」自动切换",700,244,21,350,NAVY);
            a.fit("也可从「极速闯关」选「控制电视」",700,279,19,350,NAVY);
            button("手动配对",700,337,326,host.choice==0,host.choice==0);
            button("遥控器试玩",700,409,326,host.choice==1,host.choice==1);
        }else{
            tab(false,605);tab(true,795);
            if(host.handheld){
                a.label("横握手机，向右轻挥冲刺",700,237,22,INK);
                a.label("每挥一次前进一段，停稳后再挥",700,273,19,0xff47647e);
            }else{
                trackingChoice();
                distanceRow();
            }
            button("本机试玩",700,337,356,true,false);
            button("控制电视",700,406,356,false,false);
        }
        a.label(television?"方向键选择    ·    确认键进入    ·    返回键退出":
                !host.handheld&&host.ranges.objects?"固定手机，让人或物体从左侧进入画面":"看准落锤间隙，冲过方格旗！",480,505,21,WHITE);
    }
    private void pad(){
        back();
        pill("手动配对",862,44,128);
        a.box(288,20,384,49,24,NAVY);
        a.oval(324,44,7,7,host.connected&&!host.syncing?AQUA:GOLD);
        String stage;
        switch(host.remoteStage){
            case "RUN":stage="行驶中";break;
            case "COUNT":stage="倒计时";break;
            case "HIT":stage="即将重试";break;
            case "WIN":stage="成功过关";break;
            case "PAUSE":stage="已暂停";break;
            case "LOST":stage="等待恢复";break;
            default:stage="准备起跑";
        }
        String state=host.remoteLevel>0?"第 "+host.remoteLevel+" 关   ·   "+stage:"正在连接";
        a.label(host.syncing?"正在恢复连接":host.connected?state:"等待电视开启「极速闯关」",491,44,21,WHITE);
        if(host.handheld){
            a.title(298,157,378);
            a.hero(276+host.pulse*180,425,273);
        }else{
            a.box(51,104,502,306,9,WHITE);
        }
        panel(581,111,328,293);
        a.label(host.handheld?"B   右挥冲刺":host.ranges.objects?"A   移动物体":"A   人体识别",745,157,26,BLUE);
        a.label(host.handheld?"握稳后向右轻挥":"左侧起步，向右移动",745,210,23,INK);
        a.fit(host.pulse>0?"已识别右挥":host.status,745,252,19,294,NAVY);
        if(!host.handheld){
            button("切换镜头",745,host.ranges.objects?308:334,236,false,false);
            if(host.ranges.objects){
                a.box(627,349,236,40,17,0xffd5efff);
                a.label("重采背景",745,369,20,BLUE);
            }
            pill("移动距离  ·  "+host.ranges.label()+"  ›",745,442,290);
            lenses(true);
        }
        else{
            float x=690+host.pulse*96;
            for(int j=0;j<3;j++,x+=30){
                a.line(x,307,x+18,326,9,BLUE);
                a.line(x,345,x+18,325,9,BLUE);
            }
        }
        a.label(host.syncing?"等待电视恢复连接":host.connected?"请看电视上的落锤和倒计时":"手机和电视连入同一局域网后会自动配对",480,505,21,WHITE);
    }

    private void game(RaceSession s){
        HammerRace race=s.race;
        Canvas c=a.c;
        boolean hit=s.stage==Stage.HIT,win=s.stage==Stage.WIN;
        float age=race.age;
        c.save();
        if(hit&&age<.38f)c.translate(6*sin(age*95)*(1-age/.38f),4*cos(age*82));
        a.finish();
        for(HammerRace.Hammer h:race.hammers)a.impact(h);
        for(int i=1;i<race.count;i++){
            float x=race.stop(i);
            a.box(x-27,411,54,23,9,0xff237766);
            a.label("停靠",x,423,15,WHITE);
        }
        if(!hit)a.car(race);
        boolean crushed=(s.failures&1)!=0;
        for(int i=0;i<race.count;i++)
            a.hammer(race.hammers[i],hit&&i==race.crashIndex?Math.min(1,age*10):0);
        if(hit){
            float x=race.x;
            if(!crushed||age<.28f){
                float size=Math.min(1,.42f+age*6)*(1+.045f*sin(15*age));
                a.sprite(BOOM,x,346,197*size,129*size);
            }
            if(crushed&&age>.11f)a.sprite(FLAT,x,374,135,58);
        }
        c.restore();

        a.box(24,22,151,53,20,0xf310304d);
        a.fit("第 "+race.level+" 关",99,48,24,141,GOLD);
        pill("暂停",878,46,110);
        if(host.preview()){
            a.box(22,90,164,118,8,WHITE);
            pill("切换镜头",104,238,139);
            if(host.ranges.objects)pill("重采背景",255,47,132);
            lenses(false);
        }
        a.label(race.level<LEVELS.length?LEVELS[race.level]:"极限组合",104,505,22,GOLD);
        String help;
        if(host.screen==Screen.PRACTICE)help="按遥控器确认键，冲过下一把锤";
        else if(host.handheld)help=race.dashing?"冲刺中，握稳手机":"向右轻挥手机，冲过下一把锤";
        else help="左右移动控制赛车，移到右侧线冲过终点";
        if(!race.dashMode&&!host.syncing&&host.remoteRange==RangeMenu.Page.CLOSED&&!hit&&!win)trackerBar();
        if(host.syncing){
            notice("正在恢复连接","本关已暂停，收到新动作后继续");
            help="请保持手机与电视连接同一局域网";
        }else if(host.remoteRange!=RangeMenu.Page.CLOSED){
            remoteCalibration();
            help="本关已暂停，设置完成后继续";
        }else if(s.stage==Stage.WAIT||s.stage==Stage.LOST){
            boolean aligned=s.ready&&!host.handheld;
            String tip=host.handheld?"准备冲刺":aligned?"移到左侧起跑线":"准备起跑";
            if(host.screen==Screen.TV&&!s.ready)tip="等待手机动作信号";
            if(host.screen==Screen.PRACTICE)tip="准备出发";
            notice(s.stage==Stage.LOST?(host.handheld?"信号中断，已暂停":"目标丢失，已暂停"):tip,
                host.screen==Screen.PRACTICE?"按确认键冲刺":host.screen==Screen.LOCAL&&!s.ready?host.status:
                host.handheld?"倒计时后向右轻挥":!s.ready?"请在镜头前移动目标":"向左移动，让上方圆点到达左端");
        }else if(s.stage==Stage.COUNT){
            a.oval(480,252,58,58,0xf0102947);
            a.oval(480,252,53,53,0xff245283);
            a.label(Integer.toString(s.number),480,252,79,GOLD);
            if(!race.dashMode)help=s.number==1?"准备出发！":"保持在左侧，等待倒计时结束";
        }else if(hit)notice(crushed?"被砸扁了！":"撞上重锤了！","即将重试第 "+race.level+" 关");
        else if(win){
            a.confetti(age);
            a.sprite(CUP,480,152+5*sin(time*6),237,135);
            notice("第 "+race.level+" 关通过！",host.handheld?"准备挑战下一关":"回到左侧，准备下一关");
        }
        boolean tap=host.handheld&&host.screen==Screen.LOCAL;
        boolean setting=host.preview();
        a.fit(help,tap||setting?469:513,505,21,tap||setting?493:587,WHITE);
        if(tap){
            a.box(733,483,201,44,21,race.dashing?NAVY:BLUE);
            a.label(race.dashing?"冲刺中":s.stage==Stage.RUN?"点按冲刺":"等待起跑",833,505,20,WHITE);
        }else if(setting){
            a.box(733,483,201,44,21,BLUE);
            a.label("移动距离  "+RangeMenu.span(host.ranges.active())+"%  ›",833,505,19,WHITE);
        }else if(host.screen==Screen.TV)a.label(host.syncing?"重连中":"已连接",878,505,18,host.syncing?GOLD:AQUA);
        if(s.paused){
            c.drawColor(0x8c081d34);
            panel(274,130,412,279);
            a.label("已暂停",480,187,32,INK);
            button("继续游戏",480,259,311,true,host.tv&&host.choice==0);
            button(host.screen==Screen.TV?"退出赛车":"返回选择",480,338,311,false,host.tv&&host.choice==1);
        }
    }
    private void notice(String title,String detail){
        a.box(268,210,424,105,25,0xf410304d);
        a.fit(title,480,244,29,393,GOLD);
        a.fit(detail,480,284,19,395,WHITE);
    }

    @Override public boolean onTouchEvent(MotionEvent event){
        if(event.getActionMasked()!=MotionEvent.ACTION_UP)return true;
        performClick();
        float x=(event.getX()-ox)/scale,y=(event.getY()-oy)/scale;
        if(host.ranges.visible()){tapRanges(x,y);return true;}
        if(host.screen==Screen.SETUP||host.waiting()){
            if(y<84&&x<149)host.leave();
            else if(!host.tv&&x>506&&x<892&&y>=127&&y<=202)host.handheld=x>=700;
            else if(!host.tv&&!host.handheld&&x>510&&x<890&&y>202&&y<243)host.trackingMode(x<700);
            else if(!host.tv&&!host.handheld&&x>510&&x<890&&y>=243&&y<303)host.openRanges();
            else if(x>510&&x<890&&y>=306&&y<375){
                if(host.tv)host.network();else host.play(Screen.LOCAL);
            }else if(x>510&&x<890&&y>=375&&y<448)host.play(host.tv?Screen.PRACTICE:Screen.PAD);
        }else if(host.screen==Screen.PAD){
            if(tapLenses(x,y,true))return true;
            if(y<86&&x<149)host.leave();
            else if(y<86&&x>772)host.network();
            else if(!host.handheld&&x>615&&x<877&&y>274&&y<398){
                if(host.ranges.objects&&y>=344)host.background();
                else if(host.ranges.objects||y>295&&y<373)host.flip();
            }
            else if(!host.handheld&&x>590&&x<899&&y>411&&y<471)host.openRanges();
        }else if(host.session.paused){
            if(x>304&&x<656){
                if(y>221&&y<298)host.pauseGame();
                else if(y>=298&&y<378)host.leave();
            }
        }else if(y<86&&x>789)host.pauseGame();
        else if(host.preview()&&host.ranges.objects&&x>180&&x<330&&y<80)host.background();
        else if(tapLenses(x,y,false))return true;
        else if(host.preview()&&x>20&&x<192&&y>210&&y<264)host.flip();
        else if(x>714&&y>469){
            if(host.preview())host.openRanges();else host.press();
        }
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
