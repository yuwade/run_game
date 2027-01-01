package com.cloudhop.game;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;
import java.io.IOException;

/** Two streamed loops share a single game focus request. All calls run on the UI thread. */
final class Music {
    enum Track { OFF, MENU, RACE }
    private static final long FADE_MS=360;
    private final AudioManager manager;
    private final AudioFocusRequest request;
    private final Handler handler=new Handler();
    private final Loop menu,race;
    private Track requested=Track.OFF;
    private boolean hasFocus,interrupted,released,quietCountdown;
    private long fadeStart;

    private final class Loop {
        final Track track;
        final float level;
        MediaPlayer player;
        boolean prepared,playing;
        float gain,from,to;

        Loop(Context host,AudioAttributes attrs,Track track,String asset,float level){
            this.track=track;
            this.level=level;
            try(AssetFileDescriptor fd=host.getAssets().openFd(asset)){
                player=new MediaPlayer();
                player.setAudioAttributes(attrs);
                player.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
                player.setLooping(true);
                player.setOnErrorListener((p,what,extra)->{
                    if(player==p){
                        Log.w("CloudHop","Music "+track+" error "+what+"/"+extra);
                        close();
                        if(requested==track)play(Track.OFF);
                    }
                    return true;
                });
                player.setOnPreparedListener(p->{
                    if(player!=p)return;
                    prepared=true;
                    if(track==requested)apply();
                });
                player.prepareAsync();
            }catch(IOException|RuntimeException e){
                Log.w("CloudHop","Cannot open "+asset,e);
                close();
            }
        }
        void target(boolean selected){
            from=gain;
            // Keep the same menu player running under the starting lights.
            to=selected?level*(quietCountdown?.27f:1f):0;
            if(selected&&!playing){
                player.setVolume(0,0);
                player.start();
                playing=true;
                Log.i("CloudHop","Music started "+track);
            }
        }
        void fade(float progress){
            if(!playing)return;
            gain=progress>=1?to:from+(to-from)*progress;
            player.setVolume(gain,gain);
            if(gain==0&&to==0){
                player.pause();
                playing=false;
            }
        }
        void close(){
            if(player!=null)player.release();
            player=null;
            prepared=playing=false;
            gain=from=to=0;
        }
    }

    Music(Context host){
        AudioAttributes attrs=new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        manager=host.getSystemService(AudioManager.class);
        request=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs).setOnAudioFocusChangeListener(this::focus).build();
        menu=new Loop(host,attrs,Track.MENU,"music/meadow.ogg",.28f);
        race=new Loop(host,attrs,Track.RACE,"music/sprint.ogg",.36f);
    }
    private void focus(int state){
        if(!hasFocus||released)return;
        interrupted=state!=AudioManager.AUDIOFOCUS_GAIN;
        if(state==AudioManager.AUDIOFOCUS_LOSS)abandon();
        apply();
    }
    void play(Track track){play(track,false);}
    void play(Track track,boolean countdown){
        if(released)return;
        boolean quiet=track==Track.MENU&&countdown;
        if(track==requested&&quiet==quietCountdown&&(track==Track.OFF||hasFocus))return;
        requested=track;
        quietCountdown=quiet;
        if(track==Track.OFF)abandon();
        else if(!hasFocus){
            hasFocus=manager.requestAudioFocus(request)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            interrupted=false;
        }
        apply();
    }
    private final Runnable fade=new Runnable(){
        @Override public void run(){
            if(released)return;
            float p=Math.min(1,(SystemClock.uptimeMillis()-fadeStart)/(float)FADE_MS);
            try{
                menu.fade(p);
                race.fade(p);
                if(p<1)handler.postDelayed(this,16);
            }catch(IllegalStateException e){failed(e);}
        }
    };
    private void apply(){
        Loop wanted=requested==Track.MENU?menu:requested==Track.RACE?race:null;
        if(wanted!=null&&wanted.player==null){abandon();wanted=null;}
        if(!hasFocus||interrupted)wanted=null;
        // Keep the outgoing track audible until the next one has finished preparing.
        if(wanted!=null&&!wanted.prepared)return;
        handler.removeCallbacks(fade);
        try{
            menu.target(wanted==menu);
            race.target(wanted==race);
            if(wanted==null){
                // Muting, losing focus or leaving the foreground must silence both immediately.
                menu.fade(1);
                race.fade(1);
            }else{
                fadeStart=SystemClock.uptimeMillis();
                fade.run();
            }
        }catch(IllegalStateException e){failed(e);}
    }
    private void failed(IllegalStateException e){
        Log.w("CloudHop","Music playback unavailable",e);
        release();
    }
    private void abandon(){
        if(!hasFocus)return;
        hasFocus=false;
        manager.abandonAudioFocusRequest(request);
    }
    void release(){
        if(released)return;
        released=true;
        handler.removeCallbacks(fade);
        abandon();
        menu.close();
        race.close();
    }
}
