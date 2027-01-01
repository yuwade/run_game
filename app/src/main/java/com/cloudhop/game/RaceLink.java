package com.cloudhop.game;

import android.content.Context;
import android.os.SystemClock;
import java.util.ArrayDeque;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** One phone and one race screen. LanLink pins the peer, session and packet order. */
final class RaceLink implements LanLink.Listener {
    interface Listener {
        void onConnected(boolean connected);
        void onDrive(boolean handheld,float position,boolean ready,boolean dash);
        void onRaceStatus(int level,String stage);
        default void onRangeStep(RangeMenu.Page page){}
    }

    private final LanLink link;
    private final Protocol protocol;

    RaceLink(Context context,boolean controller,Listener listener){
        link=new LanLink(context,controller,this,true);
        protocol=new Protocol(controller,listener,link::send);
    }

    LanLink transport(){return link;}
    void start(){link.start();}
    void stop(){
        link.stop();
        protocol.reset(false);
    }
    void sendDrive(boolean handheld,float position,boolean ready,boolean dash){
        protocol.drive(handheld,position,ready,dash,SystemClock.elapsedRealtime());
    }
    void sendStatus(int level,String stage){protocol.status(level,stage);}
    void sendRangeStep(RangeMenu.Page page){protocol.range(page);}

    @Override public void onPeer(boolean connected,String ignored){
        protocol.reset(connected);
        protocol.listener.onConnected(connected);
    }
    @Override public void onSignal(String value){protocol.receive(value);}

    // The high-rate steering stream carries the oldest unacknowledged swipe.
    // Repeated packets and lost ACKs never produce a second dash on the TV.
    static final class Protocol {
        private static final Pattern STAGE=Pattern.compile("[A-Za-z0-9_-]{1,32}");
        // A swipe must expire before the TV freezes a stale control stream.
        private static final int MAX_AGE_MS=320;
        private static final class Swipe {
            final long id,at;
            Swipe(long id,long at){this.id=id;this.at=at;}
        }
        private final boolean controller;
        private final Listener listener;
        private final Consumer<String> send;
        private final ArrayDeque<Swipe> queue=new ArrayDeque<>();
        private boolean connected,pressed;
        private long next,seen;

        Protocol(boolean controller,Listener listener,Consumer<String> send){
            this.controller=controller;
            this.listener=listener;
            this.send=send;
        }
        synchronized void reset(boolean paired){
            connected=paired;
            queue.clear();
            next=seen=0;
            // Keep the button edge across reconnects until the next release.
        }
        synchronized void drive(boolean handheld,float position,boolean ready,boolean dash,long now){
            if(!controller)return;
            boolean rising=dash&&!pressed;
            pressed=dash;
            if(!connected)return;
            if(!handheld||!ready)queue.clear();
            while(!queue.isEmpty()&&now-queue.peek().at>=MAX_AGE_MS)queue.remove();
            if(rising&&handheld&&ready&&queue.size()<6)queue.add(new Swipe(++next,now));
            long id=queue.isEmpty()?0:queue.peek().id;
            int x=position>=0&&position<=1?Math.round(position*10000):-1;
            send.accept((handheld?"D B ":"D A ")+x+(ready?" 1 ":" 0 ")+id);
        }
        // Older TVs ignore this optional status and freeze on the preceding
        // not-ready drive packet. Never transmit landmarks or calibration points.
        synchronized void range(RangeMenu.Page page){
            if(connected&&controller&&page!=RangeMenu.Page.CLOSED)send.accept("M "+page.name());
        }
        synchronized void status(int level,String stage){
            if(connected&&!controller&&level>=0&&stage!=null&&STAGE.matcher(stage).matches())
                send.accept("S "+level+" "+stage);
        }
        synchronized void receive(String message){
            if(!connected||message==null||message.length()>64)return;
            String[] f=message.split(" ",-1);
            try{
                if(controller){
                    if(f.length==2&&f[0].equals("A")&&!queue.isEmpty()){
                        if(Long.parseLong(f[1])==queue.peek().id)queue.remove();
                    }else if(f.length==3&&f[0].equals("S")&&STAGE.matcher(f[2]).matches()){
                        int level=Integer.parseInt(f[1]);
                        if(level>=0)listener.onRaceStatus(level,f[2]);
                    }
                    return;
                }
                if(f.length==2&&f[0].equals("M")){
                    try{
                        RangeMenu.Page page=RangeMenu.Page.valueOf(f[1]);
                        if(page!=RangeMenu.Page.CLOSED)listener.onRangeStep(page);
                    }catch(IllegalArgumentException ignored){}
                    return;
                }
                if(f.length!=5||!f[0].equals("D"))return;
                boolean handheld=f[1].equals("B"),ready=f[3].equals("1");
                if((!handheld&&!f[1].equals("A"))||(!ready&&!f[3].equals("0")))return;
                int x=Integer.parseInt(f[2]);
                long id=Long.parseLong(f[4]);
                if(x< -1||x>10000||id<0||(id>0&&(!handheld||!ready)))return;
                boolean dash=id>seen;
                if(dash)seen=id;
                if(id>0)send.accept("A "+id);
                listener.onDrive(handheld,x<0?-1:x/10000f,ready,dash);
            }catch(NumberFormatException ignored){ /* Ignore malformed or overflowing fields. */ }
        }
    }
}
