package com.cloudhop.game;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

/** Equipment anchored to the head in each original, unscaled sprite crop. */
final class DiveGear extends TrackWorld.Outfit {
    private static final int INK=0xff103953, DEEP=0xff08668b, AQUA=0xff20d9e8,
            GOLD=0xffffce27, HONEY=0xffcf601c, LIGHT=0xfffff6af, WHITE=0xffffffff;
    // Width, height and the two strap anchor points' midpoint in ForwardTrack.FRAMES.
    private static final int[] W={323,316,315,317,346,357,325,314};
    private static final int[] H={428,425,424,425,383,309,400,420};
    private static final int[] HX={194,189,189,189,198,193,188,190};
    private static final int[] HY={151,155,157,156,139,143,159,149};
    private final Art a;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path visor=new Path(), shell=new Path(), shine=new Path(), glint=new Path(), tube=new Path();
    private final Path side=new Path(), band=strap(100,10), jump=strap(77,8), tuck=strap(91,-19);
    private final Shader glass=new LinearGradient(0,-31,0,32,
            new int[]{0x981ebcec,0x39aeffff,0x1000b9fb,0x1802e3ff,0x9c21d7f3},
            new float[]{0,.2f,.45f,.73f,1},Shader.TileMode.CLAMP);
    private final Shader rim=new LinearGradient(0,-37,0,37,
            new int[]{LIGHT,0xffffe442,0xffffb215,0xffffdf37,0xffff9321},
            new float[]{0,.18f,.52f,.76f,1},Shader.TileMode.CLAMP);

    DiveGear(Art art){
        a=art;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        // A continuous pane, with a shallower far cheek and an arch over the nose.
        visor.moveTo(82,30);
        visor.cubicTo(99,30,110,18,110,-2);
        visor.cubicTo(110,-23,102,-32,81,-32);
        visor.cubicTo(65,-32,55,-30,40,-30);
        visor.cubicTo(24,-30,14,-33,-4,-33);
        visor.cubicTo(-26,-33,-37,-24,-37,0);
        visor.cubicTo(-37,23,-23,34,4,34);
        visor.cubicTo(19,34,26,29,31,24);
        // Leave the thick shell off the narrow gap between eye and muzzle.
        shell.set(visor);
        visor.cubicTo(38,17,42,8,52,8);
        visor.cubicTo(65,8,69,30,82,30);
        visor.close();
        shine.moveTo(-28,-9);
        shine.quadTo(-26,-22,-16,-23);
        shine.quadTo(-24,-17,-26,-7);
        shine.quadTo(-29,-4,-28,-9);
        shine.close();
        shine.moveTo(46,-22);
        shine.lineTo(55,-23);
        shine.lineTo(41,-3);
        shine.lineTo(35,-2);
        shine.close();
        glint.moveTo(-34,-16);
        glint.quadTo(-27,-36,-2,-35);
        glint.moveTo(59,-33);
        glint.quadTo(73,-35,87,-34);
        side.moveTo(-87,2);
        side.quadTo(-68,-1,-36,2);
        tube.moveTo(0,0);
        tube.lineTo(34,0);
        tube.cubicTo(58,0,58,-19,58,-37);
        tube.lineTo(58,-106);
        tube.cubicTo(58,-125,70,-122,70,-140);
    }

    private static Path strap(float half,float bow){
        Path path=new Path();
        path.moveTo(-half,0);
        path.cubicTo(-half*.58f,bow*1.333f,half*.58f,bow*1.333f,half,0);
        return path;
    }

    private void stroke(Path path,float size,int color){
        p.setStyle(Paint.Style.STROKE);
        p.setColor(color);
        p.setStrokeWidth(size);
        a.c.drawPath(path,p);
    }

    private void strap(Path path){
        Canvas c=a.c;
        c.save();
        c.translate(0,3);
        stroke(path,29,0x71421921);
        c.translate(0,-3);
        stroke(path,28,INK);
        stroke(path,21,DEEP);
        c.translate(0,-2);
        stroke(path,15,AQUA);
        c.translate(0,-5);
        stroke(path,4,0xffa5fff4);
        c.restore();
    }

    private void clip(float x,float y){
        a.rect(x,y,21,33,7,INK);
        a.rect(x,y,15,27,5,HONEY);
        a.rect(x,y-2,15,23,5,GOLD);
        a.rect(x,y-10,10,4,2,LIGHT);
        a.oval(x,y+1,4,4,DEEP);
        a.oval(x-1,y,2,2,0xffa5fff4);
    }

