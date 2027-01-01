package com.cloudhop.game;

import android.graphics.*;
import static com.cloudhop.game.Art.*;

/** A basalt causeway. Terrain follows the runner, living scenery follows the clock. */
final class VolcanoWorld extends TrackWorld {
    private static final Rect DRAGON=new Rect(20,15,380,308), BLOB=new Rect(406,6,718,318),
        GOLEM=new Rect(793,9,1111,329), BAT=new Rect(1137,23,1536,279),
        ROCK=new Rect(24,357,357,647), ICE=new Rect(405,342,738,651),
        RUBY=new Rect(788,343,1123,653), SEAL=new Rect(1177,338,1508,665),
        COLUMNS=new Rect(7,684,376,1004), VENT=new Rect(385,684,766,1002),
        FERN=new Rect(755,683,1153,1004), TORCH=new Rect(1225,675,1460,1011);
    private static final Rect[] RIDGE={COLUMNS,RUBY,FERN,COLUMNS,VENT,ICE,FERN,COLUMNS,ICE};
    private static final Rect[] SHOULDER={BLOB,TORCH,ICE,FERN,GOLEM,RUBY,TORCH,ICE};
    private static final int IRON=0xff302139, BRASS=0xffba5422, SUN=0xffffd24a;
    private final Bitmap sky,stone;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Shader halo=new RadialGradient(0,0,1,
        new int[]{0xedfffada,0x98ffac24,0x4dff5815,0x00ff5500},
        new float[]{0,.22f,.54f,1},Shader.TileMode.CLAMP);
    private final Shader dust=new LinearGradient(0,-15,0,27,
        new int[]{0x00ff8333,0x9cffbb49,0x00ff9346},null,Shader.TileMode.CLAMP);
    private static final Rect PAVING=new Rect(418,519,835,740);
    // Divide on the far lip of the crater. Extra horizontal space goes to the cliffs
    // so the eruption stays visible between the action prompt and audio controls.
    private static final Rect PEAK=new Rect(0,0,1844,724), FALLS=new Rect(1844,0,2172,724);
    private final Shader rim=new LinearGradient(0,386,0,544,
        new int[]{0x66fff3bd,0x00ffb951,0x7727365b},null,Shader.TileMode.CLAMP);

