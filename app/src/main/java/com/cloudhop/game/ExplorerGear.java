package com.cloudhop.game;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/** Brass headlamp and a cut ruby clasp, drawn in the fox atlas's pixel space. */
final class ExplorerGear extends TrackWorld.Outfit {
    private static final int INK=0xff211f32, BRONZE=0xff934318, GOLD=0xffffbe31,
            CREAM=0xfffff6b6, WHITE=0xffffffff, TEAL=0xff063d4b;
    // Rear crop width, height and centre between the roots of the ears.
    private static final int[] W={323,316,315,317,346,357,325,314};
    private static final int[] H={428,425,424,425,383,309,400,420};
    private static final int[] CX={194,189,189,189,198,193,188,190};
    private static final int[] CY={148,152,154,153,135,140,156,146};
    private final Art a;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path brow=new Path(),run=arch(95,10),leap=arch(74,7),low=arch(89,-22);
    private final Path jewel=new Path(),crown=new Path(),facet=new Path(),reflection=new Path();
    private final Shader braid=new LinearGradient(-90,0,93,0,
            new int[]{0xff074554,0xff18878d,0xff11586b,0xff0d7276,0xff033946},
            null,Shader.TileMode.CLAMP);
    private final Shader brass=new LinearGradient(-15,-31,16,32,
            new int[]{CREAM,GOLD,0xffee7c16,0xffffe26d,0xffda7317},
            new float[]{0,.24f,.54f,.76f,1},Shader.TileMode.CLAMP);
    private final Shader lamp=new RadialGradient(-4,-4,31,
            new int[]{WHITE,0xffffffe3,0xffffe358,0xffed7910},
            new float[]{0,.43f,.76f,1},Shader.TileMode.CLAMP);
    private final Shader glow=new RadialGradient(0,0,65,
            new int[]{0x55fff99b,0x33ffda48,0x00ffbc21},
            new float[]{0,.49f,1},Shader.TileMode.CLAMP);

    ExplorerGear(Art art){
        a=art;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        // The near temple is much lower than the far one in the three-quarter view.
        brow.moveTo(-79,-17);
        brow.cubicTo(-53,-32,-41,-61,-7,-67);
        brow.cubicTo(35,-75,73,-70,95,-56);
        jewel.moveTo(-24,-6);
        jewel.lineTo(-13,-20);
        jewel.lineTo(13,-20);
        jewel.lineTo(24,-6);
        jewel.lineTo(0,21);
        jewel.close();
        crown.moveTo(-24,-6);
        crown.lineTo(-13,-20);
        crown.lineTo(13,-20);
        crown.lineTo(24,-6);
        crown.close();
        facet.moveTo(-11,-6);
        facet.lineTo(0,-20);
        facet.lineTo(11,-6);
        facet.lineTo(0,21);
        facet.close();
        reflection.moveTo(-24,-6);
        reflection.lineTo(-11,-6);
        reflection.lineTo(0,21);
        reflection.close();
    }

    private static Path arch(float half,float drop){
        Path path=new Path();
        path.moveTo(-half,0);
        path.quadTo(0,2*drop,half,0);
        return path;
    }

    private void stroke(Path path,float width,int color){
        p.setStyle(Paint.Style.STROKE);
        p.setColor(color);
        p.setStrokeWidth(width);
        a.c.drawPath(path,p);
    }

    private void fill(Path path,int color){
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        a.c.drawPath(path,p);
    }

    private void disc(float radius,Shader shader){
        p.setStyle(Paint.Style.FILL);
        p.setColor(WHITE);
        p.setShader(shader);
        a.c.drawCircle(0,0,radius,p);
        p.setShader(null);
    }

    private void headband(Path path){
        Canvas c=a.c;
        c.save();
        c.translate(0,4);
        stroke(path,32,0x583d1227);
        c.translate(0,-4);
        stroke(path,32,INK);
        stroke(path,25,GOLD);
        stroke(path,19,TEAL);
        c.translate(0,-2);
        p.setShader(braid);
        stroke(path,12,WHITE);
        p.setShader(null);
        c.translate(0,-5);
        stroke(path,2.5f,0x8e6ee2c9);
        c.restore();
    }

