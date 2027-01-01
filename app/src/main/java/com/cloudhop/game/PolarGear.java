package com.cloudhop.game;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** A knitted cap fitted between the fox's ears, in the original sprite coordinates. */
final class PolarGear extends TrackWorld.Outfit {
    private static final int PLUM=0xff5c1736, BERRY=0xffa21542, IVORY=0xfffff4e1, WHITE=0xffffffff;
    private static final int[] W={323,316,315,317,346,357,325,314};
    private static final int[] H={428,425,424,425,383,309,400,420};
    private static final int[] CX={194,189,189,189,198,193,188,190};
    private static final int[] CY={141,145,147,146,121,108,149,139};

    private final Art a;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path cap=new Path(),seams=new Path(),flake=new Path(),wool=new Path();
    private final Cuff brow=new Cuff(-70,-30,-30,-84,48,-97,90,-69);
    private final Cuff run=new Cuff(-81,-15,-37,5,37,5,81,-15);
    private final Cuff jump=new Cuff(-70,-15,-33,5,33,5,70,-15);
    private final Cuff tuck=new Cuff(-75,15,-32,-5,32,-5,75,15);
    private final Shader yarn=new LinearGradient(-66,-38,68,-11,
            new int[]{0xffbd1745,0xffff625e,0xffed2847,0xffa10e3d},
            new float[]{0,.32f,.63f,1},Shader.TileMode.CLAMP);
    private final Shader fold=new LinearGradient(-91,0,95,0,
            new int[]{0xffad103c,0xfffa3948,0xffff6458,0xffea2543,0xffb00842},
            null,Shader.TileMode.CLAMP);
    private final Shader snow=new RadialGradient(-7,-10,35,
            new int[]{WHITE,IVORY,0xffd9ddf5,0xff9d9cd5},
            new float[]{0,.58f,.86f,1},Shader.TileMode.CLAMP);

    /** Space the knitted ribs by arc length so they follow the turn at the temples. */
    private static final class Cuff {
        final Path edge=new Path(),ribs=new Path();
        Cuff(float x,float y,float ax,float ay,float bx,float by,float endX,float endY){
            edge.moveTo(x,y);
            edge.cubicTo(ax,ay,bx,by,endX,endY);
            PathMeasure arc=new PathMeasure(edge,false);
            float[] pos=new float[2],tan=new float[2];
            float length=arc.getLength();
            int count=Math.round(length/10);
            for(int i=0;i<=count;i++){
                arc.getPosTan(length*i/count,pos,tan);
                float u=tan[0],v=tan[1];
                ribs.moveTo(pos[0]+10*v,pos[1]-10*u);
                ribs.quadTo(pos[0]-3*u,pos[1]-3*v,pos[0]-12*v,pos[1]+12*u);
            }
        }
    }

    PolarGear(Art art){
        a=art;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        cap.moveTo(-72,0);
        cap.cubicTo(-69,-42,-54,-76,-7,-76);
        cap.cubicTo(41,-76,63,-45,72,0);
        cap.close();
        for(int i=-3;i<=3;i++){
            seams.moveTo(-7+i*5,-72+Math.abs(i));
            seams.quadTo(-4+i*17,-62,i*20,-3);
        }
        for(int i=0;i<6;i++){
            double t=i*Math.PI/3;
            float u=(float)Math.sin(t),v=(float)Math.cos(t);
            flake.moveTo(0,0);
            flake.lineTo(18*u,18*v);
            flake.moveTo(13*u-5*v,13*v+5*u);
            flake.lineTo(8*u,8*v);
            flake.lineTo(13*u+5*v,13*v-5*u);
        }
        // Alternating tufts break the silhouette without a particle system.
        wool.moveTo(22,0);
        for(int i=0;i<10;i++){
            double t=(i+.5)*Math.PI/5,end=(i+1)*Math.PI/5;
            float r=i%2==0?31:29;
            wool.quadTo(r*(float)Math.cos(t),r*(float)Math.sin(t),
                    22*(float)Math.cos(end),22*(float)Math.sin(end));
        }
        wool.close();
    }

    private void stroke(Path path,float width,int color){
        p.setStyle(Paint.Style.STROKE);
        p.setColor(color);
        p.setStrokeWidth(width);
        a.c.drawPath(path,p);
    }

    private void fill(Path path,Shader shader){
        p.setStyle(Paint.Style.FILL);
        p.setColor(WHITE);
        p.setShader(shader);
        a.c.drawPath(path,p);
        p.setShader(null);
    }

    private void brim(Cuff cuff){
        Canvas c=a.c;
        c.save();
        c.translate(0,4);
        stroke(cuff.edge,43,0x58431125);
        c.translate(0,-4);
        stroke(cuff.edge,43,PLUM);
        stroke(cuff.edge,36,BERRY);
        c.translate(0,-2);
        p.setShader(fold);
        stroke(cuff.edge,31,WHITE);
        p.setShader(null);
        stroke(cuff.ribs,4,0x7f9a1339);
        c.translate(3,-1);
        stroke(cuff.ribs,3,0x8affad80);
        c.translate(-3,-10);
        stroke(cuff.edge,4,IVORY);
        c.restore();
    }

    private void hat(float sx,float sy,float motifX,float size,float sway){
        Canvas c=a.c;
        c.save();
        c.scale(sx,sy);
        stroke(cap,8,PLUM);
        fill(cap,yarn);
        stroke(seams,4,0x66930736);
        c.translate(3,-1);
        stroke(seams,3,0x6effaa87);
        c.restore();
        c.save();
        c.translate(motifX,-45*sy);
        c.scale(size,size);
        stroke(flake,6,0x759f1034);
        c.translate(0,-1);
        stroke(flake,4,IVORY);
        for(int d=-1;d<=1;d+=2){
            a.sparkle(28*d,0,5,IVORY);
            a.oval(23*d,-10,2,2,IVORY);
            a.oval(23*d,10,2,2,IVORY);
        }
        c.restore();
        c.save();
        c.translate(-7*sx+sway,-76*sy-12);
        c.rotate(2*sway);
        stroke(wool,6,PLUM);
        fill(wool,snow);
        a.oval(-12,-10,6,5,WHITE);
        a.oval(-3,-15,4,4,WHITE);
        a.sparkle(10,-4,6,WHITE);
        c.restore();
    }

    @Override void front(float x,float base,float width,float height){
        Canvas c=a.c;
        c.save();
        c.translate(x-width*.5f,base-height);
        c.scale(width/379,height/430);
        c.translate(172,170);
        c.rotate(-15);
        c.save();
        c.translate(12,-72);
        c.rotate(-8);
        hat(1,1.12f,10,.88f,2*Art.sin(2.6f*a.time));
        c.restore();
        brim(brow);
        c.restore();
    }

    @Override void back(int frame,float x,float base,float width,float height){
        Canvas c=a.c;
        c.save();
        c.translate(x-width*.5f,base-height);
        c.scale(width/W[frame],height/H[frame]);
        c.translate(CX[frame],CY[frame]);
        // Shorten the fold above the raised paws. Turn it up over the scarf in a tuck.
        if(frame==4){
            hat(.97f,1.32f,0,1.13f,-3);
            brim(jump);
        }else if(frame==5){
            hat(1.04f,1.12f,0,.97f,3);
            brim(tuck);
        }else{
            float sway=frame<4?(frame==1?3:frame==3?-3:0):2*Art.sin(2.6f*a.time);
            hat(1.12f,1.56f,0,1.25f,sway);
            brim(run);
        }
        c.restore();
    }
}