    VolcanoWorld(Art art,Bitmap backdrop,Bitmap sprites,Bitmap tile){
        super(art,TrackProjection.Surface.VOLCANO,sprites,tile,new ExplorerGear(art),
            0x6543162a,0x65381038,0x53451941,0x4b382244);
        sky=backdrop;stone=tile;
    }
    void step(float x,float feet,float unit,float radius,float fraction,int index){
        spark(x,feet+fraction*(51+22*sin(index))*unit,radius);
    }
    private void glow(float x,float y,float size,float opacity){
        if(size<.2f)return;
        Canvas c=a.c;
        c.save();c.translate(x,y);c.scale(size,size);
        brush.setShader(halo);brush.setAlpha((int)(255*clamp(opacity)));
        c.drawCircle(0,0,1,brush);
        brush.setShader(null);
        c.restore();
    }
    void spark(float x,float y,float size){
        a.oval(x,y,size*.88f,size,0x92fe5121);
        a.oval(x,y,size*.61f,size*.68f,0xffffc837);
        a.oval(x,y,size*.31f,size*.43f,0xffffffe1);
    }
    // The glowing spray follows short gravity arcs from each painted crater.
    private void fountain(float x,float y,float scale){
        float t=a.time;
        glow(x,y,scale*(49+7*sin(t*4.5f)+4*sin(t*7)),.81f);
        for(int i=0;i<16;i++){
            float u=(t*(.65f+(i%6)*.09f)+.618f*i)%1;
            float speed=(i%2==0?1:-1)*(24+i*2.6f);
            float height=35+sin(i*2.1f)*18+8*sin(t*.9f+i);
            float dx=x+scale*u*speed,dy=y-scale*u*(4*height*(1-u)-20*u);
            float size=scale*(1.7f+1.6f*(i%3))*(1-u*u);
            if(i%4==0)glow(dx,dy,size*3,.58f);
            spark(dx,dy,size);
        }
    }
    private void backdrop(float horizon,float distance,boolean home){
        float t=a.time;
        float zoom=1.042f+.03f*sin(distance*.00083f);
        float h=horizon*1.032f+(zoom-1)*58;
        float shift=sin(t*.094f+distance*.00061f);
        float x=-a.w*(zoom-1)*.5f;
        float vent=a.w*.75f-36+7*shift;
        float w=(vent-x)/.799f;
        float split=x+w*PEAK.width()/sky.getWidth();
        float end=a.w-x;
        float y=horizon+3-h;
        Canvas c=a.c;
        c.save();
        if(home)c.scale(-1,1,a.w*.5f,0);
        a.image(sky,PEAK,(x+split)*.5f,y+h*.5f,split-x+1,h);
        a.image(sky,FALLS,(split+end)*.5f,y+h*.5f,end-split+1,h);
        fountain(vent,y+h*.365f,home?1.54f:.84f);
        fountain(x+w*.081f,y+h*.654f,home?.69f:.42f);
        // Highlights on the three lava falls under the main vent.
        for(int j=0;j<3;j++){
            float center=j==0?x+.603f*w:split+(end-split)*(j==1?.053f:.52f);
            for(int i=0;i<4;i++){
                float f=(t*(1.25f+i*.068f)+i*.27f+j*.33f)%1;
                float px=center+w*(.0051f*(i-1.5f)-f*.005f);
                float py=y+h*((j==2?.61f:.76f)+f*(j==2?.10f:.122f));
                a.line(px,py,px-1,py+h*.028f,1.6f,0x99fffca3);
            }
        }
        c.restore();
    }
    private void embers(float distance){
        float t=a.time;
        for(int i=0;i<43;i++){
            float f=(t*(.108f+(i%8)*.014f)+i*.618f+distance*.000041f)%1;
            float drift=sin(t*.88f+i)*16+f*48;
            int side=(i&1)==0?1:-1;
            float x=a.w*(.5f+side*(.19f+(i*.3183f)%.37f))+drift;
            float y=(1-f)*507+41*sin(i*2.11f);
            float size=sin(f*3.14159f)*(1.6f+(i%4)*.58f);
            if(i%5==0)glow(x,y,size*4,.79f);
            if(i%8==0)a.sparkle(x,y,2.7f*size,0xdffff3b0);
            else a.oval(x,y,size*.7f,size,0xd5ffef82);
        }
    }
    private void fly(Rect src,float x,float y,float width,float phase,boolean right,float alpha){
        Canvas c=a.c;
        c.save();c.translate(x,y);
        c.rotate(5*sin(phase));
        c.scale(right?-1:1,1+sin(phase*3)*.045f);
        sprite(src,0,width*.5f*src.height()/src.width(),width,alpha);
        c.restore();
    }
    private void pet(Rect src,float x,float y,float width,float phase,float alpha){
        float t=a.time;
        // Squash on contact and cover more height than horizontal ground when jumping.
        float u=(t*.88f+phase*.15f)%1;
        float hop=src==BLOB?4*u*(1-u):0;
        float scale=src==BLOB?1.13f-hop*.18f:1+.027f*sin(phase+t*2.7f);
        float base=y-hop*width*.54f;
        if(src==BLOB)x+=width*.203f*sin(t*2.8f+phase);
        a.oval(x,y,width*(.44f-.14f*hop),width*.078f,0x6a3d1432);
        if(src==BLOB)glow(x,base-width*.31f,width*.95f,.71f);
        Canvas c=a.c;
        c.save();c.translate(x,base);
        c.scale(x<a.w*.5f?-scale:scale,1/scale);
        c.rotate((src==BLOB?6:3)*sin(t*3+phase));
        sprite(src,0,2,width,alpha);
        c.restore();
    }
    private void banks(float horizon,float feet,float distance){
        for(int side=-1;side<=1;side+=2){
            // Far volcanic columns grow slowly, with gaps to see the liquid rock.
            float far=distance+(side<0?140:420);
            int row=(int)(far/625);
            for(int i=9;i>=0;i--){
                float z=i*625-far%625;
                int n=row+i+(side<0?2:0);
                float k=1140/(1140+z);
                float x=a.w*(.5f+side*.692f*k);
                if(x< -80||x>a.w+80)continue;
                sprite(RIDGE[n%RIDGE.length],x,horizon+(feet-horizon)*k*.28f,
                    k*(115+sin(n*2.3f)*38),clamp((5520-z)/970)*(.39f+.54f*k));
            }
            float offset=distance+(side<0?16:155);
            int first=(int)(offset/287);
            for(int i=10;i>=-1;i--){
                float z=i*287-offset%287;
                if(z < -168)continue;
                float k=TrackProjection.depth(z),y=horizon+(feet-horizon)*k;
                int n=first+i+(side<0?8:12);
                float alpha=clamp((2700-z)/1060)*clamp(.28f+1.44f*k);
                float x=a.w*(.5f+side*(.444f+.024f*sin(n*1.78f))*k);
                float width=k*(133+27*sin(n*1.54f));
                if(x+width*.5f>=0&&x-width*.5f<=a.w){
                    Rect src=RIDGE[(n+1)%RIDGE.length];
                    a.oval(x,y,width*.47f,width*.078f,0x5331103a);
                    sprite(src,x,y+4*k,width,alpha);
                    if(src==VENT)fountain(x,y-width*.566f,width*.0055f);
                }
                float inner=a.w*(.5f+side*k*(.267f+.008f*sin(n*3.1f)));
                Rect src=SHOULDER[n%SHOULDER.length];
                if(src==BLOB||src==GOLEM)pet(src,inner,y,(src==GOLEM?83:66)*k,n,alpha);
                else{
                    float s=(src==TORCH?41:70)*k;
                    if(src==TORCH)glow(inner,y-s,s*(.94f+.21f*sin(a.time*8+n)),.82f*alpha);
                    sprite(src,inner,y+2*k,s,alpha);
                    if(src==RUBY||src==ICE)
                        a.sparkle(inner+s*.12f,y-s*.72f,k*(8+5*sin(n+a.time*3.5f)),WHITE);
                }
            }
        }
    }
    void race(float height,float horizon,float feet,float distance){
        backdrop(horizon,distance,false);
        ground.draw(a.c,a.w,horizon,feet,height,distance);
        a.c.save();a.c.translate(0,horizon);
        brush.setShader(dust);brush.setAlpha(255);
        a.c.drawRect(0,-15,a.w,27,brush);
        brush.setShader(null);a.c.restore();
        banks(horizon,feet,distance);
        float t=a.time;
        for(int i=0;i<3;i++){
            float f=(t*.061f+i*.038f+.27f+distance*.000021f)%1;
            float x=(1-f)*(a.w+90)-45;
            fly(BAT,x,horizon-61+sin(t*2+i)*8-i*5,46-i*6,t*2.4f+i,false,.81f);
        }
        float x=a.w*(.842f+.072f*sin(t*.67f+distance*.00053f));
        fly(DRAGON,x,horizon-42+11*sin(t*2.14f),85+13*sin(t*.78f),t*2.5f,false,1);
        embers(distance);
    }
    void menu(float scroll){
        float w=a.w,t=a.time;
        backdrop(402,scroll,true);
        sprite(COLUMNS,40,419,111,1);
        sprite(FERN,104,424,113,1);
        sprite(ICE,w-96,428,146,1);
        sprite(COLUMNS,w-14,438,114,1);
        // Sunlit sandstone landing, mirroring the cropped tile at the seams.
        a.rect(w*.5f,466,w,163,0,IRON);
        a.rect(w*.5f,470,w,163,0,BRASS);
        a.rect(w*.5f,474,w,163,0,SUN);
        for(int i=0;i*365<w;i++){
            float x=(i+.5f)*365;
            a.c.save();
            if(i%2==1)a.c.scale(-1,1,x,0);
            a.image(stone,PAVING,x,474,367,157);
            a.c.restore();
        }
        brush.setShader(rim);brush.setAlpha(255);
        a.c.drawRect(0,394,w,540,brush);
        brush.setShader(null);
        sprite(FERN,8,522,161,1);
        sprite(ICE,39,569,136,1);
        sprite(RUBY,w-7,560,154,1);
        pet(BLOB,111,471,60,3,1);
        pet(GOLEM,w-82,505,100,1,1);
        fly(DRAGON,w-63+6*sin(t*1.21f),271+9*sin(t*2.34f),97,t*2,false,1);
        fly(BAT,61+15*sin(t*.77f),235+12*sin(t*2.6f),73,t*2.7f,true,1);
        embers(scroll);
    }
    void obstacle(boolean high,float x,float y,float scale,int alpha){
        if(!high){
            a.oval(x,y,53*scale,10*scale,0x7a44162d);
            sprite(ROCK,x,y+3*scale,98*scale,1);
            glow(x+24*scale,y-52*scale,scale*(15+5*sin(a.time*6)),.8f);
            for(int i=0;i<4;i++){
                float f=(a.time*1.22f+i*.27f)%1;
                spark(x+(i*17-26+4*sin(a.time*4+i))*scale,y-(75+24*f)*scale,3*scale*(1-f));
            }
            return;
        }
        // Brass-bound obsidian beam. Fade as a unit when the fox passes under it.
        Canvas c=a.c;
        c.save();c.translate(x,y);c.scale(scale,scale);
        if(alpha<255)c.saveLayerAlpha(-144,-157,144,12,alpha);
        a.oval(0,0,85,7,0x673e193c);
        c.translate(0,-101+sin(a.time*3.2f)*2.8f);
        a.rect(0,0,194,48,11,IRON);
        a.rect(0,0,188,41,8,BRASS);
        a.rect(0,-1,184,36,7,SUN);
        a.rect(0,0,180,30,6,0xff8a1b32);
        a.rect(0,-4,179,20,5,0xffe94019);
        for(int i=-2;i<=2;i++){
            float dx=i*29,dy=1+sin(a.time*7)*1.7f;
            a.line(dx-9,dy-5,dx,dy+4,6,0xfffff6b7);
            a.line(dx,dy+4,dx+9,dy-5,6,0xfffff6b7);
        }
        for(int side=-1;side<=1;side+=2){
            a.rect(side*80,0,12,49,3,IRON);
            a.rect(side*80,-2,8,43,3,SUN);
            sprite(SEAL,side*99,28,57,1);
        }
        if(alpha<255)c.restore();
        c.restore();
    }
    void gate(Runner.Gate gate,float x,float y,float k){
        float open=gate.open?Math.min(1,gate.crossing*3):0;
        float span=145+open*60;
        int edge=gate.open?0xff107c96:BRASS, light=gate.open?0xff5bfddd:SUN;
        Canvas c=a.c;
        c.save();c.translate(x,y);c.scale(k,k);
        for(int side=-1;side<=1;side+=2){
            float u=side*span;
            a.oval(u,0,42,8,0x6a30172e);
            a.rect(u,-76,38,156,8,IRON);
            a.rect(u,-76,27,148,5,0xff62425c);
            a.rect(u,-76,10,144,4,edge);
            a.rect(u,-76,5,144,3,light);
            for(int j=0;j<3;j++){
                a.rect(u,-21-j*57,45,15,4,edge);
                a.rect(u,-24-j*57,45,8,3,light);
            }
            sprite(gate.open?ICE:RUBY,u,2,63,1);
            if(!gate.open)glow(u,-203,54+8*sin(a.time*6),.85f);
            sprite(gate.open?ICE:TORCH,u,-136,68,1);
            if(open<1){
                float mid=u*(1+open)*.5f,len=span*(1-open);
                a.rect(mid,-90,len+1,36,4,IRON);
                a.rect(mid,-91,len+1,27,3,edge);
                a.rect(mid,-93,len+1,19,2,light);
                a.rect(mid,-98,len+1,5,2,WHITE);
                for(int j=-1;j<=1;j++)
                    a.sparkle(mid+j*len*.27f,-90,10*(1-open),WHITE);
            }
        }
        if(!gate.open){
            float h=-113+sin(a.time*3)*4;
            glow(0,h,83,.78f);
            a.oval(0,h,47,47,IRON);
            sprite(SEAL,0,h+52,105,1);
            a.sparkle(-20,h-23,12+6*sin(a.time*5),WHITE);
        }
        c.restore();
    }
}
