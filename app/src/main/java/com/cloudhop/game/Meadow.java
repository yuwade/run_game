package com.cloudhop.game;

import android.graphics.Rect;
import static com.cloudhop.game.Art.sin;

/** Small non-colliding vignettes placed on the grass beyond the road edges. */
final class Meadow {
    private static final Rect[] POSES={
        new Rect(69,6,321,350), new Rect(396,86,688,344),
        new Rect(732,51,1078,302), new Rect(1120,71,1420,346),
        new Rect(31,364,305,701), new Rect(369,429,699,691),
        new Rect(716,366,1089,653), new Rect(1120,379,1438,690),
        new Rect(48,730,313,1067), new Rect(397,729,666,1063),
        new Rect(742,724,1052,1065), new Rect(1112,815,1426,1056)};
    private final Art a;
    Meadow(Art art){a=art;}

    void play(float scroll,float horizon,float feet){
        // Groups pass at different depths on each bank. Their motion is independent
        // of the player so the field also stays alive while waiting for a partner.
        for(int side=-1;side<=1;side+=2){
            float travel=scroll*.43f+(side==1?72:0);
            int index=(int)(travel/1020);
            for(int i=2;i>=-1;i--){
                int n=index+i;
                float z=160+i*1020-travel%1020;
                if(z < -405 || z>2150)continue;
                float k=870/(870+z);
                float fade=Math.min(1,(2150-z)/380);
                float size=k*fade*Math.min(1.04f,a.w/1120);
                float x=a.w*.5f+side*.347f*a.w*k;
                // The banks rise a little along the foreground. Keep paws clear of
                // the practice controls as the nearest animals move out of view.
                float plane=Math.min(k,1.018f);
                float y=horizon+(feet-horizon)*plane;
                if(x < -135 || x>a.w+135)continue;
                float phase=a.time+13.72f+n*3.75f+(side>0?.62f:0);
                int kind=Math.floorMod(n+(side>0?1:0),3);
                a.c.save();
                a.c.translate(x,y);
                // Local positive x always points toward the track.
                a.c.scale(-side*size,size);
                if(kind==0)rabbit(phase);
                else if(kind==1)puppy(phase);
                else ducks(phase);
                a.c.restore();
            }
        }
    }

    private void critter(int frame,float x,float y,float lift,float size,boolean right){
        float radius=size*(130-lift);
        a.oval(x,y,radius,26*size,0x4c395418);
        a.oval(x,y,radius*.62f,13*size,0x38384312);
        a.friend(POSES[frame],x,y+2-lift,size,right);
    }
    // Two hops, a still moment to watch the butterfly, then a turn.
    private void rabbit(float t){
        float sweep=t%4.8f;
        boolean right=sweep<2.4f;
        float p=sweep%2.4f;
        float step=p%.75f;
        boolean hopping=p<1.5f;
        float airborne=Math.min(1,Math.max(0,(step-.12f)/.47f));
        float lift=hopping?4*airborne*(1-airborne)*36:0;
        float advance=hopping?((p<.75f?0:1)+airborne)*54:108;
        float x=(advance-54)*(right?1:-1);
        int f=!hopping?0:step<.12f?1:step<.49f?2:step<.64f?3:1;
        critter(f,x,0,lift,.244f,right);
        butterfly(82*sin(t*1.309f-.24f),-97+13*sin(t*6.1f),t,1.08f);
    }
    private void butterfly(float x,float y,float t,float size){
        float spread=(.27f+.73f*Math.abs(sin(t*13)))*size;
        for(int s=-1;s<=1;s+=2){
            a.oval(x+s*7*spread,y-3*size,7*spread,7*size,0xff96358c);
            a.oval(x+s*7*spread,y-4*size,6*spread,5*size,0xffff75c1);
            a.oval(x+s*5*spread,y+5*size,5*spread,4*size,0xffd64194);
            a.oval(x+s*9*spread,y-5*size,2*spread,2*size,0xffffe8d9);
        }
        a.line(x,y-4*size,x,y+5*size,2.5f*size,0xff542740);
    }
    private void puppy(float t){
        float phase=t%4;
        boolean right=phase<2;
        float p=phase%2;
        float dir=right?1:-1;
        float run=Math.min(1,Math.max(0,(p-.23f)/1.25f));
        float x=dir*(run*130-65);
        float stride=(run*3)%1;
        int f=p<.23f?5:p>1.62f?4:p>=1.48f?5:stride<.56f?6:7;
        float lift=run<1?18*sin(stride*3.141593f):0;
        critter(f,x,0,lift,.254f,right);
        // The ball makes three progressively smaller arcs after each nose tap.
        float u=Math.min(1,p/1.46f);
        float arc=(u*3)%1;
        float bx=dir*(u*130-65+58*sin(p*1.5707963f));
        float by=-14-4*arc*(1-arc)*(42-31*u);
        a.oval(bx,9,15,4,0x5148692c);
        a.c.save();a.c.translate(bx,by+9);a.c.rotate((bx+65)*3.82f);
        a.oval(0,0,15,15,0xff953232);
        a.oval(0,-1,14,14,0xfff63e45);
        a.line(-11,0,11,0,6,0xffffefbe);
        a.oval(-6,-7,3,2,0xffffffff);
        a.c.restore();
    }
    private void ducks(float t){
        for(int i=0;i<3;i++){
            float p=t-i*.18f;
            boolean right=sin(p*1.55f+1.57f)>0;
            float x=37*sin(p*1.55f)+50*(i-1);
            float step=(p*2.9f)%1;
            boolean stop=sin(p*1.55f)>.84f;
            int f=stop?11:step<.33f?8:step<.7f?9:10;
            critter(f,x,(i%2)*13,stop?0:8*sin(step*3.141593f),i==1?.176f:.145f,right);
        }
    }
}
