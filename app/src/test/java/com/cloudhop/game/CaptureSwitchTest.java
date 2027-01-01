package com.cloudhop.game;

public final class CaptureSwitchTest {
    private static void check(boolean condition){
        if(!condition)throw new AssertionError();
    }
    public static void main(String[] args){
        final String tv="192.168.0.8",other="192.168.0.9";
        CaptureSwitch c=new CaptureSwitch();
        check(!c.runner(tv,"MODE CLASSIC AUTO 1",0));
        check(!c.runner("","MENU",1));
        check(!c.runner(tv,"MENU",2));
        check(!c.runner(tv,"BAD",50));
        check(!c.current(false,tv,110));
        check(c.runner(tv,"MENU",142));
        check(c.current(false,tv,142)&&!c.current(true,tv,150));
        check(!c.race(other,1,"WAIT",155)&&!c.race(other,1,"WAIT",300));
        check(!c.race(tv,1,"WAIT",310)&&!c.race(tv,1,"WAIT",450));
        check(c.runner(tv,"TASK JUMP",460));
        check(!c.racing()&&!c.race(tv,0,"RUN",470)&&!c.race(tv,2,"LOGIN",500));
        c.disconnected(false);
        check(!c.current(false,tv,501));
        check(c.race(tv,1,"LOST",600));
        check(c.racing()&&c.current(true,tv,601)&&!c.current(true,other,601));
        check(!c.runner(tv,"MENU",602)&&!c.runner(tv,"WAIT",742));
        check(c.race(tv,1,"COUNT",747));
        check(!c.runner(tv,"WAIT",900));
        check(c.runner(tv,"WAIT",1120)); // missed disconnect, old channel went silent
        check(!c.racing()&&!c.current(true,tv,1120));
        check(!c.current(false,tv,1820));
        check(!c.runner(tv,"STEP",1850)&&c.runner(tv,"STEP",1990));
        c.disconnected(false);
        check(!c.expire(9900)&&!c.runner(other,"MENU",9910));
        check(c.expire(9990)&&c.host().isEmpty());
        check(!c.race(other,5,"LOST",9991)&&c.race(other,5,"LOST",10121));
        c.disconnected(true);
        check(c.racing()&&!c.current(true,other,10123));
        check(!c.race(other,5,"RUN",10125)&&c.race(other,5,"RUN",10255));
        check(!c.current(true,other,10905));
        c.reset(); // manual pairing or leaving capture
        check(!c.current(true,other,10906));
        check(!c.runner(tv,"WAIT",10907)&&c.runner(tv,"AUTO_COUNT",11047));
        for(int i=0;i<20;i++){
            boolean race=i%2==0;
            long t=12000+400*i;
            c.disconnected(!race);
            check(!(race?c.race(tv,1,"LOST",t):c.runner(tv,"MENU",t)));
            check(race?c.race(tv,1,"WAIT",t+140):c.runner(tv,"MENU",t+140));
            check(c.current(race,tv,t+141)&&!c.current(!race,tv,t+141));
        }
        System.out.println("CaptureSwitch tests passed");
    }
}
