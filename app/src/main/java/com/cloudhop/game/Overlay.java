package com.cloudhop.game;

import android.graphics.Path;
import static com.cloudhop.game.Art.*;
import static com.cloudhop.game.TvRemote.Choice;
import static com.cloudhop.game.TvRemote.SKIN_ORDER;
import static com.cloudhop.game.GameView.Page;

/** Mobile and TV share a landscape layout. Coordinates include the TV safe margins. */
final class Overlay {
    private final Art a;
    private final boolean tv;
    private final Path previewClip=new Path();
    private static final Move[] MOVES=Move.values();
    final TvRemote remote=new TvRemote();
    Overlay(Art art,boolean tv){a=art;this.tv=tv;}
    private float column(){return a.w*.54f;}
    // Leave room for the fox's feet and the focus ring on narrow TV screens.
    private float toolsColumn(){return Math.max(column(),a.w*.245f+365);}
    private float updateX(){return tv?144:153;}
    private static final float UPDATE_Y=123, UPDATE_W=172, SETTINGS_W=188, SKIN_Y=190;
    private static final float RACE_Y=185;
    private static final float OPTION_X=189, TRAVEL_Y=181, PASS_Y=365, OPTION_W=352;
    private static final float SKIN_CARD_Y=267, SKIN_PREVIEW_Y=203;
    private static final float CHALLENGE_Y=187, FREE_Y=264, CLASSIC_Y=341, TOOLS_Y=418;
    private void audioButtons(boolean muted,boolean music){
        a.disc(a.w-148,54,muted?"muted":"audio");
        a.disc(a.w-216,54,music?"music":"musicOff");
    }
    private void select(Choice id,float x,float y,float w,float h,String label,String icon,int tone){
        boolean focus=tv&&remote.selected==id;
        if(focus)ring(x,y,w,h);
        a.button(x,y,w,h,label,icon,tv?(focus?GOLD:WHITE):tone);
    }
    private void ring(float x,float y,float width,float h){
        a.rect(x,y+3,width+24,h+24,h,INK);
        a.rect(x,y+3,width+15,h+15,h,0xff37f2ff);
    }
    private void small(Choice id,float x,float y,String label,String symbol){
        boolean focused=tv&&remote.selected==id;
        if(focused)ring(x,y,149,45);
        a.rect(x,y+2,151,49,25,focused?GOLD:NIGHT);
        if(symbol!=null)a.icon(symbol,x-43,y+2,focused?INK:WHITE);
        a.text(label,x+(symbol!=null?15:0),y+1,21,focused?INK:WHITE);
    }
    private void raceButton(){
        float x=updateX(),y=RACE_Y;
        boolean focus=tv&&remote.selected==Choice.RACE;
        if(focus)ring(x,y,UPDATE_W,46);
        a.rect(x,y+6,UPDATE_W+7,54,27,0x5627194e);
        a.rect(x,y+2,UPDATE_W+6,53,27,WHITE);
        a.rect(x,y+3,UPDATE_W,47,24,focus?0xffd06d0a:0xff9c1841);
        a.rect(x,y-1,UPDATE_W,43,22,focus?GOLD:0xffe02c48);
        a.rect(x,y-9,UPDATE_W-8,25,16,focus?0xffffdf56:0xfffb4943);
        a.rect(x,y-19,126,3,2,0x80ffffff);
        // Checkered flag, angled into the turn.
        a.c.save();
        a.c.translate(x-64,y-1);
        a.c.rotate(9);
        a.line(0,14,0,-14,3.5f,WHITE);
        a.rect(13,-5,27,19,2,INK);
        for(int j=0;j<3;j++)for(int i=j%2;i<4;i+=2)
            a.rect(4+6*i,-10+5*j,6,5,0,WHITE);
        a.c.restore();
        a.text("极速闯关",x+18,y,24,focus?0xffa04712:0xffae1a3d);
        a.text("极速闯关",x+18,y-2,24,focus?INK:WHITE);
    }
    void menu(boolean connected,boolean muted,boolean music,int timedBest,int freeBest,int classicBest,boolean network,boolean automatic,
              boolean classicPass,boolean untimedPass){
        float x=column(), m=a.w/2;
        a.title(m,82+2*sin(a.time*2),391);
        if(tv){
            a.rect(144,58,178,48,24,NIGHT);
            a.oval(79,58,7,7,connected?0xff6affa8:GOLD);
            a.text(connected?"手机已连接":network?"等待手机":"等待网络",157,57,21,WHITE);
            float tools=toolsColumn();
            small(Choice.HELP,tools-174,TOOLS_Y,"动作图鉴",null);
            small(Choice.MUSIC,tools,TOOLS_Y,music?"音乐开":"音乐关",music?"music":"musicOff");
            small(Choice.SOUND,tools+174,TOOLS_Y,muted?"音效关":"音效开",muted?"muted":"audio");
        }else{
            a.disc(a.w-80,54,"?");
            audioButtons(muted,music);
            a.rect(153,54,200,47,24,NIGHT);
            a.icon("cup",84,53,GOLD);
            a.text("挑战最佳  "+timedBest,173,53,20,WHITE);
            select(Choice.CAMERA,x,TOOLS_Y,320,57,"动作采集","cam",SEA);
        }
        select(Choice.UPDATE,updateX(),UPDATE_Y,UPDATE_W,46,"检查更新","down",WHITE);
        a.line(updateX()-62,UPDATE_Y+14,updateX()-42,UPDATE_Y+14,3.2f,
                tv&&remote.selected==Choice.UPDATE?0xff783808:INK);
        raceButton();
        select(Choice.SETTINGS,a.w-updateX(),UPDATE_Y,SETTINGS_W,46,
                automatic?"设置 · 自动前行":"设置 · 走跑前行",null,WHITE);
        select(Choice.SKIN,a.w-updateX(),SKIN_Y,SETTINGS_W,46,
                "皮肤 · "+skinName(a.skin()),null,WHITE);
        select(Choice.CHALLENGE,x,CHALLENGE_Y,320,57,Runner.Mode.CHALLENGE.label,"timer",GOLD);
        select(Choice.UNTIMED,x,FREE_Y,320,57,Runner.Mode.UNTIMED.label,"check",GOLD);
        select(Choice.CLASSIC,x,CLASSIC_Y,320,57,Runner.Mode.CLASSIC.label,"up",GOLD);
        if(classicPass)passBadge(x+239,CLASSIC_Y);
        if(untimedPass)passBadge(x+239,FREE_Y);
        if(tv&&(remote.selected==Choice.CHALLENGE||remote.selected==Choice.UNTIMED||remote.selected==Choice.CLASSIC)){
            int record=remote.selected==Choice.UNTIMED?freeBest:remote.selected==Choice.CLASSIC?classicBest:timedBest;
            a.rect(a.w-137,58,164,48,24,NIGHT);
            a.icon("cup",a.w-190,57,GOLD);
            a.text("最佳  "+record,a.w-118,57,21,WHITE);
        }
        String note=automatic?"自动前行，跟着示范做动作过关":"原地走或跑才会前进，停步可做动作";
        if(classicPass||untimedPass)note=automatic?"标有「自动过障」的模式可自动通过":"原地走跑靠近障碍，标有「自动过障」时可直接通过";
        if(tv&&remote.selected==Choice.UPDATE)note="按确认键检查是否有新版本";
        else if(tv&&remote.selected==Choice.RACE)note="手机打开「动作采集」，按确认键自动切到赛车";
        else if(tv&&remote.selected==Choice.SETTINGS)note="按确认键设置前进方式和自动过障";
        else if(tv&&remote.selected==Choice.SKIN)note="按确认键预览和切换皮肤";
        else if(tv&&remote.selected!=Choice.CLASSIC)
            note=connected?"选择模式后按确认键，站直后自动起跑":"手机点「动作采集」，遥控器上下选择，确认进入";
        a.rect(m,488,40+note.length()*20,43,22,0xe8443529);
        a.text(note,m,487,20,WHITE);
    }
    private void passBadge(float x,float y){
        a.rect(x,y+2,119,43,22,WHITE);
        a.rect(x,y+2,113,37,19,0xff007e76);
        a.text("自动过障",x,y+1,21,WHITE);
    }
    private void card(float x,float y,float width,float height){
        a.rect(x,y+6,width,height,30,0x45113b53);
        a.rect(x,y,width,height,29,WHITE);
        a.rect(x,y,width-9,height-9,25,0xfffffaea);
    }
    void settings(boolean automatic,boolean classicPass,boolean untimedPass){
        float m=a.w/2;
        a.rect(m,270,a.w,540,0,0xa80b4269);
        card(m,270,810,478);
        a.text("前进方式",m-307,75,29,INK);
        select(Choice.CLOSE,m+316,75,108,40,"完成",null,WHITE);
        travelOption(m-OPTION_X,Choice.AUTO,automatic,"自动前行","站在原地也能前进");
        travelOption(m+OPTION_X,Choice.STEPS,!automatic,"走跑前行","原地走或跑才前进");
        a.text("自动通过障碍",m-278,288,29,INK);
        a.text("开启后，即使没做动作也能通过",m+190,289,20,0xff276880);
        passOption(m-OPTION_X,Choice.PASS_CLASSIC,classicPass,Runner.Mode.CLASSIC);
        passOption(m+OPTION_X,Choice.PASS_UNTIMED,untimedPass,Runner.Mode.UNTIMED);
        a.text("做对动作可提前通过，开启自动过障的成绩单独记录",m,436,20,INK);
        a.text(tv?"方向键选择，确认键切换，返回键退出":"点选即保存，可同时开启两种模式",m,471,19,0xff276880);
    }
    private void optionBox(float x,float y,float width,float h,Choice choice,boolean enabled){
        if(tv&&remote.selected==choice){
            a.rect(x,y,width+20,h+20,31,INK);
            a.rect(x,y,width+13,h+13,28,0xff37f2ff);
        }
        a.rect(x,y,width,h,23,enabled?0xff008f84:0xffaac9d6);
        a.rect(x,y,width-7,h-7,20,enabled?0xffd9f8ee:0xffedf5fa);
    }
    // The outer focus ring stays within the TV safe area at 920 logical pixels.
    private static float skinStep(float width){
        return Math.min(248,(width-100)/SKIN_ORDER.size());
    }
    private static float skinWidth(float step){
        return step-Math.min(20,Math.round(step*.1f));
    }
    private static float previewHeight(float width){
        return Math.max(100,(width-14)*9/16);
    }
    private static float skinOffset(float step,int i){
        return (i-(SKIN_ORDER.size()-1)*.5f)*step;
    }
    private static String skinName(Choice skin){
        switch(skin){
            case GALAXY:return "宇宙星河";
            case POLAR:return "极地冰川";
            case VOLCANO:return "火山地貌";
            case OCEAN:return "海底世界";
            default:return "云野草原";
        }
    }
    void skins(){
        float m=a.w/2,step=skinStep(a.w),width=skinWidth(step);
        a.rect(m,270,a.w,540,0,0xa80b4269);
        card(m,270,step*SKIN_ORDER.size()+40,478);
        a.text("选择皮肤",m-307,75,29,INK);
        select(Choice.CLOSE,m+316,75,108,40,"返回",null,WHITE);
        for(int i=0;i<SKIN_ORDER.size();i++)
            skinOption(m+skinOffset(step,i),width,SKIN_ORDER.get(i));
        a.text(tv?"左右选择，按确认键切换皮肤":"点选喜欢的场景即可切换皮肤",m,457,21,0xff276880);
    }
    private void skinOption(float x,float width,Choice id){
        boolean current=a.skin()==id;
        boolean focused=tv&&remote.selected==id;
        float w=width-14,h=previewHeight(width),y=SKIN_PREVIEW_Y;
        optionBox(x,SKIN_CARD_Y,width,h+150,id,current);
        previewClip.rewind();
        previewClip.addRoundRect(x-w/2,y-h/2,x+w/2,y+h/2,15,15,Path.Direction.CW);
        a.c.save();
        a.c.clipPath(previewClip);
        // Keep the runner large on narrow TVs by trimming the sides, never stretching it.
        a.preview(id,x,y,h*16/9,h);
        a.c.restore();
        float nameY=y+h/2+28,actionY=nameY+58;
        float actionWidth=Math.min(144,width-30);
        a.text(skinName(id),x,nameY,Math.min(26,width/6.4f),INK);
        if(current){
            a.rect(x,actionY,actionWidth,47,24,focused?GOLD:0xff007e76);
            a.icon("check",x-36,actionY,focused?INK:WHITE);
            a.text("使用中",x+17,actionY-1,20,focused?INK:WHITE);
        }else a.button(x,actionY,actionWidth,44,"选用",null,focused?GOLD:WHITE);
    }
    static Choice skinAt(float screenWidth,float offset,float y){
        float step=skinStep(screenWidth),width=skinWidth(step);
        if(Math.abs(y-SKIN_CARD_Y)>=(previewHeight(width)+150)/2+4)return null;
        for(int i=0;i<SKIN_ORDER.size();i++)
            if(Math.abs(offset-skinOffset(step,i))<width/2+4)return SKIN_ORDER.get(i);
        return null;
    }
    private void travelOption(float x,Choice choice,boolean current,String title,String hint){
        boolean focused=tv&&remote.selected==choice;
        optionBox(x,TRAVEL_Y,OPTION_W,132,choice,current);
        a.oval(x-115,TRAVEL_Y+49,39,6,0x24245673);
        if(choice==Choice.AUTO)a.coach.draw(Move.STAND,x-115,TRAVEL_Y-2,110);
        else a.image(a.stepping,null,x-115,TRAVEL_Y,114,114);
        int ink=focused?INK:WHITE;
        a.rect(x+42,TRAVEL_Y-22,207,45,23,focused?GOLD:current?0xff007e76:NIGHT);
        if(current)a.icon("check",x-21,TRAVEL_Y-22,ink);
        a.text(title,x+(current?60:42),TRAVEL_Y-23,24,ink);
        a.text(hint,x+42,TRAVEL_Y+26,20,INK);
    }
    private void passOption(float x,Choice choice,boolean enabled,Runner.Mode mode){
        boolean focused=tv&&remote.selected==choice;
        optionBox(x,PASS_Y,OPTION_W,74,choice,enabled);
        a.oval(x-135,PASS_Y,21,21,focused?GOLD:WHITE);
        a.icon(mode==Runner.Mode.CLASSIC?"up":"check",x-135,PASS_Y,INK);
        a.text(mode.label,x-44,PASS_Y-1,25,INK);
        float sw=x+99;
        a.rect(sw,PASS_Y,108,45,23,enabled?0xff007e76:0xff526f85);
        a.oval(sw+(enabled?31:-31),PASS_Y,17,17,WHITE);
        a.text(enabled?"开":"关",sw+(enabled?-17:17),PASS_Y-1,21,WHITE);
    }
    void guide(){
        float m=a.w/2;
        a.rect(m,270,a.w,540,0,0xa80b4269);
        card(m,270,812,486);
        a.text("动作图鉴",m-315,62,26,INK);
        a.text("以自己的左右为准，侧弯量力而行",m+10,61,20,0xff166d84);
        select(Choice.CLOSE,m+311,62,125,40,"返回",null,GOLD);
        for(int i=0;i<MOVES.length;i++){
            Move move=MOVES[i];
            float x=m+(i%5-2)*155,y=141+(i/5)*136;
            a.rect(x,y+17,144,128,17,0xffe4f7f4);
            a.coach.draw(move,x,y+3,103);
            a.text(move.label,x,y+65,19,INK);
        }
    }
    private String classicRule(){
        if(a.galaxy())return "下蹲躲过激光横杆，跳过能量箱";
        if(a.polar())return "下蹲躲过冰雪横杆，跳过冰块";
        if(a.volcano())return "下蹲躲过熔岩横杆，跳过熔岩石";
        if(a.ocean())return "下蹲躲过海底横杆，跳过宝箱";
        return "下蹲躲过横杆，跳过木箱";
    }
    void lobby(Runner.Mode mode,boolean connected,boolean recovering,boolean ready,String guide,
               String address,float progress,int best,boolean automatic,boolean autoPass){
        float m=a.w/2;
        a.disc(80,54,"back");
        a.rect(m,56,360,52,26,NIGHT);
        a.text(mode.label+"    ·    最佳 "+best,m,55,24,WHITE);
        card(m,205,640,208);
        String title=recovering&&!ready?"已暂停，等待恢复":ready?"准备起跑":connected?"采集手机已连接":"正在寻找采集手机";
        a.text(title,m,139,30,INK);
        String rule;
        if(autoPass)rule=automatic?"自动前行，到达障碍时自动通过":"原地走跑前进，到达障碍时自动通过";
        else if(mode==Runner.Mode.CLASSIC)rule=(automatic?"自动前行，":"原地走跑，")+classicRule();
        else if(automatic)rule=mode.timed?"自动前行，请在倒计时结束前完成动作":"自动前行，不限时，做对动作再通过";
        else rule=mode.timed?"原地走或跑才会前进，停步时暂停计时":"不限时，停步做对动作后踏步过关";
        a.text(rule,m,181,21,0xff07807f);
        a.text(connected?guide:"同一局域网内，在另一台手机点「动作采集」",m,225,22,INK);
        if(ready){
            meter(m,271,346,16,progress/1.15f,0xff15b891,0xffd7e6da);
        }else{
            String note=connected?"对准全身，头顶和双手两侧留出空间":address.isEmpty()?"请检查网络连接":"本机 IP    "+address;
            a.text(note,m,271,20,0xff287290);
        }
        if(!recovering)select(Choice.PRACTICE,m-141,474,232,53,tv?"遥控练习":"单机练习","pad",GOLD);
        else select(Choice.PRACTICE,m-141,474,232,53,"主菜单",null,WHITE);
        select(Choice.NETWORK,m+141,474,232,53,"配对设置",null,WHITE);
    }
    void summary(boolean end,boolean record,boolean motion,Runner run,int best){
        float m=a.w/2;
        a.rect(m,270,a.w,540,0,0x890b4269);
        card(m,270,615,368);
        a.text(end?(record?"新纪录！":"本轮结束"):"暂停休息",m,132,35,INK);
        a.text((motion?run.mode.label:"单机练习")+"    ·    通过 "+run.score+" 道"+(motion?"    ·    最佳 "+best:""),m,185,23,0xff087c98);
        if(end){
            a.coach.draw(run.gate.move,m-191,249,96);
            a.text("未完成   "+run.gate.move.label,m+35,229,22,INK);
            a.text(run.gate.move.hint,m+35,264,20,0xff287290);
        }else a.text(run.autoPass()?"已开启自动过障，可提前完成动作":motion?"回到镜头前，准备继续":"选择与示范相同的动作",m,250,23,INK);
        select(Choice.HOME,m-119,335,188,58,"主菜单",null,WHITE);
        select(Choice.PLAY,m+105,335,206,58,end?"再来一局":"继续奔跑",null,GOLD);
        a.text(end&&motion?"也可以站直后跳一下重玩":tv?"左右选择，按确认键继续":motion?"左右方向以你自己为准":"练习成绩不计入体感纪录",m,410,20,0xff276880);
    }
    private void meter(float x,float y,float width,float h,float fraction,int fill,int track){
        a.rect(x,y,width,h,h/2,track);
        float amount=width*Math.min(1,Math.max(0,fraction));
        if(amount>0)a.rect(x-(width-amount)*.5f,y,amount,h,h/2,fill);
    }
    void hud(Runner run,boolean muted,boolean music,boolean motion,int best){
        a.rect(158,54,212,54,27,NIGHT);
        a.icon("cup",81,54,GOLD);
        a.text(""+run.score,128,53,28,WHITE);
        a.text(motion?"最佳 "+best:"练习",209,54,18,0xffffe997);
        a.disc(a.w-80,54,"pause");
        audioButtons(muted,music);
        a.rect(a.w-157,119,170,48,25,NIGHT);
        a.text(run.mode.label+"  "+run.level()+" 级",a.w-157,119,19,WHITE);
    }
    private void coachCard(){
        a.rect(164,210,220,224,32,0x50113b53);
        a.rect(164,204,220,224,32,WHITE);
        a.rect(164,204,210,214,27,0xffdef8f7);
        a.oval(164,201,92,92,0xfff6fffd);
    }
    private void stepCue(Runner run){
        Runner.Gate gate=run.gate;
        boolean moving=run.moving();
        float m=a.w/2;
        if(!moving||gate.approaching()){
            coachCard();
            a.oval(164,291,44,7,0x28245673);
            a.image(a.stepping,null,168,200,197,197);
            // A left/right pair of footprints shows the cadence independently
            // of the single-leg obstacle, which uses one arrow below a sneaker.
            float beat=sin(a.time*5.3f);
            for(int side=-1;side<=1;side+=2){
                float x=164+side*76,y=226+beat*11*side;
                int color=side*beat>0?0xff109ca5:0xff88dbd4;
                a.c.save();
                a.c.rotate(15*side,x,y);
                a.oval(x,y-9,10,15,color);
                a.oval(x,y+12,8,8,color);
                a.c.restore();
            }
        }
        boolean crossed=gate.passed();
        String title=crossed?"通过！":gate.assisted?"自动过障":gate.open?"动作正确":moving?"继续前进":"原地走或跑";
        String tip=moving?(gate.open?"继续踏步，保持前进":"留意前方的动作提示"):
            crossed?"继续踏步，前往下一关":gate.open?"再迈步，穿过障碍":"左右脚交替抬起";
        a.rect(m,83,342,111,34,0x38133b58);
        a.rect(m,78,342,111,34,WHITE);
        a.rect(m,78,334,103,31,gate.open?0xff007e76:NIGHT);
        a.text(title,m,58,32,GOLD);
        a.text(tip,m,98,22,WHITE);
        if(gate.approaching())meter(m,120,222,7,gate.approachProgress(),0xff57ecc4,0x77335064);
    }
    void task(Runner run,boolean motion,boolean ready,String pose,String guidance){
        Runner.Gate g=run.gate;
        float m=a.w/2;
        boolean urgent=!run.autoPass()&&run.mode.timed&&g.remaining()<1.6f&&!g.open;
        boolean stepping=run.needsSteps()&&(g.approaching()||g.open);
        if(stepping){
            stepCue(run);
        }else if(g.open){
            a.rect(m,82,257,84,34,WHITE);
            a.rect(m,82,249,76,31,0xff00ae84);
            a.icon("check",m-85,82,WHITE);
            a.text(g.passed()?"通过！":g.assisted?"自动过障":"动作正确",m+21,80,32,WHITE);
        }else{
            coachCard();
            a.coach.draw(g.move,164,199,209);
            a.rect(m,93,346,128,34,0x38133b58);
            a.rect(m,88,346,128,34,WHITE);
            a.rect(m,88,338,120,31,urgent&&run.moving()?0xffab3c21:NIGHT);
            a.text(g.move.label,m,55,34,GOLD);
            a.text(g.move.hint,m,91,20,WHITE);
            if(run.autoPass()){
                meter(m-49,123,198,12,g.time/g.window,0xff57ecc4,0x77335064);
                a.text("自动过障",m+105,121,19,0xff79f4dd);
            }else if(run.mode.timed){
                meter(m-28,123,227,12,g.remaining()/g.window,urgent?GOLD:0xff57ecc4,0x77335064);
                int ticks=(int)Math.ceil(g.remaining()*10);
                a.text((ticks/10)+"."+(ticks%10)+"s",m+121,120,19,WHITE);
            }else a.text(g.waiting()?"正在等你，做对再出发":"不限时，做对即可通过",m,124,18,0xff79f4dd);
            if(g.held>0)meter(164,304,141,8,g.progress(),0xff18c294,0xffccdeda);
        }
        if(!motion)return;
        String tip;
        if(!ready)tip="等待识别";
        else if(stepping)tip=run.moving()?"正在前进":"迈步后前进";
        else if(g.waiting())tip="先完成动作";
        else if(g.open)tip=g.passed()?"通过障碍":"正在过关";
        else if(run.autoPass())tip=run.needsSteps()&&!run.moving()?"迈步后前进":"到达自动通过";
        else if(run.needsSteps()&&run.needsStillness()&&run.moving())tip="请停步做动作";
        else if(g.move.name().equals(pose))tip="保持动作";
        else if(guidance.equals("LIMBS"))tip="手脚请入镜";
        else if(!run.needsSteps())tip="跟着示范做";
        else if(!run.moving()&&run.mode.timed)tip="计时暂停";
        else tip="可停步做动作";
        String current=run.autoPass()||g.open||stepping||pose.equals("OTHER")||!ready?"":"    ·    "+Guidance.poseLabel(pose,guidance);
        a.rect(m,484,426,48,24,NIGHT);
        a.oval(m-186,484,7,7,ready&&run.moving()?0xff60ffb5:GOLD);
        a.text((run.needsSteps()?run.gait.label:"自动前行")+"    ·    "+tip+current,m+11,483,19,WHITE);
    }
    void practice(Move[] options,int selected,boolean wrong,boolean passed){
        float m=a.w/2;
        if(passed)return;
        for(int i=0;i<options.length;i++){
            float x=m+(i-(options.length-1)*.5f)*218;
            if(tv&&i==selected)ring(x,480,195,51);
            a.button(x,480,195,51,options[i].label,null,i==selected?GOLD:WHITE);
        }
        if(wrong)a.headline("再选一次",m,415,26,0xffed571e);
    }
    Choice pick(Page page,float x,float y){
        float m=a.w/2;
        switch(page){
          case HOME:
            if(Math.abs(x-a.w+updateX())<SETTINGS_W/2+8&&Math.abs(y-UPDATE_Y)<32)return Choice.SETTINGS;
            if(Math.abs(x-a.w+updateX())<SETTINGS_W/2+3&&Math.abs(y-SKIN_Y)<32)return Choice.SKIN;
            if(Math.abs(x-updateX())<UPDATE_W/2+8&&Math.abs(y-UPDATE_Y)<32)return Choice.UPDATE;
            if(Math.abs(x-updateX())<UPDATE_W/2+8&&Math.abs(y-RACE_Y)<=30)return Choice.RACE;
            if(!tv&&Math.abs(y-54)<35){
                if(Math.abs(x-a.w+80)<34)return Choice.HELP;
                if(Math.abs(x-a.w+148)<34)return Choice.SOUND;
                if(Math.abs(x-a.w+216)<34)return Choice.MUSIC;
            }
            float toolX=x-toolsColumn();
            if(tv&&Math.abs(y-TOOLS_Y)<35&&Math.abs(toolX)<253)
                return toolX<-87?Choice.HELP:toolX>87?Choice.SOUND:Choice.MUSIC;
            float dx=x-column();
            if(Math.abs(dx)>172)return null;
            if(Math.abs(y-CHALLENGE_Y)<37)return Choice.CHALLENGE;
            if(Math.abs(y-FREE_Y)<37)return Choice.UNTIMED;
            if(Math.abs(y-CLASSIC_Y)<37)return Choice.CLASSIC;
            if(!tv&&Math.abs(y-TOOLS_Y)<37)return Choice.CAMERA;
            break;
          case SETTINGS:case SKINS:
            if(Math.abs(x-m-316)<64&&Math.abs(y-75)<29)return Choice.CLOSE;
            if(page==Page.SKINS)return skinAt(a.w,x-m,y);
            if(Math.abs(Math.abs(x-m)-OPTION_X)>OPTION_W/2+4)return null;
            if(Math.abs(y-TRAVEL_Y)<70)return x<m?Choice.AUTO:Choice.STEPS;
            if(Math.abs(y-PASS_Y)<42)return x<m?Choice.PASS_CLASSIC:Choice.PASS_UNTIMED;
            break;
          case GUIDE:return Choice.CLOSE;
          case LOBBY:
            if(Math.abs(x-80)<38&&Math.abs(y-54)<38)return Choice.HOME;
            if(Math.abs(y-474)<41&&Math.abs(x-m)<270)return x<m?Choice.PRACTICE:Choice.NETWORK;
            break;
          case END:case PAUSE:
            if(Math.abs(y-335)<42&&Math.abs(x-m)<230)return x<m?Choice.HOME:Choice.PLAY;
            break;
          default:break;
        }
        return null;
    }
}
