package com.cloudhop.game;

import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import com.cloudhop.game.TrackProjection.Surface;
import com.cloudhop.game.TvRemote.Choice;

/** Themed scenery shares the same perspective, fox animations and Runner collision rules. */
abstract class TrackWorld {
    abstract static class Outfit {
        abstract void front(float x,float feet,float width,float height);
        abstract void back(int frame,float x,float feet,float width,float height);
    }

    final Art a;
    final Surface surface;
    final Choice choice;
    final TrackGround ground;
    final Outfit gear;
    final int menuShadow,idleShadow,softShadow,contactShadow;
    private final Bitmap atlas;
    private final RectF bounds=new RectF();
    private final Paint spritePaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);

    TrackWorld(Art art,Surface surface,Bitmap sprites,Bitmap tile,Outfit outfit,
               int menuShadow,int idleShadow,int softShadow,int contactShadow){
        a=art;
        this.surface=surface;
        choice=Choice.valueOf(surface.name());
        atlas=sprites;
        ground=new TrackGround(tile,surface);
        gear=outfit;
        this.menuShadow=menuShadow;
        this.idleShadow=idleShadow;
        this.softShadow=softShadow;
        this.contactShadow=contactShadow;
    }

    static float clamp(float x){return Math.max(0,Math.min(1,x));}

    // In local canvas coordinates, anchors are bottom center or center.
    final void sprite(Rect src,float x,float base,float width,float opacity){
        if(width<1||opacity<=0)return;
        float height=width*src.height()/src.width();
        bounds.set(x-width*.5f,base-height,x+width*.5f,base);
        blit(src,opacity);
    }
    final void spriteLocal(Rect src,float x,float y,float w,float h,float opacity){
        bounds.set(x-w*.5f,y-h*.5f,x+w*.5f,y+h*.5f);
        blit(src,opacity);
    }
    private void blit(Rect src,float opacity){
        spritePaint.setAlpha(Math.round(255*clamp(opacity)));
        a.c.drawBitmap(atlas,src,bounds,spritePaint);
    }
    abstract void menu(float scroll);
    abstract void race(float height,float horizon,float feet,float distance);
    abstract void obstacle(boolean high,float x,float ground,float scale,int alpha);
    abstract void gate(Runner.Gate gate,float x,float y,float k);
    abstract void step(float x,float feet,float unit,float radius,float fraction,int index);
}
