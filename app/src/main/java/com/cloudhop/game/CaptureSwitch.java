package com.cloudhop.game;

/** Only confirmed, recent game states select the capture pipeline. Handshakes,
 * optional mode descriptions and acknowledgements never trigger a switch. */
final class CaptureSwitch {
    private static final int CONFIRM_MS=480, HANDOFF_MS=360;
    private final long[] last={-1,-1};
    private final String[] candidate={"",""};
    private String host="";
    private long seen=-1;
    private boolean racing,confirmed;

    boolean racing(){return racing;}
    String host(){return host;}

    void disconnected(boolean race){
        int i=race?1:0;
        last[i]=-1;
        candidate[i]="";
        if(race==racing)confirmed=false;
    }

    void reset(){
        disconnected(false);
        disconnected(true);
        host="";
        seen=-1;
    }

    // A brief network loss preserves the lens and selected game. Allow a
    // replacement host after the same grace period as the race itself.
    boolean expire(long now){
        if(host.isEmpty()||now-seen<RaceStream.GRACE_MS)return false;
        reset();
        return true;
    }

    boolean runner(String address,String state,long now){
        return state!=null&&!Guidance.gameSignal(state).isEmpty()&&sample(false,address,now);
    }

    boolean race(String address,int level,String stage,long now){
        if(level<1||stage==null)return false;
        switch(stage){
            case "WAIT":case "COUNT":case "RUN":case "LOST":case "PAUSE":case "HIT":case "WIN":
                return sample(true,address,now);
            default:return false;
        }
    }

    private boolean sample(boolean race,String address,long now){
        if(address==null||address.isEmpty()||!host.isEmpty()&&!host.equals(address))return false;
        int i=race?1:0;
        long prior=last[i];
        if(prior>=now)return false;
        boolean repeated=prior>=0&&now-prior<=CONFIRM_MS&&address.equals(candidate[i]);
        last[i]=now;
        candidate[i]=address;
        if(!repeated){
            if(racing==race)confirmed=false;
            return false;
        }
        if(racing!=race&&confirmed&&now-last[1-i]<HANDOFF_MS)return false;
        if(racing!=race)disconnected(racing);
        racing=race;
        confirmed=true;
        host=address;
        seen=now;
        return true;
    }

    boolean current(boolean race,String address,long now){
        return confirmed&&race==racing&&host.equals(address)&&now>=seen
                &&now-seen<(race?RaceStream.STATUS_MS:700);
    }
}
