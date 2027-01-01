package com.cloudhop.game;

import com.cloudhop.game.Runner.Mode;

public final class RunnerModeInfoTest {
    private static void check(boolean ok,String event){
        if(!ok)throw new AssertionError(event);
    }
    private static void assertMenu(String value){
        RunnerModeInfo menu=RunnerModeInfo.parse(value);
        check(menu!=null&&menu.mode==null&&!menu.automatic&&!menu.autoPass&&"等待选择模式".equals(menu.label()),
                "stale settings on menu");
    }
    public static void main(String[] args){
        RunnerModeInfo.Reporter reporter=new RunnerModeInfo.Reporter();
        check(!reporter.request("P STAND 0 FRAME IDLE")&&!reporter.request("MODE? "),"legacy or bad request");
        reporter.changed();
        check(reporter.poll(1000,null,true,true)==null,"unsolicited status on old phone");
        check(reporter.request("MODE?"),"request");
        assertMenu(reporter.poll(1000,null,true,true));
        check(reporter.poll(1399,null,false,false)==null,"flooding");
        assertMenu(reporter.poll(1400,null,false,false));
        check(reporter.request("MODE?"),"retry after lost response");
        assertMenu(reporter.poll(1401,null,false,false));
        for(Mode mode:Mode.values())for(int flags=0;flags<4;flags++){
            boolean automatic=(flags&1)!=0,assist=(flags&2)!=0;
            reporter.changed();
            String value=reporter.poll(1402,mode,automatic,assist);
            RunnerModeInfo info=RunnerModeInfo.parse(value);
            check(info!=null&&info.mode==mode&&info.automatic==automatic,"mode or movement: "+value);
            check(info.autoPass==(assist&&mode!=Mode.CHALLENGE),"auto-pass eligibility");
            check(info.label().startsWith(mode.label)&&info.label().contains(automatic?"自动前行":"走跑前行")
                    &&info.label().contains("自动过障")==info.autoPass,"label");
            check(reporter.poll(1403,mode,automatic,assist)==null,"duplicate update");
        }
        reporter.changed();
        assertMenu(reporter.poll(1410,null,true,true));
        reporter.reset();
        check(reporter.poll(7500,Mode.CLASSIC,true,false)==null,"old subscription on replacement peer");
        check(reporter.request(RunnerModeInfo.REQUEST)&&
                "MODE CLASSIC STEPS 1".equals(reporter.poll(7500,Mode.CLASSIC,false,true)),"mid-game join");
        for(String bad:new String[]{null,"","MODE?","MENU","WAIT","TASK DUCK","AUTO_COUNT","MODE MENU AUTO 0",
                "MODE RACE AUTO 0","MODE CHALLENGE AUTO 1","MODE CLASSIC STEPS","MODE  CLASSIC AUTO 0",
                "MODE CLASSIC AUTO 1 ","MODE CLASSIC AUTO 2","MODE CLASSIC AUTO 01","MODE UNTIMED RUN 0",
                "MODE CLASSIC AUTO 0 EXTRA","MODE CLASSIC AUTO 0\n","MODE classic AUTO 1","MODE MENU\n"}){
            check(RunnerModeInfo.parse(bad)==null,"accepted invalid metadata: "+bad);
        }
        System.out.println("Runner mode negotiation, timed refresh, menu, settings and legacy pairing passed");
    }
}
