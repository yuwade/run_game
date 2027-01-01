package com.cloudhop.game;

import com.cloudhop.game.Runner.Mode;

/** Optional CH1 metadata. Legacy task and pose packets keep their original format. */
final class RunnerModeInfo {
    static final String REQUEST="MODE?";
    private static final String MENU="MODE MENU";
    final Mode mode;
    final boolean automatic,autoPass;

    private RunnerModeInfo(Mode mode,boolean automatic,boolean autoPass){
        this.mode=mode;
        this.automatic=automatic;
        this.autoPass=autoPass;
    }

    static RunnerModeInfo parse(String value){
        if(value==null||value.length()>32||!value.startsWith("MODE "))return null;
        if(MENU.equals(value))return new RunnerModeInfo(null,false,false);
        String[] fields=value.split(" ",-1);
        if(fields.length!=4)return null;
        Mode mode;
        switch(fields[1]){
            case "CHALLENGE":mode=Mode.CHALLENGE;break;
            case "UNTIMED":mode=Mode.UNTIMED;break;
            case "CLASSIC":mode=Mode.CLASSIC;break;
            default:return null;
        }
        boolean automatic="AUTO".equals(fields[2]),pass="1".equals(fields[3]);
        if(!automatic&&!"STEPS".equals(fields[2]))return null;
        if(!pass&&!"0".equals(fields[3]))return null;
        if(pass&&mode==Mode.CHALLENGE)return null;
        return new RunnerModeInfo(mode,automatic,pass);
    }

    String label(){
        if(mode==null)return "等待选择模式";
        return mode.label+(automatic?" · 自动前行":" · 走跑前行")+(autoPass?" · 自动过障":"");
    }

    /** The subscription belongs to one peer session. A lost packet repairs
     * itself on the next periodic report, independently of the game clock. */
    static final class Reporter {
        private boolean subscribed;
        private long next;
        void reset(){subscribed=false;next=0;}
        void changed(){next=0;}
        boolean request(String value){
            if(!REQUEST.equals(value))return false;
            subscribed=true;
            next=0;
            return true;
        }
        String poll(long now,Mode mode,boolean automatic,boolean autoPass){
            if(!subscribed||now<next)return null;
            next=now+400;
            if(mode==null)return MENU;
            return "MODE "+mode.name()+(automatic?" AUTO ":" STEPS ")+(mode!=Mode.CHALLENGE&&autoPass?"1":"0");
        }
    }
}
