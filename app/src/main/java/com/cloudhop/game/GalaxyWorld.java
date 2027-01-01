package com.cloudhop.game;

import android.graphics.*;
import static com.cloudhop.game.Art.*;

/** A suspended orbital bridge. Only the deck and the passing objects use course distance. */
final class GalaxyWorld extends TrackWorld {
    private static final Rect UFO=new Rect(18,18,372,330), WHALE=new Rect(393,42,756,316),
        BOT=new Rect(824,3,1118,335), OCTO=new Rect(1170,37,1519,319),
        CRATE=new Rect(46,362,351,651), ROCKET=new Rect(407,352,736,659),
        SATELLITE=new Rect(754,365,1158,638), STAR=new Rect(1187,356,1496,658),
        RINGS=new Rect(6,702,399,993), BLUE=new Rect(424,684,745,1000),
        ROCK=new Rect(794,685,1126,994), DOME=new Rect(1171,669,1499,1006);
    private static final Rect[] PASSING={DOME,ROCK,SATELLITE,ROCK,OCTO,DOME,ROCK,BOT};
    private static final int NAVY=0xff152052, CHROME=0xff7689d3, CYAN=0xff56f6ff;
    private final Bitmap sky;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path trail=new Path();
    private final RectF arc=new RectF();
    private final Shader halo=new RadialGradient(0,0,1,
        new int[]{0xffedffff,0xa744ecff,0x514993ff,0x002d33ea},
        new float[]{0,.2f,.51f,1},Shader.TileMode.CLAMP);
    private final Shader flare=new RadialGradient(0,0,1,
        new int[]{0xffffffff,0xb3fff4a6,0x70ff7d63,0x00ff2066},
        new float[]{0,.16f,.42f,1},Shader.TileMode.CLAMP);
    private final Shader comet=new LinearGradient(0,0,145,0,
        new int[]{0x00ae36ff,0x822eb6ff,0xffffffff},
        new float[]{0,.65f,1},Shader.TileMode.CLAMP);
    private final Shader deck=new LinearGradient(0,-32,0,30,
        new int[]{0xff43389d,0xff6554dd,0xff99c5ff,0xff3473cd},null,Shader.TileMode.CLAMP);
    private final Shader laser=new LinearGradient(0,-18,0,18,
        new int[]{0xffff94aa,0xfffe284c,0xffc00961,0xfff62169},null,Shader.TileMode.CLAMP);