    private void snorkel(){
        Canvas c=a.c;
        c.save();
        stroke(tube,24,INK);
        stroke(tube,17,HONEY);
        c.translate(-1,-1);
        stroke(tube,14,GOLD);
        c.translate(-3,-2);
        stroke(tube,4,LIGHT);
        c.restore();
        // Flexible hose, sleeve and the rolled lip of the open inlet.
        for(int i=0;i<3;i++){
            float x=16+8*i;
            a.rect(x,0,9,26,4,INK);
            a.rect(x,-2,5,18,2,AQUA);
        }
        a.rect(58,-94,26,21,6,INK);
        a.rect(58,-94,20,15,4,DEEP);
        a.rect(58,-96,20,9,3,AQUA);
        a.rect(54,-96,5,9,2,0xffaefffa);
        a.rect(70,-139,32,21,7,INK);
        a.rect(70,-139,26,14,4,0xffff6438);
        a.rect(65,-139,6,11,3,0xffffb666);
        a.oval(70,-147,16,6,INK);
        a.oval(70,-147,13,4,LIGHT);
        a.oval(70,-147,10,2.8f,DEEP);
        for(int i=0;i<3;i++){
            float t=(a.time*.53f+i/3f)%1;
            float x=70+10*Art.sin(6*t+2*i)*t,y=-156-80*t;
            float r=(i==1?11:7)*(.65f+.55f*t);
            int alpha=(int)(255*Math.min(1,Math.min(t*8,(1-t)*4)));
            a.oval(x,y,r,r,((alpha/4)<<24)|0x58eaff);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2);
            p.setColor((alpha<<24)|0xbdffff);
            c.drawCircle(x,y,r,p);
            a.oval(x-r*.33f,y-r*.38f,r*.29f,r*.23f,(alpha<<24)|0xffffff);
        }
    }

    void front(float x,float feet,float width,float height){
        Canvas c=a.c;
        c.save();
        c.translate(x-width*.5f,feet-height);
        c.scale(width/379,height/430);
        c.save();
        c.translate(91,194);
        c.scale(-1,1.1f);
        snorkel();
        c.restore();
        // Eye centres in fox.png are (1548,611) and (1627,590).
        c.translate(172,170);
        c.rotate(-15);
        strap(side);
        clip(-78,1);
        c.save();
        c.translate(0,4);
        stroke(shell,14,0x613f1926);
        c.restore();
        p.setStyle(Paint.Style.FILL);
        p.setColor(WHITE);
        p.setShader(glass);
        c.drawPath(visor,p);
        p.setShader(null);
        p.setColor(0xabedffff);
        c.drawPath(shine,p);
        stroke(visor,4.5f,INK);
        stroke(visor,2.1f,GOLD);
        stroke(shell,14,INK);
        stroke(shell,9,HONEY);
        c.translate(0,-1.2f);
        p.setShader(rim);
        stroke(shell,7,WHITE);
        p.setShader(null);
        stroke(glint,2.6f,0xffffffdc);
        a.oval(-28,0,2.2f,2.6f,0xdeffffff);
        a.oval(99,-16,2.3f,3.5f,0xe6ffffff);
        c.restore();
    }

    void back(int frame,float x,float feet,float width,float height){
        Canvas c=a.c;
        c.save();
        c.translate(x-width*.5f,feet-height);
        c.scale(width/W[frame],height/H[frame]);
        c.translate(HX[frame],HY[frame]);
        boolean armsUp=frame==4,low=frame==5;
        float end=armsUp?75:low?88:92;
        c.save();
        c.translate(end,armsUp?-13:0);
        if(armsUp)c.scale(1.22f,.9f);
        if(low)c.scale(1,.89f);
        snorkel();
        c.restore();
        // The jumping paws reach the cheeks. In a crouch the scarf rises
        // into the middle of the head, so the strap bows the opposite way.
        strap(armsUp?jump:low?tuck:band);
        float side=armsUp?63:low?79:84;
        clip(-side,low?-5:2);
        clip(side,low?-5:2);
        float mid=armsUp?8:low?-19:10;
        a.oval(0,mid+2,23,22,INK);
        a.oval(0,mid,20,19,HONEY);
        a.oval(0,mid-2,20,18,GOLD);
        a.oval(0,mid-2,14,13,DEEP);
        a.oval(0,mid-4,12,10,0xff13bcdd);
        a.sparkle(0,mid-2,12,WHITE);
        a.oval(-10,mid-15,4,2,LIGHT);
        c.restore();
    }
}
