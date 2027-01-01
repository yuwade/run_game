package com.cloudhop.game;

import android.graphics.*;
import static com.cloudhop.game.Art.sin;

/** Distance drives the landscape. Wind and buoyancy keep the sky alive at a standstill. */
final class Scenery {
    private static final Rect BILLOW=new Rect(8,27,498,295), WISP=new Rect(529,93,1001,258),
        TOWER=new Rect(1036,22,1527,301), ISLAND=new Rect(79,344,447,649),
        BALLOON=new Rect(678,381,855,608), VILLAGE=new Rect(1013,379,1523,613),
        OAK=new Rect(68,683,447,987), MILL=new Rect(577,680,941,991),
        GROVE=new Rect(1047,719,1506,943);
    private static final Rect SNOW=new Rect(14,120,1761,362), HILLS=new Rect(14,512,1761,709);
    private static final Rect[] TREES={OAK,GROVE,MILL,OAK,VILLAGE,GROVE,OAK};
    private final Art a;
    // Half-resolution flowers are drawn as upright clumps, not decals on the road.
    private static final Rect[] FLOWERS={
        new Rect(49,82,410,173),new Rect(488,80,837,174),
        new Rect(23,280,427,375),new Rect(464,279,863,374)};
    private final Bitmap sprites,ridges,flowers;
    private final Paint petals=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
    private final TrackGround ground;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF dest=new RectF();
    private final Shader blue=new LinearGradient(0,0,0,1,
        new int[]{0xff1078ed,0xff24bdfa,0xff92e3ff,0xfffff1ad},
        new float[]{0,.46f,.81f,1},Shader.TileMode.CLAMP);
    private final Shader sun=new RadialGradient(0,0,310,
        new int[]{0xfffffff4,0xfaffebb4,0x59ffd591,0x00fff4dc},
        new float[]{0,.11f,.48f,1},Shader.TileMode.CLAMP);
    private final Shader beam=new LinearGradient(0,0,410,0,0x73fff2bf,0x00fff2bf,Shader.TileMode.CLAMP);
    private final Path ray=new Path();
    private float w,h,wind;

