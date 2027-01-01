package com.cloudhop.game;

import android.graphics.*;
import static com.cloudhop.game.Art.*;

/** The floor and reef use course distance. Currents, light and swimmers use wall time. */
final class SeaWorld extends TrackWorld {
    private static final Rect CLOWN=new Rect(38,39,369,306), TANG=new Rect(402,52,742,294),
        TURTLE=new Rect(765,34,1128,300), JELLY=new Rect(1149,29,1496,316),
        CRAB=new Rect(27,354,358,617), PEARL=new Rect(400,330,737,625),
        CHEST=new Rect(771,352,1115,614), STAR=new Rect(1150,338,1503,615),
        CORAL=new Rect(20,641,362,989), KELP=new Rect(410,636,719,979),
        FAN=new Rect(734,642,1094,975), ROCK=new Rect(1108,681,1514,973);
    private static final Rect[] REEF={ROCK,CORAL,KELP,FAN,ROCK,KELP,CORAL,FAN};
    private static final Rect[] TREASURES={STAR,CRAB,PEARL,STAR,CRAB};
    private static final Rect SAND=new Rect(448,415,790,571);
    private final Bitmap lagoon,floor;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path ray=new Path(),beach=new Path();
    private final Shader beam=new LinearGradient(0,0,0,370,
        new int[]{0x72fff9bd,0x2bd7fffb,0x00a6ffff},null,Shader.TileMode.CLAMP);
    private final Shader haze=new LinearGradient(0,-27,0,19,
        new int[]{0x0034b8cc,0xbb35d3d9,0x0034b8cc},null,Shader.TileMode.CLAMP);
    private final Shader rim=new LinearGradient(0,395,0,540,
        new int[]{0x74fffdda,0x00fceba5,0x98026291},null,Shader.TileMode.CLAMP);

