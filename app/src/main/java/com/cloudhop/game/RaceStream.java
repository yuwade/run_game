package com.cloudhop.game;

/** Radio liveness is separate from input freshness. A paired but stale
 * controller must not continue to drive, advance the clock or send a dash. */
final class RaceStream {
    static final int DRIVE_MS=400, STATUS_MS=650, GRACE_MS=8000;
    private long last=-1,disconnected=-1;
    private boolean paired;
    private boolean played;
    void reset(){
        paired=played=false;
        last=disconnected=-1;
    }
    void connection(boolean active,long now){
        paired=active;
        if(!active&&disconnected<0)disconnected=now;
        last=-1;
    }
    void sample(long now){
        if(!paired)return;
        last=now;
        played=true;
        disconnected=-1;
    }
    boolean current(long now,int limit){return paired&&last>=0&&now>=last&&now-last<limit;}
    boolean recovering(long now){
        return !paired&&played&&disconnected>=0&&now-disconnected<GRACE_MS;
    }
    boolean waiting(long now){return !paired&&!recovering(now);}
}
