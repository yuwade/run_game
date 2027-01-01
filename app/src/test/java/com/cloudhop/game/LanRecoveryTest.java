package com.cloudhop.game;

/** Deterministic transport checks. No Android, sleeping, or real network required. */
public final class LanRecoveryTest {
    private static void check(boolean ok,String event) {
        if(!ok)throw new AssertionError(event);
    }

    public static void main(String[] args) {
        LanRecovery link=new LanRecovery();
        long t=10000;
        check(link.receive(t,20,false),"initial discovery");
        check(link.ping(t,false)&&!link.ping(t+20,false)&&link.ping(t+120,false),"rapid handshake");
        check(!link.expired(t+1249,false)&&link.expired(t+1250,false),"unanswered join");
        link.reset();
        check(link.receive(t,1,false)&&link.receive(t+10,2,true),"fresh session");
        check(link.ping(t+10,true)&&!link.ping(t+280,true)&&link.ping(t+310,true),"steady heartbeat");
        check(!link.receive(t+700,2,true)&&!link.receive(t+700,1,true),"old heartbeat/data");
        check(!link.quiet(t+709)&&link.quiet(t+710),"heartbeat grace");
        check(link.ping(t+720,true)&&link.ping(t+840,true),"accelerated probes");

        for(int gap:new int[]{400,750,1999,2000,2043,2977,3300,4999}){
            link.reset();
            check(link.receive(t,1,false),"paired");
            check(!link.expired(t+gap,true),"keep session during "+gap+"ms silence");
            check(link.receive(t+gap,10,true),"peer recovered");
            check(!link.acceptData(t+gap),"queued first sample suppressed");
            check(link.ping(t+gap,true),"immediate keepalive on wake");
            check(link.receive(t+gap+10,11,true)&&!link.acceptData(t+gap+10),"stale burst");
            check(link.receive(t+gap+75,13,true)&&link.acceptData(t+gap+75),"fresh sample");
            check(!link.receive(t+gap+240,12,true),"no delayed replay");
            t+=gap+75;
            check(link.expired(t+5000,true),"true timeout");
        }

        check(!link.rebind(true,true,t+350),"healthy route despite transient OS report");
        check(!link.rebind(true,true,t+1000),"first missing route");
        check(!link.rebind(false,true,t+1450),"route restored");
        check(!link.rebind(true,true,t+1700),"first changed route");
        check(link.receive(t+1710,14,true),"traffic on original network");
        check(!link.rebind(true,true,t+2550),"traffic invalidates suspicion");
        check(link.rebind(true,true,t+3000),"confirmed route loss");
        check(link.rebind(true,false,t+3000),"unpaired route switches immediately");
        link.reset();
        check(link.receive(t,1,false)&&link.acceptData(t),"new peer may restart sequence");
        check(LanRecovery.fresh("b","b",t,t-120),"recent queue");
        check(!LanRecovery.fresh("b","a",t,t-1)&&!LanRecovery.fresh(null,"a",t,t-1),"old peer");
        check(!LanRecovery.fresh("b","b",t,t-201)&&!LanRecovery.fresh("b","b",t,t+5),"stale time");
        System.out.println("LAN recovery passed: brief gaps, fresh samples, queue expiry, route changes and timeout");
    }
}
