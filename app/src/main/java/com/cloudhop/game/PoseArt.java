package com.cloudhop.game;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;

/** Front-facing exercise demonstrations. The player follows them like a mirror. */
final class PoseArt {
    // Each crop includes a small transparent gutter. Center standing poses on the
    // torso, not the bounding box, so raising a hand never shifts the planted foot.
    private enum Sprite {
        STAND(false,144,5,374,508,259,184),
        HAND(false,615,0,884,508,770,184),
        BOTH(false,1093,4,1429,508,1261,184),
        STAR(false,35,520,488,1020,261,157),
        JUMP(false,573,512,955,915,764,138),
        DUCK(false,1103,594,1423,1020,1263,145),
        KNEE(true,106,5,451,622,323,184),
        SAME(true,779,6,1080,622,955,184),
        CROSS(true,106,631,507,1250,324,184),
        BEND(true,628,674,1204,1250,916,164);

        final boolean extra;
        final Rect src;
        final float width,height,offset;
        Sprite(boolean extra,int l,int t,int r,int b,int anchor,int height){
            this.extra=extra;
            src=new Rect(l,t,r,b);
            this.height=height;
            width=src.width()*height/(float)src.height();
            offset=((l+r)*.5f-anchor)*height/src.height();
        }
    }
    private final Art a;
    private final Bitmap basic,extra;
    private final Path pointer=new Path();
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);

    PoseArt(Art a,Bitmap basic,Bitmap extra){
        this.a=a;
        this.basic=basic;
        this.extra=extra;
        pen.setStrokeJoin(Paint.Join.ROUND);
        pointer.moveTo(0,-18);
        pointer.lineTo(14,-2);
        pointer.lineTo(6,-2);
        pointer.lineTo(6,12);
        pointer.lineTo(-6,12);
        pointer.lineTo(-6,-2);
        pointer.lineTo(-14,-2);
        pointer.close();
    }

    void draw(Move move,float x,float y,float size){
        Sprite sprite;
        boolean mirror=false;
        switch(move){
        case STAND:sprite=Sprite.STAND;break;
        case HAND_L:case HAND_R:sprite=Sprite.HAND;mirror=move==Move.HAND_R;break;
        case HAND_BOTH:sprite=Sprite.BOTH;break;
        case STAR:sprite=Sprite.STAR;break;
        case BEND_L:case BEND_R:sprite=Sprite.BEND;mirror=move==Move.BEND_R;break;
        case LEG_L:case LEG_R:sprite=Sprite.KNEE;mirror=move==Move.LEG_R;break;
        case HAND_L_LEG_L:case HAND_R_LEG_R:
            sprite=Sprite.SAME;mirror=move==Move.HAND_R_LEG_R;break;
        // The cross-body drawing has its hand on screen right and knee on screen left.
        case HAND_R_LEG_L:case HAND_L_LEG_R:
            sprite=Sprite.CROSS;mirror=move==Move.HAND_L_LEG_R;break;
        case JUMP:sprite=Sprite.JUMP;break;
        case DUCK:sprite=Sprite.DUCK;break;
        default:throw new AssertionError(move);
        }
        Canvas c=a.c;
        c.save();
        c.translate(x,y);
        c.scale((mirror?-1:1)*size/200f,size/200f);
        // Keep the gallery still so a player can scan all the poses at once.
        float pulse=size>150?Art.sin(a.time*5.2f):0;
        float bottom=91,baseWidth=35,baseX=0;
        switch(sprite){
        case STAR:baseWidth=72;bottom=81;break;
        case BEND:baseWidth=80;bottom=86;break;
        case KNEE:case SAME:case CROSS:baseWidth=23;baseX=6;break;
        case JUMP:baseWidth=29;bottom=55;break;
        case DUCK:baseWidth=58;bottom=88;break;
        default:break;
        }
        a.oval(baseX,sprite==Sprite.JUMP?86:bottom-3,baseWidth,5,0x34245673);
        a.image(sprite.extra?extra:basic,sprite.src,sprite.offset,bottom-sprite.height/2,sprite.width,sprite.height);
        switch(sprite){
        case HAND:case SAME:arrow(-71,-56,0,1,pulse);break;
        case CROSS:arrow(71,-56,0,1,pulse);break;
        case BOTH:
            arrow(-78,-50,0,.9f,pulse);
            arrow(78,-50,0,.9f,pulse);break;
        case STAR:
            for(int side=-1;side<=1;side+=2){
                arrow(84*side,-13,side*90,.64f,pulse);
                arrow(80*side,65,side*90,.61f,pulse);
            }
            break;
        case BEND:
            arrow(12,-74,-77,1.03f,pulse);
            a.line(35,-67,47,-60,6,0xffff8532);
            a.line(55,-52,60,-46,4,0xffffb637);
            break;
        case JUMP:case DUCK:
            for(int side=-1;side<=1;side+=2)
                arrow(side*78,sprite==Sprite.JUMP?29:6,sprite==Sprite.JUMP?0:180,1.06f,pulse);
            break;
        default:break;
        }
        if(sprite==Sprite.KNEE||sprite==Sprite.CROSS||sprite==Sprite.SAME)
            arrow(-36,72,0,.86f,pulse);
        c.restore();
    }
    private void layer(Paint.Style style,float width,int ink){
        pen.setStyle(style);
        pen.setStrokeWidth(width);
        pen.setColor(ink);
        a.c.drawPath(pointer,pen);
    }
    private void arrow(float x,float y,float angle,float scale,float pulse){
        Canvas c=a.c;
        c.save();
        c.translate(x,y);
        c.rotate(angle);
        c.scale(scale,scale);
        c.translate(0,-3*pulse);
        layer(Paint.Style.STROKE,8,0xffffffff);
        layer(Paint.Style.STROKE,4,0xffac311e);
        layer(Paint.Style.FILL,0,0xffff5932);
        a.line(-4,-6,0,-11,2.6f,0xffffed97);
        if(scale>=.9f)a.line(-4,20,4,20,4,0xffff8b30);
        c.restore();
    }
}