    SeaWorld(Art art,Bitmap water,Bitmap atlas,Bitmap tile){
        super(art,TrackProjection.Surface.OCEAN,atlas,tile,new DiveGear(art),
            0x4b0b5676,0x54004f71,0x4b156c8d,0x4712527c);
        lagoon=water;floor=tile;
        ray.moveTo(-3,0);ray.lineTo(4,0);ray.lineTo(53,355);ray.lineTo(-31,355);ray.close();
    }
    void step(float x,float feet,float unit,float radius,float fraction,int index){
        bubble(x,feet+7-fraction*(18+10*sin(index)),radius*.76f,.65f);
    }
    private void backdrop(float horizon,float distance){
        float t=a.time;
        float width=a.w*(1.045f+.029f*sin(distance*.00054f+.27f));
        float shift=(width-a.w)*.4f*sin(distance*.0007f+t*.069f);
        float height=horizon+6+(width-a.w)*.16f;
        a.image(lagoon,null,a.w*.5f+shift,horizon-height*.5f+3,width,height);
        // Refracted shafts fan away from the sun, drifting at different speeds.
        float source=a.w*.5f+shift-width*.22f;
        Canvas c=a.c;
        c.save();
        c.clipRect(0,0,a.w,horizon+18);
        paint.setShader(beam);
        for(int i=0;i<7;i++){
            c.save();
            c.translate(source+17*(i-3),0);
            c.rotate(53-i*18+sin(t*.43f+i*1.2f)*3);
            c.scale(.21f+.14f*(i%3),1.16f);
            paint.setAlpha(91+Math.round(49*sin(i*11+t*.62f)));
            c.drawPath(ray,paint);
            c.restore();
        }
        paint.setShader(null);
        c.restore();
    }
    void bubble(float x,float y,float r,float opacity){
        if(r<.8f||opacity<=0)return;
        int alpha=(int)(clamp(opacity)*255);
        a.oval(x,y,r,r,((alpha/6)<<24)|0x69eeff);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(.72f,r*.106f));
        paint.setColor(((alpha*2/3)<<24)|0xaffaff);
        a.c.drawCircle(x,y,r,paint);
        paint.setStyle(Paint.Style.FILL);
        a.oval(x-r*.32f,y-r*.41f,r*.26f,r*.195f,(alpha<<24)|0xfaffff);
        if(r>4)a.oval(x+r*.39f,y+r*.53f,r*.15f,r*.08f,(alpha<<24)|0xcafffd);
    }
    private void drift(float distance){
        float t=a.time;
        for(int i=0;i<44;i++){
            float f=(i*.618f+t*(.048f+i%7*.008f)+distance*.000034f)%1;
            float y=545-580*f;
            float x=a.w*((i*.351f+.066f)%1)+13*sin(t*.82f+i*2.77f)+22*f;
            float opacity=clamp(f*6)*clamp((1-f)*6);
            if(i%3==0){
                float r=4+i%8;
                bubble(x,y,r,opacity*.81f);
                bubble(x+8,y+1.9f*r,r*.42f,opacity*.73f);
            }else if(i%5==0){
                a.sparkle(x,y,3+2*sin(t*2+i),0xabebffff);
            }else a.oval(x,y,1.6f,1.6f,0x89ffffff);
        }
    }
    private void animal(Rect src,float x,float y,float size,boolean right,float phase,float opacity){
        Canvas c=a.c;
        c.save();c.translate(x,y);
        if(right)c.scale(-1,1);
        c.rotate(5*sin(phase));
        float h=size*src.height()/src.width();
        spriteLocal(src,0,0,size,h,opacity);
        c.restore();
    }
    private void shoal(float y,float distance){
        float t=a.time;
        for(int school=0;school<2;school++){
            boolean right=school==1;
            float span=a.w+236;
            float lead=(span*(right?.37f:.24f)+t*(31+school*12)+distance*.039f)%span;
            for(int i=0;i<5;i++){
                float phase=t*2.35f-i*.72f+school;
                float x=lead-58-(i+1)/2*29;
                float v=y+school*45+(i%2==0?1:-1)*i*5+sin(phase*.61f)*8;
                animal(right?TANG:CLOWN,right?x:a.w-x,v,27-2*i,right,phase,.8f);
            }
        }
    }
    private void swimmers(float h,float distance){
        float t=a.time;
        for(int side=-1;side<=1;side+=2){
            // Travel in from beyond each edge and recede before entering the lane.
            float phase=side<0?.29f:.46f;
            float period=side<0?12:16;
            float cycle=phase+t/period+distance/14600;
            int turn=(int)cycle;
            float f=cycle-turn;
            float x=a.w*(.5f+side*(.63f-f*.49f));
            float y=h+24+18*sin(t*1.1f+side*2)-f*43;
            float k=1.38f-.84f*f;
            boolean turtle=(turn&1)==(side==1?0:1);
            if(side>0&&turtle)y=h-47+13*sin(t*1.1f+.6f)-f*16;
            Rect src=turtle?TURTLE:side>0?TANG:CLOWN;
            float scale=(turtle?82:56)*k;
            float opacity=clamp((.96f-f)*5);
            animal(src,x,y,scale,side<0,t*1.6f+side,opacity);
            if(!turtle)animal(src,x+side*(scale*.83f),y+scale*.56f,scale*.65f,side<0,t*1.8f,opacity);
        }
        float f=(.08f+t*.052f+distance*.000043f)%1;
        animal(JELLY,a.w*(.824f+.047f*sin(t*.61f)),h+92-319*f+6*sin(t*2.4f),48,
            false,t*.7f,clamp(f*6)*clamp((1-f)*5)*.84f);
    }
    // Pass the tall reefs first, then the low shell beds right beside the track.
    private void reef(float horizon,float feet,float distance){
        for(int side=-1;side<=1;side+=2){
            float slide=distance+(side>0?176:0);
            int offset=(int)(slide/490);
            for(int i=12;i>=0;i--){
                float z=i*490-slide%490;
                if(z < -120)continue;
                float k=960/(960+z);
                int n=i+offset+(side>0?0:4);
                float x=a.w*(.5f+side*.60f*k);
                float y=horizon+(feet-horizon)*k*.28f;
                float size=k*(105+26*sin(n*7.3f));
                sprite(REEF[n%8],x,y,size,clamp((5850-z)/1100)*(.20f+.65f*k));
            }
            float spacing=224,travel=distance+(side>0?116:31);
            int first=(int)(travel/spacing);
            for(int i=13;i>=-1;i--){
                float z=i*spacing-travel%spacing;
                if(z < -180)continue;
                int n=first+i+(side>0?4:8);
                float k=TrackProjection.depth(z),y=horizon+(feet-horizon)*k;
                float alpha=clamp((2750-z)/770)*clamp(.29f+k*1.08f);
                float x=a.w*(.5f+side*k*(.421f+.057f*sin(n*3.77f)));
                float size=(138+32*sin(n*1.43f))*k;
                if(x+size*.5f>=0&&x-size*.5f<=a.w){
                    a.oval(x,y,size*.43f,size*.074f,0x36226589);
                    sprite(REEF[n%8],x,y+2,size,alpha);
                }
                float inner=a.w*(.5f+side*k*(.277f+.016f*sin(n*3.09f)));
                if(n%2==0){
                    Rect item=TREASURES[(n/2)%TREASURES.length];
                    if(item==CRAB)inner+=k*11*sin(a.time*3+n);
                    float width=k*(item==STAR?48:77);
                    a.oval(inner,y,width*.49f,width*.08f,0x361a5083);
                    sprite(item,inner,y+1,width,alpha);
                    if(item==PEARL)a.sparkle(inner-width*.09f,y-width*.38f,k*(7+3*sin(a.time*4)),0xddffffff);
                }else{
                    sprite(n%4==3?KELP:FAN,inner,y,65*k,alpha);
                }
                // Luminous pearls mark the two lane edges.
                float marker=a.w*(.5f+side*k*.19f);
                a.oval(marker,y,12*k,4*k,0x5641737e);
                a.oval(marker,y-6*k,8*k,8*k,0xff2998b5);
                a.oval(marker,y-8*k,7*k,6*k,0xffffd68b);
                a.oval(marker-k,y-10*k,5*k,4*k,0xfffffce3);
            }
        }
    }

    void race(float height,float horizon,float feet,float distance){
        backdrop(horizon,distance);
        ground.draw(a.c,a.w,horizon,feet,height,distance);
        a.c.save();
        a.c.translate(0,horizon);
        paint.setAlpha(255);paint.setShader(haze);
        a.c.drawRect(0,-27,a.w,19,paint);
        paint.setShader(null);
        a.c.restore();
        reef(horizon,feet,distance);
        shoal(horizon*.72f,distance);
        swimmers(horizon,distance);
        drift(distance);
    }

    void menu(float scroll){
        float w=a.w,t=a.time;
        backdrop(428,scroll);
        shoal(181,scroll);
        for(int side=-1;side<=1;side+=2){
            float x=side<0?22:w-35;
            sprite(CORAL,x,423,side>0?128:175,1);
            sprite(KELP,x-side*68,428,93,1);
            sprite(FAN,x-side*133,422,89,1);
        }
        // A scalloped shelf of rippled sand for the fox to stand on.
        beach.rewind();beach.moveTo(0,402);
        for(int i=0;i<8;i++)beach.quadTo((i+.5f)*w/8,390+(i%2)*19,(i+1)*w/8,402);
        beach.lineTo(w,540);beach.lineTo(0,540);beach.close();
        a.c.save();
        a.c.clipPath(beach);
        for(int i=0;i*338<w;i++){
            float x=(i+.5f)*338;
            a.c.save();
            if((i&1)!=0)a.c.scale(-1,1,x,0);
            a.image(floor,SAND,x,465,340,156);
            a.c.restore();
        }
        paint.setShader(rim);paint.setAlpha(255);
        a.c.drawRect(0,389,w,540,paint);
        paint.setShader(null);
        a.c.restore();
        sprite(ROCK,23,493,171,1);
        sprite(STAR,w*.11f,515,72,1);
        sprite(ROCK,w-61,498,196,1);
        sprite(PEARL,w-88,513,113,1);
        sprite(CRAB,w-56+11*sin(t*1.1f),414,65,1);
        sprite(FAN,w-8,565,114,1);
        sprite(KELP,13,571,110,1);
        float phase=t*.86f;
        animal(TURTLE,w-64+7*sin(phase*.64f),263+9*sin(phase),94,false,phase,1);
        animal(JELLY,51+14*sin(phase),229+23*sin(phase*1.25f),72,true,phase,.93f);
        animal(CLOWN,79+12*sin(phase*.83f),288+12*sin(phase),55,true,phase*2,1);
        animal(TANG,w-159+9*sin(phase*.63f),378+2*sin(phase),39,false,phase*2,1);
        drift(scroll);
    }

    void obstacle(boolean high,float x,float y,float scale,int alpha){
        if(!high){
            a.oval(x,y,53*scale,10*scale,0x57144459);
            sprite(CHEST,x,y+3*scale,105*scale,1);
            a.sparkle(x-26*scale,y-57*scale,(6+3*sin(a.time*4))*scale,WHITE);
            return;
        }
        // A floating striped dive bar with gold fittings and two pearl clasps.
        Canvas c=a.c;
        c.save();c.translate(x,y);
        c.scale(scale,scale);
        if(alpha<255)c.saveLayerAlpha(-130,-151,130,12,alpha);
        a.oval(0,0,83,7,0x5117476c);
        c.translate(0,-100+sin(a.time*2.9f)*3);
        a.rect(0,0,188,43,14,0xff642b43);
        a.rect(0,0,184,39,12,0xffffc938);
        a.rect(0,0,176,32,8,0xffc32f50);
        a.rect(0,-3,176,24,8,0xfffe6643);
        for(int i=-2;i<=2;i++){
            float dx=i*30;
            a.line(dx-8,-4,dx,4,5,0xfffffbe3);
            a.line(dx,4,dx+8,-4,5,0xfffffbe3);
        }
        a.rect(0,-12,150,3,2,0x82fffdf3);
        for(int side=-1;side<=1;side+=2){
            a.rect(side*82,0,13,43,5,0xffa35228);
            a.rect(side*82,-2,10,38,5,0xffffce35);
            spriteLocal(PEARL,side*96,-1,53,45,1);
        }
        if(alpha<255)c.restore();
        c.restore();
    }
    void gate(Runner.Gate gate,float x,float y,float k){
        float open=gate.open?Math.min(1,gate.crossing*3):0;
        float span=145+open*60;
        a.c.save();a.c.translate(x,y);a.c.scale(k,k);
        for(int side=-1;side<=1;side+=2){
            float u=side*span;
            a.oval(u,0,36,8,0x44195c76);
            a.rect(u,-76,27,156,10,0xff47427f);
            a.rect(u,-76,20,151,9,gate.open?0xff24e4be:0xff8464ef);
            a.rect(u-5,-76,4,138,3,0x92abfbff);
            for(int j=0;j<3;j++){
                a.rect(u,-29-j*55,32,13,6,0xffaf5d1f);
                a.rect(u,-32-j*55,32,9,5,GOLD);
            }
            spriteLocal(side==1?CORAL:FAN,u, -26,66,62,1);
            spriteLocal(PEARL,u,-169,80,69,1);
            if(open<1){
                float mid=u*(1+open)*.5f,len=span*(1-open);
                a.rect(mid,-81,len+1,28,5,0xff265e91);
                a.rect(mid,-83,len+1,21,4,0xff10cbdc);
                for(int n=0;n<5;n++){
                    float bx=mid+(n-2)*len/5;
                    a.oval(bx,-83,7*(1-open),7*(1-open),WHITE);
                }
            }
        }
        if(!gate.open){
            float my=-131+6*sin(a.time*3);
            a.oval(0,my,51,51,0xff295582);
            a.oval(0,my,46,46,0xffd0ffff);
            spriteLocal(STAR,0,my,86,67,1);
        }
        a.c.restore();
    }
}
