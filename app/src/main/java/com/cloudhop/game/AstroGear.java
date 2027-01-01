package com.cloudhop.game;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** Clear bubble helmet with enamel radio pods. Anchors use the original atlas pixels. */
final class AstroGear extends TrackWorld.Outfit {
    private static final int INK=0xff172b5d, BLUE=0xff1278bd, ICE=0xff9dfcff,
            WHITE=0xfffaffff, GOLD=0xffffce32;
    private static final int[] W={323,316,315,317,346,357,325,314};
    private static final int[] H={428,425,424,425,383,309,400,420};
    private static final int[] CX={194,189,189,189,198,193,188,190};
    private static final int[] CY={90,94,96,97,77,44,101,91};
    private final Art a;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path dome=new Path(),collar=new Path(),reflection=new Path(),star=new Path();
    private final Path jump=new Path(),impact=new Path();
    private final Shader glass=new RadialGradient(0,0,146,
            new int[]{0x00e5ffff,0x037ce4ff,0x1446b6ff,0x5379eaff,0xb4b9faff},
            new float[]{0,.63f,.80f,.945f,1},Shader.TileMode.CLAMP);
    private final Shader rim=new LinearGradient(-60,-140,56,120,
            new int[]{WHITE,ICE,0xff5ec4fc,0xffd6d5ff,0xff61e6ff},
            null,Shader.TileMode.CLAMP);
    private final Shader shell=new LinearGradient(-9,-28,12,29,
            new int[]{WHITE,0xffdaf6ff,0xff86b4f9,0xff5873c8},
            new float[]{0,.50f,.86f,1},Shader.TileMode.CLAMP);

    AstroGear(Art art){
        a=art;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        // The spherical top clears both ears. The flattened lip rests just above the scarf.
        dome.moveTo(-146,0);
        dome.cubicTo(-146,-81,-81,-146,0,-146);
        dome.cubicTo(81,-146,146,-81,146,0);
        dome.cubicTo(146,61,120,96,70,108);
        dome.cubicTo(30,121,-30,121,-70,108);
        dome.cubicTo(-120,96,-146,61,-146,0);
        dome.close();
        collar.moveTo(-70,108);
        collar.cubicTo(-30,121,30,121,70,108);
        reflection.moveTo(-72,-116);
        reflection.cubicTo(-43,-137,5,-143,38,-130);
        reflection.cubicTo(48,-124,26,-124,10,-124);
        reflection.cubicTo(-34,-123,-58,-104,-71,-106);
        reflection.quadTo(-80,-110,-72,-116);
        reflection.close();
        for(int i=0;i<10;i++){
            double angle=i*Math.PI/5;
            float radius=i%2==0?13:6.5f;
            float x=radius*(float)Math.sin(angle),y=-radius*(float)Math.cos(angle);
            if(i==0)star.moveTo(x,y);else star.lineTo(x,y);
        }
        star.close();
        // These two poses put the paws in front of the helmet. Clip the glass
        // against their silhouettes, in crop pixels relative to the head centre.
        jump.moveTo(-200,-200);
        jump.lineTo(200,-200);
        jump.lineTo(200,54);
        jump.lineTo(110,54);
        jump.quadTo(97,52,86,65);
        jump.lineTo(51,119);
        jump.lineTo(-32,119);
        jump.lineTo(-77,63);
        jump.quadTo(-87,51,-109,54);
        jump.lineTo(-200,54);
        jump.close();
        impact.moveTo(-200,-200);
        impact.lineTo(200,-200);
        impact.lineTo(200,85);
        impact.lineTo(101,85);
        impact.lineTo(52,126);
        impact.lineTo(-56,126);
        impact.lineTo(-89,87);
        impact.lineTo(-200,87);
        impact.close();
    }

    private void stroke(Path path,float width,int color){
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(color);
        a.c.drawPath(path,p);
    }

