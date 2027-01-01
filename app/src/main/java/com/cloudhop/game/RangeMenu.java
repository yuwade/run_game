package com.cloudhop.game;

/** Camera-relative distances. Only completed calibrations are committed. */
final class RangeMenu {
    enum Page { CLOSED, CHOOSE, PREVIEW, COUNT, LEFT, RIGHT, DONE }
    static final int SMALL=0, NORMAL=1, LARGE=2, CUSTOM=3;
    static final int FRONT=0, REAR=1, WIDE=2;
    static final String[] NAMES={"小范围","标准范围","大范围","自定义"};
    private static final DriveRange[] PRESETS={DriveRange.SMALL,DriveRange.NORMAL,DriveRange.LARGE};
    private final DriveRange[] custom=new DriveRange[3];
    private final DriveRange.Calibration capture=new DriveRange.Calibration();
    int mode=LARGE, lens=FRONT;
    boolean objects=true;
    Page page=Page.CLOSED;
    private long begin;
    int count;
    float center=-1;

    void restore(int mode,int lens){
        this.mode=mode>=0&&mode<=CUSTOM?mode:LARGE;
        this.lens=lens>=FRONT&&lens<=WIDE?lens:FRONT;
    }
    void restorePoints(int lens,float left,float right){
        custom[lens]=DriveRange.custom(left,right);
    }
    boolean visible(){return page!=Page.CLOSED;}
    boolean camera(){return visible()&&page!=Page.CHOOSE;}
    int selected(){return mode==CUSTOM&&saved()==null?LARGE:mode;}
    DriveRange saved(){return custom[lens];}
    DriveRange active(){int m=selected();return m==CUSTOM?saved():PRESETS[m];}
    static int percent(float value){return Math.round(value*100);}
    static int span(DriveRange r){return percent(r.right-r.left);}
    String label(){return NAMES[selected()]+" "+span(active())+"%";}
    float progress(){return capture.progress();}
    float left(){return capture.left();}
    DriveRange result(){return capture.result();}
    void choose(){
        page=Page.CHOOSE;
        capture.reset();
        center=-1;
    }
    void preview(){
        page=Page.PREVIEW;
        capture.reset();
        center=-1;
    }
    void lens(int next){
        if(lens==next)return;
        lens=next;
        if(camera())preview();
    }
    void begin(long now){
        if(!camera())return;
        preview();
        page=Page.COUNT;
        count=4;
        begin=now+4000;
    }
    void advance(long now){
        if(page!=Page.COUNT)return;
        count=(int)Math.max(0,(begin-now+999)/1000);
        if(count==0)page=Page.LEFT;
    }
    void sample(float x,long time){
        if(!camera())return;
        center=x;
        if(page!=Page.LEFT&&page!=Page.RIGHT||time<begin)return;
        capture.sample(x,time);
        if(capture.step()==1)page=Page.RIGHT;
        if(capture.step()==2)page=Page.DONE;
    }
    void interrupted(){
        center=-1;
        if(camera()&&page!=Page.DONE)preview();
    }
    void close(){choose();page=Page.CLOSED;}
    boolean select(int preset){
        if(preset<SMALL||preset>CUSTOM)return false;
        if(preset==CUSTOM){
            if(page==Page.DONE&&result()!=null)custom[lens]=result();
            else if(page!=Page.CHOOSE||saved()==null)return false;
        }
        mode=preset;
        close();
        return true;
    }
}
