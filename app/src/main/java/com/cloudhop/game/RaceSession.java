package com.cloudhop.game;

/** Single-player and TV share this start gate, clock and recovery logic. */
final class RaceSession {
    enum Stage { WAIT, COUNT, RUN, HIT, WIN, PAUSE, LOST }
    interface Audio { void play(String sound); }
    final HammerRace race;
    final Audio audio;
    private float hold,delay,missing;
    private boolean started,revved;
    boolean paused,ready;
    int number,failures;
    Stage stage=Stage.WAIT;

    RaceSession(boolean handheld,int level,Audio audio){
        this.audio=audio;
        race=new HammerRace(handheld);
        reset(level);
    }
    private void reset(int level){
        race.reset(level);
        hold=missing=number=0;
        started=revved=false;
        stage=Stage.WAIT;
    }

    boolean dash(){
        if(paused||stage!=Stage.RUN||!ready||!race.dash())return false;
        audio.play("vroom");
        return true;
    }

    void tick(float dt,float x,boolean live){
        ready=live&&(race.dashMode||(x>=0&&x<=1));
        if(paused){stage=Stage.PAUSE;return;}
        if(race.phase!=HammerRace.Phase.RUN){
            boolean won=race.phase==HammerRace.Phase.WIN;
            stage=won?Stage.WIN:Stage.HIT;
            race.tick(dt,0);
            if(race.age>=(won?2.35f:1.95f)){
                reset(won&&race.level<Integer.MAX_VALUE?race.level+1:race.level);
            }
            return;
        }
        if(!started){
            // Once "1" is on screen the start is armed. An early stride must
            // not silently reset the countdown. Never move on a missing sample.
            boolean armed=!race.dashMode&&number==1;
            if(armed&&!ready&&(missing+=dt)<.22f){stage=Stage.COUNT;return;}
            missing=0;
            if(!ready||(!race.dashMode&&!armed&&x>(number==0?.09f:.14f))){
                hold=missing=number=0;
                stage=Stage.WAIT;
                return;
            }
            hold+=dt;
            if(hold<.32f){stage=Stage.WAIT;return;}
            if(number==0){
                delay=1.95f;
                stage=Stage.COUNT;
            }else delay-=dt;
            int next=Math.min(3,(int)Math.ceil((delay-.00001f)/.65f));
            if(next>0){
                if(next!=number)audio.play("count");
                number=next;
                stage=Stage.COUNT;
                return;
            }
            audio.play("start");
            started=true;
            number=0;
        }
        // A missing camera subject / stale packet must stop both car and hammers.
        if(!ready){stage=Stage.LOST;return;}
        stage=Stage.RUN;
        int slams=race.slams,passed=race.passed;
        race.tick(dt,x);
        if(race.phase==HammerRace.Phase.CRASH){
            stage=Stage.HIT;
            failures++;
            audio.play("crash");
        }else if(race.phase==HammerRace.Phase.WIN){
            stage=Stage.WIN;
            audio.play("cheer");
        }else if(slams<race.slams)audio.play("slam");
        else if(race.dashMode&&passed<race.passed)audio.play("score");
        else if(!race.dashMode&&!revved&&race.x>145){
            revved=true;
            audio.play("vroom");
        }
    }
}