    private void visor(){
        Canvas c=a.c;
        p.setStyle(Paint.Style.FILL);
        p.setColor(WHITE);
        p.setShader(glass);
        c.drawPath(dome,p);
        p.setShader(null);
        stroke(dome,9,0xc1113567);
        p.setShader(rim);
        stroke(dome,5.5f,WHITE);
        p.setShader(null);
        // Keep broad highlights in the empty space between the ear tips.
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xa8e3ffff);
        c.drawPath(reflection,p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(6);
        p.setColor(WHITE);
        c.drawArc(-136,-136,136,136,244,20,false,p);
        p.setColor(0xc5c8faff);
        c.drawArc(-134,-134,134,134,189,17,false,p);
        p.setColor(0x99efffff);
        p.setStrokeWidth(3);
        c.drawArc(-136,-136,136,136,329,21,false,p);
        a.oval(52,-123,6,3.5f,0xdbefffff);
        a.oval(-133,-9,3.5f,5,0xcfefffff);
        a.sparkle(-54,-122,8+2*Art.sin(a.time*2.5f),WHITE);
        stroke(collar,14,INK);
        stroke(collar,9,0xff8abadf);
        c.save();
        c.translate(0,-2);
        stroke(collar,5,WHITE);
        c.restore();
        a.rect(0,117,34,16,6,INK);
        a.rect(0,116,27,10,4,BLUE);
        a.rect(0,115,19,4,2,ICE);
    }

    private void radio(int side,float x,float y,float aspect,boolean beacon){
        Canvas c=a.c;
        c.save();
        c.translate(x,y);
        if(beacon){
            float tip=19*side;
            a.line(6*side,-20,tip,-65,9,INK);
            a.line(6*side,-20,tip,-65,4,WHITE);
            a.oval(tip,-66,15,15,0x3dfff3a3);
            a.oval(tip,-66,10,10,INK);
            a.oval(tip,-66,7,7,0xffff8d19);
            a.oval(tip,-68,5,5,GOLD);
            a.oval(tip-2,-69,2.5f,2.5f,WHITE);
        }
        c.scale(aspect,1);
        a.rect(-7*side,2,53,62,19,INK);
        a.rect(-7*side,0,46,54,16,BLUE);
        a.rect(-7*side,-2,44,40,11,0xff57deff);
        a.oval(0,0,30,34,INK);
        p.setStyle(Paint.Style.FILL);
        p.setColor(WHITE);
        p.setShader(shell);
        c.drawOval(-26,-30,26,30,p);
        p.setShader(null);
        a.oval(3*side,-1,19,21,INK);
        a.oval(3*side,-2,16,18,0xff13daff);
        a.oval(3*side,-1,14,15,BLUE);
        c.translate(3*side,-2);
        stroke(star,3,0xffac621a);
        p.setStyle(Paint.Style.FILL);
        p.setColor(GOLD);
        c.drawPath(star,p);
        a.oval(-3,-4,3,2,0xfffff8ae);
        a.line(-6,-23,3,-24,3,WHITE);
        c.restore();
    }

    @Override void front(float x,float base,float width,float height){
        Canvas c=a.c;
        c.save();
        c.translate(x-width*.5f,base-height);
        c.scale(width/379,height/430);
        c.translate(172,170);
        c.rotate(-15);
        c.translate(2,-43);
        // The far earpiece is seen almost edge-on through the bubble.
        radio(1,143,19,.51f,false);
        visor();
        radio(-1,-132,22,.94f,true);
        c.restore();
    }

    @Override void back(int frame,float x,float base,float width,float height){
        Canvas c=a.c;
        c.save();
        c.translate(x-width*.5f,base-height);
        c.scale(width/W[frame],height/H[frame]);
        c.translate(CX[frame],CY[frame]);
        if(frame==4)c.clipPath(jump);
        if(frame==6)c.clipPath(impact);
        c.scale(.96f,frame==5?.88f:frame==6?.97f:.94f);
        visor();
        float y=frame==4?10:frame==5?42:26;
        radio(-1,-136,y,.78f,false);
        radio(1,136,y,.78f,true);
        c.restore();
    }
}
