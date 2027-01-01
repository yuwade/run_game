package com.cloudhop.game;

public final class WideLensTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        WideLens.Choices hera=new WideLens.Choices(5.52f,8.192f);
        hera.range("0",1,8);
        hera.separate("2",null,1.68f,3.65568f);
        hera.separate("3",null,2.13f,2.8f);
        hera.range("5",.65f,10);
        hera.range("6",.65f,10);
        WideLens[] picks=hera.ranked();
        check(picks.length==3&&picks[0].id.equals("5")&&picks[0].label.equals("0.65×"));
        check(picks[1].id.equals("6")&&!picks[2].zoom&&picks[2].label.equals("≈0.68×"));
        WideLens.Choices modern=new WideLens.Choices(4.2f,7.1f);
        modern.range("logical",.4f,10);
        modern.range("second",.6f,10);
        modern.separate("logical","wide",2.1f,7.1f);
        picks=modern.ranked();
        check(picks[0].ratio==.5f&&picks[0].zoom&&"0.5×".equals(picks[0].label));
        check(picks[1].physicalId.equals("wide")&&picks[1].ratio==.5f);
        check(picks[2].label.equals("0.6×"));
        WideLens.Choices single=new WideLens.Choices(0,0);
        single.range("0",1,8);
        single.range("bad",Float.NaN,8);
        single.range("bad",0,8);
        single.range("bad",.5f,.85f);
        single.separate("1",null,1.7f,3.6f);
        check(single.ranked().length==0);
        single.range("rear",.5f,9);
        check(single.ranked()[0].label.equals("0.5×"));
        System.out.println("Rear lens selection passed: 0.5x, Hera 0.65x, separate lens, macro and unavailable");
    }
}
