package com.cloudhop.game;

import static com.cloudhop.game.RangeMenu.*;
import static com.cloudhop.game.RangeMenu.Page.*;

public final class RangeMenuTest {
    private static void check(boolean ok,String detail){
        if(!ok)throw new AssertionError(detail);
    }
    private static void left(RangeMenu m){
        m.choose();m.preview();m.begin(100);
        check(m.page==COUNT&&m.count==4,"preparation");
        m.advance(4099);
        check(m.page==COUNT&&m.count==1,"early start");
        m.advance(4100);
        for(int t=2800;t<=4050;t+=50)m.sample(.2f,t);
        check(m.page==LEFT&&m.left()<0,"old camera frame");
        for(int t=4100;t<=5300;t+=50)m.sample(.18f,t);
        check(m.page==RIGHT&&m.left()==.18f,"left");
    }
    private static void right(RangeMenu m){
        for(int t=5400;t<=6800;t+=50)m.sample(.25f,t);
        check(m.page==RIGHT&&m.progress()==0,"too close");
        for(int t=6900;t<=8100;t+=50)m.sample(.79f,t);
        check(m.page==DONE&&m.result().right==.79f,"right");
    }
    private static void menu(){
        RangeMenu m=new RangeMenu();
        check(!m.visible()&&m.active()==DriveRange.LARGE&&span(m.active())==80,"default");
        m.restore(-3,45);
        check(m.lens==FRONT&&m.selected()==LARGE,"fallback");
        for(int i=0;i<=2;i++){
            m.choose();
            check(m.select(i)&&m.selected()==i&&!m.visible(),"preset");
        }
        left(m);
        check(!m.select(CUSTOM),"partial commit");
        right(m);
        check(m.saved()==null&&m.active()==DriveRange.LARGE,"unconfirmed commit");
        check(m.select(CUSTOM)&&m.page==CLOSED&&m.selected()==CUSTOM,"save");
        DriveRange saved=m.saved();
        check(saved==m.active()&&span(m.active())==61,"wrong range");
        left(m);m.interrupted();
        check(m.page==PREVIEW&&m.left()<0&&m.saved()==saved,"pause");
        left(m);right(m);m.choose();m.close();
        check(m.saved()==saved,"cancel replaced saved range");
        left(m);m.lens(WIDE);
        check(m.page==PREVIEW&&m.left()<0&&m.active()==DriveRange.LARGE&&m.saved()==null,"switch");
        m.restorePoints(WIDE,.2f,.95f);
        m.restorePoints(REAR,.5f,.42f);
        check(span(m.active())==75,"wide lens");
        m.lens(REAR);
        check(m.saved()==null&&m.selected()==LARGE,"invalid stored points");
        m.lens(FRONT);m.choose();
        check(m.select(SMALL)&&m.active()==DriveRange.SMALL,"reselect");
        m.choose();
        check(m.select(CUSTOM)&&m.active()==saved,"re-use");
        m.restore(CUSTOM,WIDE);
        check(m.active().left==.2f&&m.active().right==.95f,"restore");
    }
    private static void stream(){
        RaceStream s=new RaceStream();
        s.connection(false,10);
        check(s.waiting(11),"initially waiting");
        s.connection(true,50);
        check(!s.current(50,400)&&!s.waiting(50),"connected but idle");
        s.sample(100);
        check(s.current(499,RaceStream.DRIVE_MS)&&!s.current(500,RaceStream.DRIVE_MS),"steering freeze");
        check(s.current(749,RaceStream.STATUS_MS)&&!s.current(750,RaceStream.STATUS_MS),"state freeze");
        long t=100;
        for(int gap:new int[]{2043,2977}){
            t+=gap;
            check(!s.current(t,400)&&!s.waiting(t),"brief outage");
            s.sample(t);
            check(s.current(t,400),"resume fresh");
        }
        s.connection(false,6000);s.sample(6010);
        check(s.recovering(13999)&&!s.current(6010,400)&&s.waiting(14000),"recovery window");
        s.connection(true,15000);
        check(!s.current(15000,400),"stale after reconnect");
        s.sample(15100);s.reset();
        check(s.waiting(15101),"exit");
    }
    private static void fastStart(){
        RaceSession s=new RaceSession(false,1,sound->{});
        for(int i=0;i<120&&s.number!=1;i++)s.tick(.02f,0,true);
        check(s.number==1,"not armed");
        s.tick(.08f,-1,false);
        check(s.number==1&&s.race.x==HammerRace.START,"brief blur");
        for(int i=0;i<32;i++)s.tick(.02f,Math.min(1,i/12f),true);
        check(s.stage==RaceSession.Stage.COUNT&&s.race.x==HammerRace.START,"premature launch");
        for(int i=0;i<4;i++)s.tick(.02f,1,true);
        check(s.stage==RaceSession.Stage.RUN&&s.race.x>HammerRace.START,"early stride missed");
        RaceSession lost=new RaceSession(false,1,sound->{});
        for(int i=0;i<90;i++)lost.tick(.02f,0,true);
        lost.tick(.24f,-1,false);
        check(lost.stage==RaceSession.Stage.WAIT&&lost.race.time==0,"start without player");
    }
    public static void main(String[] args){
        menu();stream();fastStart();
        System.out.println("Lens calibration, start timing, input deadlines and reconnection passed");
    }
}
