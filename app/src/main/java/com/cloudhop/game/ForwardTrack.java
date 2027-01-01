package com.cloudhop.game;

import android.graphics.Rect;
import static com.cloudhop.game.Art.*;

/** Forward-facing camera. All distances including scenery are in Runner course units. */
final class ForwardTrack {
    private static final Rect[] FRAMES={
        new Rect(44,4,367,432), new Rect(486,7,802,432),
        new Rect(925,8,1240,432),new Rect(1366,7,1683,432),
        new Rect(36,445,382,828),new Rect(477,548,834,857),
        new Rect(926,467,1251,867),new Rect(1368,454,1682,874)};
    private final Art a;
    private final Meadow meadow;
    private float horizon, feet, center, unit, road;
    ForwardTrack(Art art){a=art;meadow=new Meadow(art);}
    private float depth(float z){return TrackProjection.depth(z);}
    private float ground(float k){return horizon+(feet-horizon)*k;}

    void world(float height,float distance){
        horizon=height*a.surface().horizon;
        feet=height*.805f;
        center=a.w*.5f;
        unit=.62f;
        road=a.w*TrackProjection.HALF_ROAD/233;
        if(a.world!=null){
            a.world.race(height,horizon,feet,distance);
            return;
        }
        a.meadow().race(height,horizon,feet,distance);
        // A different phase per bank keeps the passing flora asymmetrical.
        float interval=122;
        int first=(int)(distance/interval);
        for(int i=19;i>=-2;i--){
            float z=i*interval-distance%interval;
            if(z < -174)continue;
            float k=depth(z),y=ground(k);
            int n=first+i;
            if(k<1.4f)stones(n,k,y);
            for(int side=-1;side<=1;side+=2){
                float bank=depth(z+(side==1?42:0));
                float x=center+side*(262+10*sin(n*5.2f))*bank*road;
                float width=(67+21*sin(n*71f+side))*bank;
                if(n%3!=0)a.bush(x,ground(bank),width);
                if(n%3==0)post(side,bank,ground(bank));
            }
        }
        meadow.play(distance,horizon,feet);
        for(int i=0;i<34;i++){
            float x=(48+i*133.5f+a.time*12)%(a.w+40)-20;
            float y=horizon-53+sin(i*32.3f)*154+16*sin(i+a.time);
            float radius=3+2*sin(i*2+a.time*2.5f);
            if(i%3==0)a.sparkle(x,y,2*radius,0xcfffffdb);
            else a.oval(x,y,radius,radius,0x9bfffcbd);
        }
    }
    private void post(int side,float k,float y){
        float x=center+side*233*k*road;
        k*=.59f;
        a.oval(x,y,24*k,6*k,0x484f4329);
        a.rect(x,y-35*k,20*k,74*k,5*k,0xff9c502c);
        a.rect(x-side*4*k,y-37*k,11*k,68*k,4*k,0xffdc8b48);
        a.rect(x,y-61*k,22*k,12*k,2*k,0xfffff2be);
        a.rect(x,y-48*k,22*k,13*k,1*k,0xffeb5335);
        a.oval(x,y-73*k,12*k,5*k,0xff753d2a);
        a.oval(x,y-76*k,12*k,5*k,0xffffd98a);
    }
    private void stones(int n,float k,float y){
        for(int i=0;i<5;i++){
            float x=center+sin(7.13f*n+2.1f*i)*175*k*road;
            float cy=y+sin(3.14f*n+i*47)*15*k*k;
            float r=(9+5*sin(i+2.37f*n))*k*.62f;
            a.oval(x,cy,r,3*k*k,0x43bd7130);
            a.oval(x,cy-2*k*k,r,2.5f*k*k,0x9bfff3ba);
        }
        if(n%3==0)for(int i=0;i<2;i++){
            float cy=y+i*11*k*k;
            for(int side=-1;side<=1;side+=2)
                a.line(center,cy,center+side*32*k,cy+9*k*k,4*k,0x83fff9da);
        }
    }
    void readyFox(){
        float s=.55f;
        a.oval(center,feet,77*s,15*s,a.world==null?0x58925c33:a.world.idleShadow);
        fox(7,center-14*s,feet,145*s,(191+3*sin(a.time*3))*s);
    }
    private void fox(int frame,float x,float base,float width,float height){
        a.rear(FRAMES[frame],x,base,width,height);
        if(a.world!=null)a.world.gear.back(frame,x,base,width,height);
    }
    private void gate(Runner.Gate g){
        if(g.z<=-211)return;
        float k=depth(g.z), y=ground(k),size=k*unit;
        if(g.move==Move.DUCK||g.move==Move.JUMP){
            boolean high=g.move==Move.DUCK;
            if(high)a.obstacle(true,center,y,1.81f*size,Math.min(255,Math.round((211+g.z)*1.75f)));
            else for(int side=-1;side<=1;side+=2)
                a.obstacle(false,center+side*55*size,y,1.44f*size);
            if(!g.open){
                float my=y-(high?248:122)*size-27+3*sin(a.time*5);
                a.oval(center,my,19,19,WHITE);
                a.oval(center,my,16,16,high?SEA:GOLD);
                a.arrow(center,my,12,!high,high?WHITE:INK);
            }
            return;
        }
        if(a.world!=null){
            a.world.gate(g,center,y,k);
            return;
        }
        // The ribbon retreats to each post as the matching pose opens a gate.
        float open=g.open?Math.min(1,g.crossing*3):0;
        float spread=145+60*open;
        a.c.save();
        a.c.translate(center,y);
        a.c.scale(k,k);
        for(int sign=-1;sign<=1;sign+=2){
            float x=sign*spread;
            int ink=g.open?0xff018e77:0xff0f6798;
            int light=g.open?0xff44f29d:0xff31daec;
            a.oval(x,0,30,6,0x66533229);
            a.rect(x,-81,22,166,8,ink);
            a.rect(x-3,-85,11,157,6,light);
            for(int j=0;j<3;j++){
                a.rect(x,-20-58*j,29,14,4,0xffc57929);
                a.rect(x,-24-58*j,29,10,4,GOLD);
            }
            a.oval(x,-164,20,20,0xffb95f18);
            a.oval(x,-167,18,18,GOLD);
            a.oval(x-5,-174,6,5,WHITE);
            a.sparkle(x,-168,24+6*sin(a.time*4),0xbffafccd);
            if(open<1){
                float mid=x*(1+open)*.5f,len=spread*(1-open);
                a.rect(mid,-78,len+2,37,3,ink);
                a.rect(mid,-82,len+2,31,3,light);
                a.rect(mid,-92,len+2,5,1,WHITE);
                for(int j=0;j<3;j++)
                    a.sparkle(mid+len*(j-1)*.31f,-79,10*(1-open),WHITE);
            }
        }
        if(!g.open){
            float my=-143+5*sin(a.time*4);
            a.oval(0,my+4,45,45,INK);
            a.oval(0,my,45,45,WHITE);
            a.oval(0,my,39,39,0xffffbf18);
            a.oval(0,my-2,34,34,0xffffdf52);
            a.sparkle(0,my,29,0xfff48814);
            a.sparkle(0,my-2,22,WHITE);
        }
        a.c.restore();
    }
    void race(Runner r,boolean running,boolean hit,float impact,float pop){
        a.c.save();
        if(hit&&impact<.25f)a.c.translate(11*sin(impact*76)*(1-impact*4),0);
        Runner.Gate g=r.gate;
        if(g.z>=0||g.move!=Move.DUCK)gate(g);
        boolean jumping=r.flight>0;
        float t=r.stride;
        float bounce=4*(1-sin(t*3.14159f+1.57f));
        float lift=(hit?sin(Math.min(1,impact/.49f)*3.14159f)*83:
                jumping?r.height*1.18f:r.ducking()?0:bounce)*unit;
        float x=center+(jumping||hit||r.ducking()?0:sin(t*1.5708f)*5);
        a.oval(center,feet,unit*(74-lift*.13f),unit*16,a.world==null?0x46935a27:a.world.softShadow);
        a.oval(center,feet,unit*(51-lift*.14f),unit*9,a.world==null?0x3c904522:a.world.contactShadow);
        if(running&&!jumping&&!g.waiting())for(int i=0;i<12;i++){
            float f=(t*.19f+i/12f)%1;
            int side=i%2==0?1:-1;
            float radius=(1-f)*(i%3==0?15:9)*unit;
            float px=center+side*(26+59*f)*unit;
            if(a.world!=null)a.world.step(px,feet,unit,radius,f,i);
            else a.oval(px,feet+f*(66+20*sin(i))*unit,radius,radius*.72f,0xbafff2bc);
        }
        int frame=hit?6:jumping?4:r.ducking()?5:(int)t%4;
        float fh=(frame==5?101:frame==6?151:frame==4?174:184)*unit;
        float fw=(frame==5?163:frame==4?157:frame==6?150:138)*unit;
        if(!running&&!jumping&&!r.ducking()&&!hit)readyFox();
        else fox(frame,x-11*unit,feet+4*unit-lift,fw,fh);
        if(g.z<0&&g.move==Move.DUCK)gate(g);
        if(hit){
            for(int i=0;i<4;i++)
                a.sparkle(center+sin(a.time*5+1.57f*i)*82,feet-fh-lift-22+sin(a.time*5+i)*15,18,GOLD);
        }else if(pop>0){
            float f=1-pop/.72f;
            a.headline("+1",center+94,feet-fh-22-85*f,48,0xffe8790f);
            for(int i=0;i<10;i++)
                a.sparkle(center+sin(i*.628f)*(72+f*112),feet-96+sin(1.57f+i*.628f)*(83+81*f),20*(1-f),i%2==0?WHITE:GOLD);
        }
        a.c.restore();
    }
}