    private void buckle(float x,float y,float angle){
        Canvas c=a.c;
        c.save();
        c.translate(x,y);
        c.rotate(angle);
        a.rect(0,0,19,35,5,INK);
        a.rect(0,0,14,30,4,BRONZE);
        a.rect(0,-1.5f,14,27,4,GOLD);
        a.rect(0,-11,10,4,2,CREAM);
        a.rect(0,0,7,14,3,TEAL);
        a.oval(0,-2,2,2,0xff69d2c8);
        c.restore();
    }

    void front(float x,float base,float width,float height){
        Canvas c=a.c;
        c.save();
        c.translate(x-width*.5f,base-height);
        c.scale(width/379,height/430);
        // Match the eye line in fox.png frame 7, then set the lamp above both brows.
        c.translate(172,170);
        c.rotate(-15);
        c.translate(0,-4);
        headband(brow);
        buckle(-49,-43,-43);
        a.oval(-25,-60,4,4,GOLD);
        a.oval(-26,-61,2,2,CREAM);
        c.translate(36,-77);
        // The visible barrel and lens are offset towards the fox's gaze.
        a.oval(-4,5,40,39,0x633e1627);
        a.rect(-10,0,73,59,16,INK);
        a.rect(-11,-2,63,47,12,TEAL);
        a.rect(-38,-4,5,34,2,0xff39adb0);
        a.oval(-4,0,36,39,INK);
        a.oval(-3,0,33,36,BRONZE);
        c.translate(4,-2);
        c.scale(.92f,1);
        a.oval(0,0,39,39,INK);
        disc(35,brass);
        a.oval(0,0,28,28,INK);
        disc(24,lamp);
        float pulse=Art.sin(3.1f*a.time);
        c.save();
        float size=1+.075f*pulse;
        c.scale(size,size);
        disc(65,glow);
        c.restore();
        for(int d=-1;d<=1;d+=2){
            a.oval(d*31,0,2.5f,2.5f,BRONZE);
            a.oval(d*31,-1,1.5f,1.3f,CREAM);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3.6f);
        p.setColor(CREAM);
        c.drawArc(-32,-32,32,32,208,59,false,p);
        p.setColor(WHITE);
        c.drawArc(-18,-18,18,18,192,49,false,p);
        a.sparkle(20,-24,12+4*pulse,WHITE);
        a.sparkle(-27,16,6-2*pulse,CREAM);
        c.restore();
    }

    private void ruby(){
        stroke(jewel,16,INK);
        stroke(jewel,10,BRONZE);
        p.setShader(brass);
        stroke(jewel,8,WHITE);
        p.setShader(null);
        fill(jewel,0xffac1037);
        fill(crown,0xffff503e);
        fill(reflection,0xffff6241);
        fill(facet,0xfffc2543);
        a.line(-13,-17,6,-17,4,0xffffaca3);
        a.line(-19,-5,-10,-5,3,0xffff8874);
        a.sparkle(-9,-11,8+2*Art.sin(4*a.time),WHITE);
    }

    void back(int frame,float x,float base,float width,float height){
        Canvas c=a.c;
        c.save();
        c.translate(x-width*.5f,base-height);
        c.scale(width/W[frame],height/H[frame]);
        c.translate(CX[frame],CY[frame]);
        // Clear the raised paws while jumping and the high scarf while crouching.
        boolean jumping=frame==4,crouching=frame==5;
        headband(jumping?leap:crouching?low:run);
        float side=jumping?58:crouching?71:75;
        float y=crouching?-8:3,angle=crouching?20:-9;
        buckle(-side,y,-angle);
        buckle(side,y,angle);
        c.translate(0,jumping?7:crouching?-22:10);
        if(crouching)c.scale(.9f,.86f);
        ruby();
        c.restore();
    }
}
