package com.cloudhop.game;

/** Pure tests for ordinary preview ranges and concurrent stream limits. */
public final class PreviewRateTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        check(PreviewRate.limit(16_683_333,16_666_667)==60);
        check(PreviewRate.limit(16_666_667,33_366_667)==30);
        check(PreviewRate.limit(40_000_000,16_666_667)==25);
        check(PreviewRate.limit(0,16_666_667)==30);
        check(PreviewRate.limit(0,40_000_000)==25);
        check(PreviewRate.limit(-1,0)==30);
        check(PreviewRate.limit(8_333_333,8_333_333)==60);
        for(int u:new int[]{1,1000}){
            int[] low={15*u,30*u,30*u,120*u,60*u,5*u,10*u};
            int[] high={30*u,60*u,30*u,120*u,60*u,24*u,30*u};
            check(PreviewRate.pick(low,high,u,60)==4);
            check(PreviewRate.pick(low,high,u,120)==4);
            check(PreviewRate.pick(low,high,u,59)==2);
            check(PreviewRate.pick(low,high,u,30)==2);
            check(PreviewRate.pick(low,high,u,25)==5);
            check(PreviewRate.pick(low,high,u,15)==-1);
            high[4]=0;
            check(PreviewRate.pick(low,high,u,60)==1);
            check(PreviewRate.pick(new int[]{0,-1,31*u},new int[]{0,60*u,30*u},u,60)==-1);
            check(PreviewRate.pick(null,high,u,30)==-1);
            check(PreviewRate.pick(low,new int[0],u,30)==-1);
        }
        check(PreviewRate.pick(new int[]{29970},new int[]{59940},1000,60)==0);
        check(PreviewRate.pick(new int[]{15},new int[]{30},0,60)==-1);
        check(PreviewRate.pick(new int[]{15},new int[]{30},1,0)==-1);
        System.out.println("Camera1/2 preview FPS ranges, normal-session limits and fallback passed");
    }
}