    GalaxyWorld(Art art,Bitmap stars,Bitmap sprites,Bitmap tile){
        super(art,TrackProjection.Surface.GALAXY,sprites,tile,new AstroGear(art),
            0x77271875,0x62261a76,0x5c39258b,0x50231c78);
        sky=stars;
        trail.moveTo(0,0);
        trail.lineTo(142,-2.7f);trail.quadTo(149,0,142,2.7f);trail.close();
    }
    private void glow(Shader shader,float x,float y,float rx,float ry,float strength){
        if(rx<.1f||ry<.1f||strength<=0)return;
        Canvas c=a.c;
        c.save();c.translate(x,y);c.scale(rx,ry);
        paint.setShader(shader);paint.setAlpha(Math.round(255*clamp(strength)));
        c.drawCircle(0,0,1,paint);
        paint.setShader(null);
        c.restore();
    }
    private void drift(Rect src,float x,float y,float width,float angle,boolean right,float alpha){
        Canvas c=a.c;
        c.save();c.translate(x,y);c.rotate(angle);
        if(right)c.scale(-1,1);
        spriteLocal(src,0,0,width,width*src.height()/src.width(),alpha);
        c.restore();
    }
    private void shootingStar(float time,float start,float y,float length,float angle){
        if(time>1)return;
        float strength=clamp(time*5)*clamp(5*(1-time));
        Canvas c=a.c;
        c.save();c.translate(start,y);c.rotate(angle);
        c.translate(time*length,0);
        paint.setShader(comet);paint.setAlpha((int)(255*strength));
        c.drawPath(trail,paint);paint.setShader(null);
        glow(halo,144,0,31,13,strength);
        a.sparkle(144,0,7*strength,WHITE);
        c.restore();
    }
    private void space(float distance){
        float t=a.time,w=a.w;
        // A slow orbit through the distant gas clouds, independent of the passing rocks.
        float zoom=1.095f+.037f*sin(distance*.00061f+t*.057f);
        float dx=.4f*(zoom-1)*w*sin(distance*.00057f+t*.11f);
        a.image(sky,null,w*.5f+dx,270+8*sin(t*.088f),w*zoom,540*zoom);
        for(int i=0;i<48;i++){
            float x=w*((i*.618034f+.17f)%1)+dx;
            float y=15+(i*136.7f)%514+5*sin(t*.29f+i);
            float pulse=.5f+.5f*sin(2*t+i*.71f+sin(i)*t*.46f);
            if(i%4==0){
                glow(halo,x,y,15,15,pulse*.71f);
                a.sparkle(x,y,3+6*pulse,WHITE);
            }else a.oval(x,y,.55f+pulse,.55f+pulse,i%3==0?0xd9ffffc4:0xdef5ffff);
        }
        shootingStar((t*.47f+.53f)%3.37f,w*.89f,-46,w*.5f,156);
        shootingStar((t*.56f+.17f)%4.72f,w*.35f,-63,w*.53f,27);
    }
    // A field of light points expands away from the same vanishing point as the bridge.
    private void starlight(float h,float distance){
        for(int i=0;i<58;i++){
            float z=(i*251.1f+2170-distance%2170)%2170-146;
            float k=TrackProjection.depth(z);
            int side=(i&1)==0?1:-1;
            float dx=side*a.w*(.31f+(i*.385f)%.72f)*k;
            float dy=(-317+i*73.4f%788)*k;
            float x=a.w*.5f+dx,y=h+dy;
            if(x<0||x>a.w||y<0||y>540)continue;
            float r=Math.min(3.8f,3*k)*clamp((2010-z)/550);
            if(i%6==0)a.sparkle(x,y,3.9f*r,0xb7ffeff9);
            else a.oval(x,y,r,r,0xa2c4fbff);
        }
    }
    private void ship(float x,float y,float size,float angle){
        drift(UFO,x,y,size,angle,false,1);
        glow(flare,x,y+size*.39f,size*.22f,size*.138f,.5f+.27f*sin(a.time*7));
    }
    private void whale(float x,float y,float size,float phase){
        // Glitter trails behind the tail, with a wave passing down the trail.
        for(int i=1;i<8;i++){
            float u=i/8f;
            float r=size*(1-u)*.061f;
            a.sparkle(x+size*(.41f+u*.37f),y+size*(sin(phase-i*.44f)*.13f-.17f),r,i%2==0?GOLD:CYAN);
        }
        drift(WHALE,x,y,size,6*sin(phase),false,1);
    }
    private void planets(float h,float distance){
        float t=a.time;
        float far=sin(t*.19f+distance*.00036f);
        float sunX=a.w*.831f+13*far,sunY=h-6+6*sin(t*.38f);
        float size=205+12*sin(distance*.00058f);
        glow(flare,sunX,sunY,size*.77f,size*.69f,.4f);
        drift(RINGS,sunX,sunY,size,5+3*sin(t*.3f),false,1);
        float x=a.w*.042f+12*far,y=343+9*sin(t*.32f);
        glow(halo,x,y,138,138,.75f);
        drift(BLUE,x,y,196+17*far,9*sin(t*.18f),false,1);
        // Slow periodic fly-by across the upper left, well behind the obstacles.
        float f=(t*.087f+distance*.000016f+.127f)%1;
        float rx=a.w*(.15f+.425f*f);
        float ry=322-273*f;
        float alpha=clamp(f*9)*clamp((1-f)*6);
        drift(ROCKET,rx,ry,71*(1-f*.48f),4.8f*sin(t*.73f),false,alpha);
    }
    private void visitors(float horizon,float feet,float distance){
        float t=a.time;
        for(int side=-1;side<=1;side+=2){
            float scroll=distance+(side>0?196:439);
            int first=(int)(scroll/502);
            for(int i=5;i>=-1;i--){
                float z=i*502-scroll%502;
                if(z< -170)continue;
                int n=first+i+(side<0?7:13);
                float k=TrackProjection.depth(z);
                float x=a.w*(.5f+side*(.382f+.015f*sin(n*3.61f))*k);
                float y=horizon+k*(feet-horizon+68+13*sin(t*1.3f+n));
                float alpha=clamp((1950-z)/1030);
                Rect src=PASSING[n%PASSING.length];
                float size=k*(src==ROCK?68:src==DOME?102:83);
                if(x+size<0||x-size>a.w||y-size>540)continue;
                float angle=src==ROCK?t*26+n*113:7*sin(t*1.72f+n);
                drift(src,x,y,size,angle,side<0,alpha);
                if(src==ROCK)drift(ROCK,x+side*size*.77f,y-size*.42f,size*.38f,-t*19,false,alpha);
            }
        }
        float pulse=t*.71f+distance*.00065f;
        ship(a.w*(.214f+.023f*sin(pulse)),368+9*sin(t*1.84f),87+8*sin(pulse),6*sin(t*1.7f));
        whale(a.w*(.831f+.045f*sin(pulse*.81f)),368+13*sin(t*1.17f),116+9*sin(pulse),t*2.07f);
    }
    void race(float height,float horizon,float feet,float distance){
        space(distance);
        starlight(horizon,distance);
        planets(horizon,distance);
        float m=a.w*.5f;
        glow(halo,m,horizon,114,43,.77f);
        a.sparkle(m,horizon,13+3*sin(a.time*3),WHITE);
        visitors(horizon,feet,distance);
        ground.draw(a.c,a.w,horizon,feet,height,distance);
        // Follow the emissive rails with small pulses travelling out from the horizon.
        for(int i=0;i<7;i++){
            float z=i*354-(distance+a.time*66)%354;
            if(z< -150)continue;
            float k=TrackProjection.depth(z);
            float y=horizon+k*(feet-horizon);
            for(int side=-1;side<=1;side+=2){
                float x=m+side*k*a.w*surface.tileWidth*.406f;
                glow(halo,x,y,16*k,9*k,.92f);
                a.oval(x,y,5*k,2.5f*k,WHITE);
            }
        }
    }
    private void platform(float x,float y){
        Canvas c=a.c;
        c.save();c.translate(x,y);
        // Keep the rim inside the gap between the fox and TV toolbar.
        c.scale(Math.min(.93f,a.w*.00076f),.85f);
        glow(halo,0,15,177,70,.86f);
        // A shallow launch pad, viewed from above with an illuminated rotating rim.
        a.oval(0,23,121,28,0xff171250);
        a.oval(0,20,126,28,CYAN);
        a.oval(0,15,137,31,NAVY);
        a.oval(0,11,139,31,CHROME);
        a.oval(0,8,142,33,NAVY);
        a.oval(0,3,143,34,0xff436aff);
        a.oval(0,1,143,34,0xff9ffcff);
        a.oval(0,1,137,31,0xff2c2480);
        paint.setShader(deck);paint.setAlpha(255);
        c.drawOval(-130,-27,130,30,paint);paint.setShader(null);
        arc.set(-119,-21,119,25);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.1f);
        for(int j=0;j<8;j++){
            paint.setColor(j%2==0?CYAN:WHITE);
            c.drawArc(arc,a.time*22+j*45,31,false,paint);
        }
        paint.setStyle(Paint.Style.FILL);
        for(int j=0;j<7;j++){
            float dx=(j-3)*34;
            float dy=41-dx*dx*.00091f;
            a.rect(dx,dy,15,4,2,j%2==0?CYAN:GOLD);
        }
        c.restore();
    }
    void menu(float scroll){
        space(scroll);
        float t=a.time,w=a.w;
        drift(BLUE,5+8*sin(t*.17f),333,181,9*sin(t*.32f),false,1);
        drift(RINGS,w-78,350+3*sin(t*.39f),169,-3+4*sin(t*.16f),false,1);
        drift(SATELLITE,w*.32f+15*sin(t*.32f),159+7*sin(t*.49f),55,11*sin(t),false,.93f);
        drift(DOME,39,494+6*sin(t),90,-5+3*sin(t*.73f),false,1);
        drift(ROCK,w-176,534+10*sin(t*.63f),55,t*13,false,.86f);
        drift(ROCK,w-220,510+8*sin(t*.85f),24,-t*18,false,.7f);
        platform(w*.245f,435);
        ship(63+9*sin(t*1.22f),208+10*sin(t*1.8f),86,5*sin(t*1.7f));
        whale(w-64+6*sin(t*.59f),261+4*sin(t*1.61f),86,t*2.4f);
        drift(BOT,w-57+4*sin(t*.85f),459+6*sin(t*2),75,6*sin(t*1.4f),false,1);
    }
    void step(float x,float feet,float unit,float radius,float f,int index){
        float y=feet+f*(64+24*sin(index))*unit;
        int color=index%2==0?0xff368aff:0xff964aff;
        a.oval(x,y,radius,radius*.71f,color);
        a.oval(x,y,radius*.79f,radius*.53f,CYAN);
        a.sparkle(x,y,radius*1.12f,WHITE);
    }

    void obstacle(boolean high,float x,float y,float scale,int alpha){
        if(!high){
            a.oval(x,y,53*scale,9*scale,0x77352683);
            sprite(CRATE,x,y+2*scale,96*scale,1);
            glow(flare,x,y-43*scale,30*scale,28*scale,.33f+.26f*sin(a.time*5));
            a.sparkle(x+29*scale,y-83*scale,(7+5*sin(a.time*3.2f))*scale,WHITE);
            return;
        }
        Canvas c=a.c;
        c.save();c.translate(x,y);c.scale(scale,scale);
        if(alpha<255)c.saveLayerAlpha(-145,-156,145,19,alpha);
        a.oval(0,0,92,7,0x55331d88);
        c.translate(0,-101+2.6f*sin(a.time*3));
        glow(flare,0,0,137,47,.57f);
        a.rect(0,0,194,42,11,NAVY);
        a.rect(0,0,190,37,10,0xffffbeca);
        paint.setShader(laser);paint.setAlpha(255);
        c.drawRoundRect(-93,-16,93,16,6,6,paint);
        paint.setShader(null);
        for(int j=-2;j<=2;j++){
            float dx=j*30,dy=sin(a.time*6)*1.8f;
            a.line(dx-9,dy-5,dx,dy+4,6,WHITE);
            a.line(dx,dy+4,dx+9,dy-5,6,WHITE);
        }
        for(int side=-1;side<=1;side+=2){
            float u=side*97;
            a.rect(u,0,36,59,9,NAVY);
            a.rect(u,-1,31,52,8,CHROME);
            a.rect(u,-4,31,42,6,0xffebefff);
            a.oval(u,0,15,15,NAVY);
            a.oval(u,0,11,11,0xfffc1453);
            a.oval(u,0,7,7,0xffffc275);
            a.oval(u,-1,4,4,WHITE);
            a.rect(u,-21,17,4,2,CYAN);
            glow(flare,u,0,30,26,.46f+.2f*sin(a.time*6));
        }
        if(alpha<255)c.restore();
        c.restore();
    }
    void gate(Runner.Gate gate,float x,float y,float k){
        float open=gate.open?Math.min(1,gate.crossing*3):0;
        float span=145+60*open;
        int core=gate.open?0xff12cf9c:0xff7044f9,beam=gate.open?0xff72ffc6:CYAN;
        Canvas c=a.c;
        c.save();c.translate(x,y);c.scale(k,k);
        for(int side=-1;side<=1;side+=2){
            float u=side*span;
            a.oval(u,0,38,9,0x66422494);
            a.rect(u,-83,36,161,9,NAVY);
            a.rect(u,-86,29,150,5,CHROME);
            a.rect(u,-81,22,146,6,core);
            a.rect(u,-83,9,146,3,beam);
            a.rect(u,-86,3,135,1,WHITE);
            for(int j=0;j<3;j++){
                float v=-16-j*65;
                a.rect(u,v,44,22,6,NAVY);
                a.rect(u,v-2,41,14,4,0xffedf5ff);
                a.rect(u,v-1,23,5,2,0xffffa31e);
            }
            a.oval(u,-171,22,22,NAVY);
            a.oval(u,-171,17,17,core);
            glow(halo,u,-171,44,44,.71f);
            a.sparkle(u,-171,18+3*sin(a.time*4),WHITE);
            if(open<1){
                float mid=u*(1+open)*.5f,len=span*(1-open);
                a.rect(mid,-84,len+1,36,6,NAVY);
                a.rect(mid,-85,len+1,27,4,core);
                a.rect(mid,-95,len+1,4,2,beam);
                for(int i=-1;i<=1;i++)
                    a.sparkle(mid+i*len*.265f,-83,10*(1-open),WHITE);
            }
        }
        if(!gate.open){
            float my=-115+sin(a.time*3)*5;
            glow(halo,0,my,92,92,.82f);
            a.oval(0,my,54,54,NAVY);
            spriteLocal(STAR,0,my,104,104,1);
            a.sparkle(-27,my-38,11+7*sin(a.time*4),WHITE);
        }
        c.restore();
    }
}