    Scenery(Art art,Bitmap atlas,Bitmap mountains,Bitmap tile,Bitmap flowerSheet){
        a=art;sprites=atlas;ridges=mountains;ground=new TrackGround(tile,TrackProjection.Surface.GRASS);
        flowers=flowerSheet;
        // Discard the pale low-alpha fringe on small petals over saturated green.
        petals.setColorFilter(new ColorMatrixColorFilter(new float[]{
            1,0,0,0,0, 0,1,0,0,0, 0,0,1,0,0, 0,0,0,1.65f,-126}));
        ray.moveTo(0,0);ray.lineTo(415,-23);ray.lineTo(415,23);ray.close();
    }
    private void draw(Bitmap image,Rect src,float x,float bottom,float width,float height,float opacity){
        if(opacity<=0||x+width*.5f<0||x-width*.5f>w)return;
        dest.set(x-width*.5f,bottom-height,x+width*.5f,bottom);
        brush.setAlpha(Math.min(255,Math.round(opacity*255)));
        a.c.drawBitmap(image,src,dest,brush);
    }
    private void sprite(Rect src,float x,float bottom,float width,float opacity){
        draw(sprites,src,x,bottom,width,width*src.height()/src.width(),opacity);
    }
    private void sky(float horizon){
        w=a.w;h=horizon;wind=a.time;
        Canvas c=a.c;
        brush.setAlpha(255);
        c.save();
        c.scale(1,h+1);
        brush.setShader(blue);
        c.drawRect(0,0,w,1,brush);
        c.restore();
        brush.setShader(null);
    }
    private void sunlight(){
        Canvas c=a.c;
        c.save();
        c.clipRect(0,0,w,h);
        brush.setAlpha(255);
        brush.setShader(sun);
        c.drawRect(0,0,310,310,brush);
        brush.setShader(beam);
        c.rotate(13+sin(wind*.28f)*2);
        for(int i=0;i<5;i++){
            c.rotate(i%2==0?9:15);
            c.drawPath(ray,brush);
        }
        c.restore();
        brush.setShader(null);
    }
    private static float fade(float p){
        p=Math.max(0,Math.min(1,p));
        return p*p*(3-2*p);
    }
    // Advect high wisps across the whole sky in a crosswind. The lower banks
    // gradually climb outwards on each side as we run beneath them.
    private void clouds(float distance){
        for(int i=0;i<4;i++){
            float size=147+37*(i%3);
            float span=w+size;
            float x=(span*(.09f+.265f*i)+wind*(9+3*i)+distance*.012f)%span-size*.5f;
            float y=h*(.26f+.13f*(i%3))+5*sin(wind*.42f+i);
            sprite(WISP,x,y,size,.83f);
        }
        for(int side=-1;side<=1;side+=2){
            float travel=distance/16200+wind/(side>0?68:87)+(side>0?.18f:.32f);
            for(int i=0;i<2;i++){
                float p=(travel+.5f*i)%1;
                float k=.67f*(float)Math.pow(5.2,p);
                float x=w*(.5f+side*.22f*k)+19*sin(wind*.26f+side);
                float y=h*(1-.143f*k)+6*sin(wind*.51f+i+side);
                sprite((i==0)==(side>0)?BILLOW:TOWER,x,y,146*k+h*.13f,
                    fade(p*6)*fade((1-p)*6));
            }
        }
    }
    // Dissolve the outgoing ridge over the next ridge. Both keep moving forward
    // during the overlap, including the frame on which the period wraps.
    private void ridge(Rect src,float position,float height,float gain){
        int turn=(int)position;
        float f=position-turn;
        for(int i=0;i<=1;i++){
            float alpha=i==0?1:1-fade(f*4);
            if(alpha<=0)continue;
            float zoom=1+gain*(f+i);
            float shift=((turn-i)&1)==0?-.053f:.053f;
            draw(ridges,src,w*(.5f+shift*zoom),h+4,w*1.14f*zoom,height*zoom,alpha);
        }
    }
    private void mist(float distance){
        for(int i=0;i<8;i++){
            float size=196+43*(i%4);
            float x=(i*.125f*(w+size)+wind*(5+i%3)+distance*.015f)%(w+size)-size/2;
            sprite(WISP,x,h+10+7*sin(i*7.7f),size,.64f);
        }
    }
    private void aerial(float distance){
        for(int side=-1;side<=1;side+=2){
            float p=(distance/10800+(side>0?.43f:.20f))%1;
            float k=.36f*(float)Math.pow(4.9,p);
            float x=w*(.5f+side*.31f*k)+14*sin(wind*.34f+side);
            sprite(ISLAND,x,h-95*k+6*sin(wind*.72f+side),153*k,fade(p*5)*fade((1-p)*6));
        }
        float x=(w*.66f+wind*8+distance*.025f)%(w+90)-45;
        sprite(BALLOON,x,h*.59f+12*sin(wind*.52f),37+4*sin(wind*.27f),1);
    }
    private void treeline(float distance){
        for(int side=-1;side<=1;side+=2){
            float travel=distance/21000+(side>0?.041f:0);
            for(int i=0;i<12;i++){
                float p=(travel+i/12f)%1;
                float x=w*(.5f+side*(.045f+.57f*p*p));
                float size=(29+10*sin(43*i+side))*(.53f+p*1.6f);
                sprite(GROVE,x,h+2+p*4,size,fade(p*4)*.79f);
            }
        }
    }
    private void wildflowers(float distance,float feet){
        for(int side=-1;side<=1;side+=2){
            float travel=distance+(side>0?83:0),spacing=164;
            int first=(int)(travel/spacing);
            for(int i=9;i>=-1;i--){
                int n=first+i;
                float z=i*spacing-travel%spacing;
                if(z < -196)continue;
                float k=TrackProjection.depth(z),y=h+(feet-h)*k;
                for(int bank=0;bank<2;bank++){
                    float offset=bank==0?.335f:.603f;
                    float x=w*(.5f+side*k*(offset+.058f*sin(n*7.74f+side+bank)));
                    float size=k*(93+24*sin(n*8.76f+side));
                    if(x+size*.5f<0||x-size*.5f>w)continue;
                    Rect frame=FLOWERS[Math.floorMod(n+side+bank,4)];
                    dest.set(x-size*.5f,y-size*frame.height()/frame.width(),x+size*.5f,y);
                    petals.setAlpha(Math.min(255,Math.round((1550-z)*.62f)));
                    a.c.drawBitmap(flowers,frame,dest,petals);
                }
            }
        }
    }
    private void roadside(float distance,float feet){
        // Far objects move much more slowly than the posts. A new grove appears
        // in the haze near the horizon and leaves the screen before recycling.
        for(int side=-1;side<=1;side+=2){
            float interval=1260;
            float travel=distance+interval-(side>0?465:230);
            int first=(int)(travel/interval);
            for(int i=6;i>=0;i--){
                int n=first+i;
                float z=i*interval-travel%interval;
                if(z< -420||z>=6250)continue;
                float k=1160/(1160+z);
                Rect item=TREES[(n+(side>0?1:6))%TREES.length];
                float x=w*(.5f+side*(.552f+sin(n*5.8f+side)*.022f)*k);
                float y=h+(feet-h)*(.105f+.023f*sin(n*8f))*k;
                float size=(item==VILLAGE?250:item==MILL?194:item==GROVE?215:163);
                float alpha=fade((6250-z)/1460)*(.60f+Math.min(.4f,k*.79f));
                sprite(item,x,y,size*k,alpha);
            }
        }
    }
    void race(float height,float horizon,float feet,float distance){
        sky(horizon);
        clouds(distance);
        ridge(SNOW,distance/15800+.17f,118,.36f);
        ridge(HILLS,distance/8200+.32f,62,.50f);
        mist(distance);
        aerial(distance);
        sunlight();
        ground.draw(a.c,w,h,feet,height,distance);
        treeline(distance);
        roadside(distance,feet);
        wildflowers(distance,feet);
    }
    void menu(float scroll){
        sky(431);
        clouds(scroll*2);
        ridge(SNOW,scroll/2500+.15f,156,.37f);
        ridge(HILLS,scroll/1250+.33f,91,.51f);
        mist(scroll);
        sunlight();
        float islandX=w*.854f+12*sin(wind*.21f);
        float base=321+5*sin(wind*.79f);
        sprite(ISLAND,islandX,base+155,353,1);
        sprite(MILL,islandX+9,base+2,251,1);
        sprite(ISLAND,w*.041f,387+7*sin(wind*.64f),245,1);
        sprite(ISLAND,w*.353f,371+4*sin(wind*.91f),96,.9f);
        sprite(BALLOON,(w*.36f+wind*8)%(w+112)-56,221+14*sin(wind*.60f),53,1);
    }
}
