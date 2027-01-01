package com.cloudhop.game;

import android.content.Context;
import android.graphics.*;
import java.io.IOException;
import java.io.InputStream;

/** Seaside circuit in 960 × 540 design coordinates. The road extends into the phone insets. */
final class RaceArt {
    static final int WHITE=0xffffffff,INK=0xff10304d,NAVY=0xff133c63,BLUE=0xff0077c5,
            AQUA=0xff4bf5e2,GOLD=0xffffda49,AMBER=0xffff9024,RED=0xffff5348;
    static final Rect CAR=new Rect(103,0,683,365),HERO=new Rect(885,0,1421,384),
            BALL=new Rect(240,372,565,734),BOOM=new Rect(890,385,1393,713),
            FLAT=new Rect(86,745,704,1015),CUP=new Rect(880,716,1418,1024);
    private static final Rect LOGO=new Rect(0,92,2172,685);
    private final Bitmap coast,atlas,title;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF dest=new RectF();
    private final Path path=new Path();
    private final Shader asphalt=new LinearGradient(0,320,0,454,
            new int[]{0xff405571,0xff60758d,0xff526682,0xff34445f},null,Shader.TileMode.CLAMP);
    Canvas c;
    float t,left,right;
    RaceArt(Context context){
        coast=load(context,"circuit");
        atlas=load(context,"pitcrew");
        title=load(context,"rush_title");
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.DEFAULT_BOLD);
    }
    private static Bitmap load(Context context,String name){
        try(InputStream in=context.getAssets().open(name+".webp")){
            return BitmapFactory.decodeStream(in);
        }catch(IOException e){throw new IllegalStateException(e);}
    }
    static float sin(float x){return (float)Math.sin(x);}
    static float cos(float x){return (float)Math.cos(x);}
    void rect(float x,float y,float w,float h,int col){
        p.setColor(col);
        c.drawRect(x,y,x+w,y+h,p);
    }
    void box(float x,float y,float w,float h,float r,int col){
        p.setColor(col);
        c.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    void oval(float x,float y,float w,float h,int col){
        p.setColor(col);
        c.drawOval(x-w,y-h,x+w,y+h,p);
    }
    void line(float x,float y,float a,float b,float stroke,int col){
        p.setColor(col);
        p.setStrokeWidth(stroke);
        c.drawLine(x,y,a,b,p);
    }
    void label(String text,float x,float y,float size,int col){
        p.setTextSize(size);
        p.setColor(col);
        c.drawText(text,x,y-size*.5f-p.ascent()*.85f,p);
    }
    void fit(String text,float x,float y,float size,float max,int col){
        p.setTextSize(size);
        float actual=p.measureText(text);
        label(text,x,y,actual>max?size*max/actual:size,col);
    }
    void title(float x,float y,float width){
        dest.set(x-width/2,y-width*.137f,x+width/2,y+width*.137f);
        p.setColor(WHITE);
        c.drawBitmap(title,LOGO,dest,p);
    }
    void sprite(Rect src,float x,float y,float w,float h){
        dest.set(x-w/2,y-h/2,x+w/2,y+h/2);
        p.setColor(WHITE);
        c.drawBitmap(atlas,src,dest,p);
    }
    void hero(float x,float y,float w){
        oval(x+6,y-5,w*.47f,w*.06f,0x6020354b);
        float h=w*.708f+sin(t*4)*1.8f;
        sprite(HERO,x,y-h/2,w,h);
    }

    void circuit(Canvas canvas,float time,float overX,float overY){
        c=canvas;t=time;left=-overX-2;right=962+overX;
        c.drawColor(INK);
        float w=right-left;
        dest.set(left,-overY-1,right,306);
        p.setColor(WHITE);
        c.drawBitmap(coast,null,dest,p);
        for(int i=0;i<30;i++){
            float x=left+w*(.272f+(i*123%397)*.001f),y=219+(i*13)%45;
            float r=Math.max(0,sin(4*t+14.8f*i));
            line(x-6*r,y,x+6*r,y,1.4f,0xc0ffffff);
            if(i%2==0)line(x,y-3*r,x,y+3*r,1.2f,0xc0ffffff);
        }
        // Double guard rail, enamel curbing, road grain and a bevel on the near edge.
        rect(left,302,w,13,0xff405875);
        rect(left,303,w,5,0xffd4f5fd);
        rect(left,309,w,2,0xff86a9c5);
        rect(left,314,w,158,0xff20334f);
        p.setShader(asphalt);
        rect(left,322,w,129,WHITE);
        p.setShader(null);
        for(int i=0;i<360;i++){
            float x=left+w*((i*349)%919)/919f;
            float y=331+(i*47%113);
            line(x,y,x+1+i%5,y,.9f,i%3==0?0x3cfffbef:0x20113146);
        }
        for(int i=(int)(left/40)-2;i*40<right;i++){
            float x=i*40;
            int stripe=(i&1)==0?0xfff24945:0xfffffcdf;
            rect(x,314,40.5f,7,stripe);
            rect(x,451,40.5f,13,stripe);
            if((i&3)==0){
                rect(x,340,70,3,0xc3f4ffff);
                rect(x,424,70,4,0xc3f4ffff);
                rect(x+2,466,32,3,0xffffb849);
            }
        }
        rect(left,326,w,2,0xffffc748);
        rect(left,444,w,3,0xffffc748);
        rect(left,451,w,2,0x66ffffff);
        rect(left,460,w,4,0x42032041);
        rect(left,472,w,70+overY,0xff153656);
        for(int i=(int)(left/40)-2;i*40<right;i++)
            line(i*40,544+overY,i*40+49,472,17,0x2b306191);
        rect(left,473,w,3,0xff315d83);
    }

    void finish(){
        for(int i=0;i<14;i++)for(int j=0;j<3;j++)
            rect(852+j*9,322+i*9,9.3f,9.3f,((i+j)&1)==0?0xfffaffef:0xff233048);
        box(849,330,34,4,2,0x6611223e);
        line(852,330,852,244,6,INK);
        line(851,330,851,244,2,WHITE);
        oval(852,243,5,5,GOLD);
        for(int i=0;i<7;i++)for(int j=0;j<4;j++){
            float rise=sin(5*t-i*.94f)*i*.57f;
            rect(854+i*8,247+rise+j*8,8.4f,8.3f,((i+j)&1)==0?WHITE:INK);
        }
    }

    void car(HammerRace race){
        float x=race.x,base=HammerRace.GROUND;
        boolean moving=Math.abs(race.speed)>4;
        oval(x+2,base,58,7,0x75112136);
        if(moving&&race.speed>0){
            for(int i=0;i<6;i++){
                float u=(t*3.9f+i*.167f)%1;
                float y=base-6-i%3*10;
                box(x-38-u*62,y,26*(1-u),2.8f,1.4f,i%2==0?GOLD:0xc4fffef5);
                oval(x-45-u*51,base-3-u*11,11*u,7*u,0x66f8fdfb);
            }
        }
        float bounce=sin(t*(moving?35:8))*(moving?1.5f:.55f);
        sprite(CAR,x,base-32.5f-bounce/2,104,65+bounce);
        if(moving){
            for(int j=0;j<2;j++){
                float wheel=x+(j==0?-22.6f:32),y=base-13;
                c.save();
                path.reset();
                path.addCircle(wheel,y,10.7f,Path.Direction.CW);
                c.clipPath(path);
                c.rotate(x*4.38f,wheel,y);
                sprite(CAR,x,base-32.5f-bounce/2,104,65+bounce);
                c.restore();
            }
        }
    }
    void impact(HammerRace.Hammer h){
        float x=h.spot;
        boolean danger=h.down||h.next<.56f;
        int color=danger?RED:h.next<1.1f?GOLD:AQUA;
        if(h.moving){
            box(h.center-h.travel-55,399,110+2*h.travel,3,1.5f,0x82ffffff);
        }
        oval(x,396,62,10,danger?0xb0ff473a:0x54061833);
        if(danger)rect(x-49,329,98,72,0x47ff6532);
        for(int s=-1;s<=1;s+=2){
            line(x+s*52,384,x+s*52,401,3,color);
            line(x+s*53,400,x+s*37,400,3,color);
        }
        box(x-46,407,92,32,11,0xff102844);
        int n=(int)Math.ceil(h.next*10);
        String txt=h.down?"危险":(n/10)+"."+n%10+" 秒";
        oval(x-31,423,5,5,color);
        label(txt,x+6,423,17,color);
        if(h.since>=0&&h.since<.44f){
            float f=h.since/.44f;
            for(int i=0;i<18;i++){
                float pos=x+(i%2==0?-1:1)*(29+f*(56+i%5*13));
                float y=396-4*f*(1-f)*(12+(i*13)%50);
                oval(pos,y,(1-f)*5,(1-f)*3,i%3==0?WHITE:GOLD);
            }
        }
    }
    void hammer(HammerRace.Hammer h,float crush){
        float x=h.x,y=h.y+crush*(349-h.y),a=h.pivotX,b=h.pivotY;
        if(h.moving){
            box(h.center-h.travel-16,b-8,2*h.travel+32,16,7,INK);
            box(h.center-h.travel-13,b-4,2*h.travel+26,6,3,0xffa8c2d6);
        }
        float length=(float)Math.hypot(x-a,y-b);
        c.save();
        c.translate(a,b);
        c.rotate((float)Math.toDegrees(Math.atan2(a-x,y-b)));
        rect(-10,1,20,length-42,0xff102342);
        rect(-7,1,14,length-42,0xff748ba2);
        rect(-5,1,5,length-42,0xffe1f5ff);
        float sleeve=Math.min(85,length-58);
        box(-14,0,28,sleeve,4,INK);
        box(-11,0,22,sleeve-4,4,0xff41658b);
        rect(-8,9,4,sleeve-14,0xff8caccb);
        for(int i=0;i<3;i++)rect(-11,sleeve-29+i*9,22,5,GOLD);
        oval(0,0,23,23,INK);
        oval(0,-1,20,20,0xffe68512);
        oval(0,-3,19,17,GOLD);
        oval(0,-1,12,12,NAVY);
        oval(0,-1,8,8,0xffb5d5e1);
        line(-4,3,4,-5,3,NAVY);
        c.translate(0,length);
        if(h.rotating){
            c.save();
            c.rotate(h.spin);
            for(int i=0;i<8;i++){
                c.rotate(45);
                box(-5,-52,10,11,3,0xff273b57);
                rect(-3,-51,6,3,GOLD);
            }
            c.restore();
        }
        sprite(BALL,0,-7,100,112);
        c.restore();
    }
    void confetti(float age){
        for(int i=0;i<105;i++){
            float x=(i*237%1043)-40+sin(age*5+i)*28;
            float y=(i*129%792)-812+age*(260+i%7*29);
            c.save();c.rotate(age*340+i*21,x,y);
            rect(x,y,5,10,i%4==0?GOLD:i%4==1?RED:i%4==2?AQUA:WHITE);
            c.restore();
        }
    }
}
