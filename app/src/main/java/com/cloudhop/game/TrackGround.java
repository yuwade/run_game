package com.cloudhop.game;

import android.graphics.*;
import com.cloudhop.game.TrackProjection.Surface;

/** A moving ground plane with repeating banks, or an isolated bridge over open space. */
final class TrackGround {
    private final BitmapShader path, distant, left, right;
    private final Surface surface;
    private final float tileWidth;
    private final int width,height,smallW,smallH,edge;
    private final Matrix transform=new Matrix();
    private final float[] values=new float[9];
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Path road=new Path();
    private float lastWidth, lastHorizon, lastFeet, lastBottom;
    private Shader light, mist;

    TrackGround(Bitmap tile,Surface surface){
        this.surface=surface;
        tileWidth=surface.tileWidth;
        width=tile.getWidth();height=tile.getHeight();
        path=shader(tile);
        // At grazing angles many rows of terrain can project to a single pixel.
        // Prefilter once, especially along the depth axis, even on older TV GPUs.
        smallW=width/2;smallH=height/4;edge=smallW/4;
        Bitmap half=Bitmap.createScaledBitmap(tile,smallW,height/2,true);
        Bitmap far=Bitmap.createScaledBitmap(half,smallW,smallH,true);
        distant=shader(far);
        if(surface==Surface.GALAXY){
            left=right=null;
        }else{
            left=shader(Bitmap.createBitmap(far,0,0,edge,smallH));
            right=shader(Bitmap.createBitmap(far,smallW-edge,0,edge,smallH));
        }
    }
    private static BitmapShader shader(Bitmap b){
        b.setHasMipMap(true);
        return new BitmapShader(b,Shader.TileMode.MIRROR,Shader.TileMode.MIRROR);
    }
    private void map(BitmapShader material,float distance,int x){
        TrackProjection.matrix(values,lastWidth,lastHorizon,lastFeet,distance,
            material==path?width:smallW,material==path?height:smallH,x,tileWidth);
        transform.setValues(values);
        material.setLocalMatrix(transform);
        paint.setShader(material);
    }
    private int[] lighting(){
        switch(surface){
            case GALAXY:return new int[]{0xffa698ff,0xb59484ff,0x3d6353ed,0x004873d9,0x2b2235a1};
            case POLAR:return new int[]{0xff95caff,0xa98bceff,0x2c6fc6ff,0x00cefaff,0x160a57b9};
            case VOLCANO:return new int[]{0xffff9750,0xc9fc7335,0x44bc3641,0x00ffad45,0x24180346};
            case OCEAN:return new int[]{0xff34b8cc,0xb13fc6d6,0x4c29c7ed,0x00fee785,0x181871a1};
            default:return new int[]{0xffade170,0x9ce2ee7f,0x306cb934,0x00ffda42,0x18167100};
        }
    }
    void draw(Canvas c,float w,float horizon,float feet,float bottom,float distance){
        float mid=w*.5f;
        if(lastWidth!=w||lastHorizon!=horizon||lastFeet!=feet||lastBottom!=bottom){
            lastWidth=w;lastHorizon=horizon;lastFeet=feet;lastBottom=bottom;
            float far=mid*tileWidth*(bottom-horizon)/(feet-horizon);
            road.rewind();
            road.moveTo(mid,horizon);
            road.lineTo(mid-far,bottom);
            road.lineTo(mid+far,bottom);
            road.close();
            Shader mask=new LinearGradient(0,horizon+83,0,horizon+167,
                Color.BLACK,Color.TRANSPARENT,Shader.TileMode.CLAMP);
            mist=new ComposeShader(distant,mask,PorterDuff.Mode.DST_IN);
            light=new LinearGradient(0,horizon,0,bottom,lighting(),
                new float[]{0,.072f,.29f,.63f,1},Shader.TileMode.CLAMP);
        }
        float skyEnd=horizon+1;
        if(surface!=Surface.GALAXY){
            float extent=horizon+(feet-horizon)/tileWidth+2;
            map(left,distance,0);
            c.drawRect(0,skyEnd,mid+1,extent,paint);
            map(right,distance,smallW-edge);
            c.drawRect(mid,skyEnd,w,extent,paint);
        }
        map(path,distance,0);
        c.drawPath(road,paint);
        map(distant,distance,0);
        paint.setShader(mist);
        c.save();
        c.clipRect(0,skyEnd,w,horizon+168);
        c.drawPath(road,paint);
        c.restore();
        paint.setShader(light);
        if(surface==Surface.GALAXY)c.drawPath(road,paint);
        else c.drawRect(0,horizon-1,w,bottom,paint);
    }
}
