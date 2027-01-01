package com.cloudhop.game;

/** The displayed number and its cue advance together on playable frames. */
final class Countdown {
    enum Cue { NONE, COUNT, START }
    private int remainingMs, digit;

    void begin(int seconds) {
        remainingMs=seconds*1000;
        digit=0;
    }

    void cancel() {
        remainingMs=digit=0;
    }

    int digit(){return digit;}

    Cue frame(float dt) {
        if(remainingMs==0)return Cue.NONE;
        // Begin on the first visible frame. The preceding frame may have
        // belonged to a lobby, or the window may still have been starting.
        if(digit>0)remainingMs=Math.max(0,remainingMs-Math.round(dt*1000));
        int next=(remainingMs+999)/1000;
        if(next==digit)return Cue.NONE;
        digit=next;
        return digit==0?Cue.START:Cue.COUNT;
    }
}
