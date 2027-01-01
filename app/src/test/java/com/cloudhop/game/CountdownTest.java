package com.cloudhop.game;

import static com.cloudhop.game.Countdown.Cue.*;

public final class CountdownTest {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }

    private static void sequence(Countdown count,int seconds,int fps){
        count.begin(seconds);
        check(count.digit()==0,"shortcut must wait for a playable frame");
        check(count.frame(.08f)==COUNT&&count.digit()==seconds,"first visible digit");
        int before=0,beeps=1,starts=0;
        // GameView samples elapsedRealtime in integer milliseconds.
        for(int frame=1;frame<=(seconds+1)*fps;frame++){
            int now=Math.round(frame*1000f/fps);
            int old=count.digit();
            Countdown.Cue cue=count.frame((now-before)*.001f);
            before=now;
            check(count.digit()==Math.max(0,seconds-now/1000),"wrong digit at "+now);
            if(old==count.digit())check(cue==NONE,"cue on unchanged frame");
            else if(count.digit()==0){
                check(cue==START,"launch tone");
                starts++;
            }else{
                check(cue==COUNT,"short tone missing");
                beeps++;
            }
            check(count.frame(0)==NONE,"redraw cannot repeat a tone");
        }
        check(beeps==seconds&&starts==1,"exactly one tone per digit and launch");
    }

    private static void interruption(){
        Countdown count=new Countdown();
        check(count.frame(.08f)==NONE,"home");
        count.begin(3);
        count.cancel();
        check(count.frame(0)==NONE,"cancelled before first draw");
        for(int pausedAt=3;pausedAt>=1;pausedAt--){
            count.begin(3);
            count.frame(0);
            for(int i=0;i<(4-pausedAt)*20-1;i++)count.frame(.05f);
            check(count.digit()==pausedAt,"pause just before boundary");
            count.cancel();
            for(int i=0;i<80;i++)check(count.frame(.08f)==NONE,"stale cue after interruption");
            check(count.digit()==0,"stale digit after interruption");
            sequence(count,2,60);
        }
        // The renderer may enter a new countdown on the same number that
        // was visible in an interrupted attempt.
        count.begin(2);
        check(count.frame(0)==COUNT,"resume at two");
        count.begin(2);
        check(count.frame(0)==COUNT,"fresh attempt must announce two again");
    }

    private static void mutedDigits(){
        Countdown count=new Countdown();
        count.begin(3);
        StringBuilder audible=new StringBuilder();
        int starts=0;
        for(int i=0;i<=70;i++){
            // GameView consumes every cue. Its sound switch mutes digits 3
            // and 1, with unmute events in the middle of both digits.
            boolean muted=i<10||(i>=35&&i<48);
            Countdown.Cue cue=count.frame(.05f);
            if(cue==START)starts++;
            if(muted)continue;
            if(cue==COUNT)audible.append(count.digit());
            if(cue==START)audible.append('!');
        }
        check(starts==1&&"2!".contentEquals(audible),"unmute must not replay a digit");
    }

    public static void main(String[] args){
        for(int fps:new int[]{15,24,30,60,90,120}){
            Countdown count=new Countdown();
            sequence(count,3,fps);
            sequence(count,2,fps);
        }
        interruption();
        mutedDigits();
        System.out.println("Countdown cues passed at 15–120 fps, including interrupt, resume and mute");
    }
}
