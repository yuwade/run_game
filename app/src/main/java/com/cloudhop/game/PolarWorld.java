package com.cloudhop.game;

import android.graphics.*;
import static com.cloudhop.game.Art.*;

/** A snowy crossing above a frozen fjord, with independent wind and wildlife. */
final class PolarWorld extends TrackWorld {
    private static final Rect PENGUIN=new Rect(28,10,361,336), BEAR=new Rect(403,4,712,336),
        SEAL=new Rect(762,56,1135,323), OWL=new Rect(1159,42,1524,321),
        ICE=new Rect(45,361,339,653), TEAL=new Rect(419,345,721,655),
        LILAC=new Rect(794,370,1108,648), MEDAL=new Rect(1193,365,1490,659),
        BERG=new Rect(13,697,370,1007), IGLOO=new Rect(384,682,755,1002),
        FIR=new Rect(797,676,1117,1009), LAMP=new Rect(1225,678,1456,1017);
    private static final Rect SNOW=new Rect(425,333,825,507);
    private static final Rect[] OUTER={FIR,IGLOO,TEAL,FIR,BERG,FIR,LILAC,IGLOO,FIR,TEAL};
    private static final Rect[] INNER={PENGUIN,LAMP,LILAC,SEAL,TEAL,LAMP,BEAR,FIR,LILAC,LAMP};
    private static final int INDIGO=0xff182d71, RASPBERRY=0xffb51548, BRASS=0xffc56822;
    private final Bitmap sky,ice;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path ribbon=new Path(),drift=new Path();
    private final Shader light=new LinearGradient(0,-125,0,0,
        new int[]{0x0009b6e2,0x264ef9db,0x76a8ffcc},null,Shader.TileMode.CLAMP);
    private final Shader glow=new RadialGradient(0,0,1,
        new int[]{0xfffffecd,0xc7ffdc68,0x66ffad4e,0x00ff9021},null,Shader.TileMode.CLAMP);
    private final Shader mist=new LinearGradient(0,-17,0,32,
        new int[]{0x00f7faff,0xabe2f9ff,0x00a4e3fe},null,Shader.TileMode.CLAMP);
    private final Shader bank=new LinearGradient(0,377,0,540,
        new int[]{0x80ffffff,0x00dafbff,0x997db4ff},null,Shader.TileMode.CLAMP);

    PolarWorld(Art art,Bitmap backdrop,Bitmap sprites,Bitmap tile){
        super(art,TrackProjection.Surface.POLAR,sprites,tile,new PolarGear(art),
            0x575578c4,0x5d3168bb,0x49366abb,0x4a235298);
        sky=backdrop;ice=tile;
    }
    private void shine(float x,float y,float radius,float opacity){
        if(radius<=.5f)return;
        Canvas c=a.c;
        c.save();c.translate(x,y);c.scale(radius,radius);
        paint.setShader(glow);paint.setAlpha((int)(255*clamp(opacity)));
        c.drawCircle(0,0,1,paint);
        paint.setShader(null);c.restore();
    }
    private void sky(float bottom,float distance,boolean menu){
        float t=a.time;
        // The crescent fits between the current action and the sound controls.
        float w=a.w*(1.18f+.018f*sin(distance*.00079f));
        float x=a.w*.75f-33+6*sin(t*.092f+distance*.00053f)-w*.75f;
        float h=bottom*(1.079f+.013f*sin(distance*.00071f));
        Canvas c=a.c;
        c.save();
        if(menu)c.scale(-1,1,a.w*.5f,0);
        a.image(sky,null,x+w*.5f,bottom+2-h*.5f,w,h);
        // Bands of light move independently from the mountain silhouettes.
        c.save();c.translate(0,bottom*.41f);
        c.scale(a.w/960,bottom/253);
        paint.setShader(light);
        for(int i=0;i<2;i++){
            float phase=t*.43f+i*3.2f;
            float u=35*sin(phase);
            ribbon.rewind();ribbon.moveTo(-28,-164);
            ribbon.lineTo(-28,-80+u*.5f);
            ribbon.cubicTo(90,-14+u,308+2*u,-20,241+u,18);
            ribbon.cubicTo(344+u,-22,521,23+u*.39f,643-u,-41);
            ribbon.cubicTo(744,-97+u,924+u,-34,980,-83);
            ribbon.lineTo(980,-164);ribbon.close();
            paint.setAlpha(73+(int)(36*sin(phase)));
            c.drawPath(ribbon,paint);
            c.translate(25,-31);
        }
        paint.setShader(null);c.restore();
        for(int i=0;i<18;i++){
            float f=sin(t*(1.5f+i%4*.38f)+i*2.5f);
            if(f>0)a.sparkle(x+w*(.03f+(i*.617f)%.89f),bottom-h*(.5f+i*31%42*.01f),f*(i%4==0?7:4),0xe7fffffe);
        }
        c.restore();
    }
    private void snow(float distance){
        float t=a.time;
        for(int i=0;i<70;i++){
            float near=(i%7+1)/7f;
            float u=(i*.3461f+t*(.042f+near*.072f)+distance*.000056f*near)%1;
            float x=(i*293.7f+t*(10+9*near)+19*sin(t*.71f+i)+27)%(a.w+48)-24;
            float y=u*574-17;
            // Leave the approach to the gate and the fox silhouette unobstructed.
            if(y>149&&Math.abs(x-a.w*.5f)<a.w*.16f)continue;
            float r=near*(2.9f+.66f*sin(t*1.8f+i));
            if(i%11==0){
                a.sparkle(x,y,r*2.4f,0xe6ffffff);
            }else{
                if(near>.8f)a.oval(x,y,r*1.9f,r*1.9f,0x31dfffff);
                a.oval(x,y,r,r,0xc8ffffff);
            }
        }
    }
    private void owl(float x,float y,float size,float t,boolean right){
        Canvas c=a.c;
        c.save();c.translate(x,y);
        if(right)c.scale(-1,1);
        c.rotate(sin(t*2)*5);
        spriteLocal(OWL,0,0,size,size*(.735f+.047f*sin(t*5.3f)),1);
        c.restore();
    }
    private void wildlife(Rect src,float x,float y,float w,float phase,float alpha){
        float t=a.time;
        boolean left=x<a.w*.5f;
        float roll=sin(t*2.3f+phase)*3.6f,bob=0;
        if(src==PENGUIN){
            // Rock from foot to foot with a short hop twice per waddle.
            float u=t*4.2f+phase;
            x+=w*.11f*sin(u*.5f);
            roll=sin(u)*10;
            bob=w*.099f*Math.abs(sin(u));
        }else if(src==SEAL){
            x+=w*.18f*sin(t*1.9f+phase);
            roll=sin(t*2.4f+phase)*4;
        }
        a.oval(x,y,w*.46f-bob*.46f,w*.082f,0x663e6cbf);
        Canvas c=a.c;
        c.save();c.translate(x,y-bob);c.rotate(roll);
        if(left)c.scale(-1,1);
        c.scale(1,1+.019f*sin(t*3.1f+phase));
        sprite(src,0,w*.023f,w,alpha);
        c.restore();
    }
    private void prop(Rect src,float x,float y,float w,float alpha){
        if(x+w*.68f<0||x-w*.68f>a.w||alpha<=0)return;
        if(src==BERG){
            // Only the icicles and top of the floe break the surface.
            a.c.save();a.c.clipRect(x-w*.5f,y-w,x+w*.5f,y);
            sprite(src,x,y+w*.37f,w,alpha);a.c.restore();
            a.oval(x,y,w*.46f,w*.021f,0xa4caffff);
            return;
        }
        a.oval(x,y,w*.46f,w*.074f,0x403052b3);
        sprite(src,x,y+w*.034f,w,alpha);
        if(src==LAMP||src==IGLOO){
            float k=sin(a.time*3.5f+x*.017f);
            boolean lamp=src==LAMP;
            shine(x+w*(lamp?.15f:-.05f),y-w*(lamp?.765f:.107f),
                w*(lamp?.63f:.33f),(.59f+.12f*k)*alpha);
            if(!lamp&&w>44)for(int j=0;j<3;j++){
                float f=(a.time*.47f+j/3f)%1;
                float radius=w*(.027f+.053f*f);
                a.oval(x+w*(.29f+.18f*f+.033f*sin(a.time*2+j)),y-w*(.65f+.35f*f),
                    radius,radius*.82f,((int)(157*alpha*(1-f))<<24)|0xf3fbff);
            }
        }else if(src==LILAC||src==TEAL){
            float r=w*.12f*Math.max(0,sin(a.time*3+y*.016f));
            a.sparkle(x-w*.066f,y-w*.64f,r,WHITE);
        }
    }
    private void shore(float horizon,float feet,float distance){
        for(int side=-1;side<=1;side+=2){
            // Passing islands use a longer focal length than the bank alongside the player.
            float far=distance+(side<0?50:330);
            int offset=(int)(far/650);
            for(int i=8;i>=0;i--){
                float z=650*i-far%650;
                float k=990/(990+z);
                float x=a.w*(.5f+side*.59f*k);
                if(x< -69||x>a.w+69)continue;
                Rect src=OUTER[(offset+i+(side<0?1:4))%OUTER.length];
                float w=k*(src==FIR?97:133);
                prop(src,x,horizon+56*k,w,clamp((5100-z)/1280)*clamp(.37f+k*.74f));
            }
            float pass=distance+(side<0?28:186);
            int first=(int)(pass/306);
            for(int i=10;i>=-1;i--){
                float z=306*i-pass%306;
                if(z < -172)continue;
                int n=first+i+(side<0?10:15);
                float k=TrackProjection.depth(z),y=horizon+(feet-horizon)*k;
                float alpha=clamp((2900-z)/1270)*clamp(.26f+1.36f*k);
                float x=a.w*(.5f+side*(.459f+.021f*sin(n*7))*k);
                Rect outer=OUTER[n%OUTER.length];
                float w=(outer==IGLOO?150:outer==FIR?121:114)*k;
                if(outer==FIR)prop(FIR,x-side*w*.43f,y-w*.035f,w*.68f,alpha);
                prop(outer,x,y,w,alpha);
                Rect src=INNER[n%INNER.length];
                float u=a.w*(.5f+side*(.286f+.016f*sin(n*5))*k);
                if(src==PENGUIN||src==BEAR||src==SEAL){
                    wildlife(src,u,y,(src==SEAL?100:src==BEAR?86:72)*k,n,alpha);
                }else prop(src,u,y,(src==LAMP?43:61)*k,alpha);
                float sparkle=sin(4*a.time+n*1.52f);
                if(sparkle>0)a.sparkle(a.w*(.5f+side*.205f*k),y+4*k,6*k*sparkle,WHITE);
            }
        }
    }
    void race(float height,float horizon,float feet,float distance){
        sky(horizon,distance,false);
        ground.draw(a.c,a.w,horizon,feet,height,distance);
        a.c.save();a.c.translate(0,horizon);
        paint.setShader(mist);paint.setAlpha(255);
        a.c.drawRect(0,-17,a.w,32,paint);
        paint.setShader(null);a.c.restore();
        shore(horizon,feet,distance);
        float t=a.time;
        // The owl glides from the ice arch across the valley.
        float f=(t*.062f+distance*.000037f+.221f)%1;
        float x=(a.w+160)*(1-f)-80;
        // Recede as the bird crosses the lane, leaving clear space above the arrow.
        float center=clamp(1-Math.abs(x-a.w*.5f)/(a.w*.215f));
        float y=horizon-56-11*center+(12-8*center)*sin(t*1.9f);
        owl(x,y,(56+11*sin(f*6.28f))*(1-.36f*center),t,false);
        snow(distance);
    }
    void menu(float scroll){
        float w=a.w,t=a.time;
        sky(414,scroll,true);
        prop(FIR,16,431,121,1);
        prop(FIR,89,405,78,1);
        prop(IGLOO,w-102,405,148,1);
        prop(FIR,w-12,431,128,1);
        // Rounded bank of snow with an uneven, shaded edge.
        drift.rewind();drift.moveTo(0,382);
        for(int i=0;i<8;i++)drift.quadTo((i+.5f)*w/8,366+(i%3)*15,(i+1)*w/8,382);
        drift.lineTo(w,540);drift.lineTo(0,540);drift.close();
        a.c.save();a.c.clipPath(drift);
        for(int i=0;i*391<w;i++){
            float x=(i+.5f)*391;
            a.c.save();
            if((i&1)!=0)a.c.scale(-1,1,x,0);
            a.image(ice,SNOW,x,455,393,176);
            a.c.restore();
        }
        paint.setShader(bank);paint.setAlpha(255);
        a.c.drawRect(0,373,w,540,paint);paint.setShader(null);
        a.c.restore();
        prop(TEAL,3,514,101,1);
        prop(LILAC,w-16,563,106,1);
        wildlife(PENGUIN,Math.min(w*.096f,109),450,68,1,1);
        wildlife(SEAL,Math.min(w*.151f,164),525,94,2,1);
        wildlife(BEAR,w-64,512,91,4,1);
        owl(w-64+8*sin(t),272+8*sin(t*1.82f),88,t,false);
        snow(scroll);
    }
    void step(float x,float feet,float unit,float radius,float f,int index){
        float y=feet+unit*(f*(57+19*sin(index))-44*f*(1-f));
        a.oval(x,y,radius*1.23f,radius,0x827bc6ff);
        a.oval(x,y-radius*.2f,radius*.95f,radius*.81f,0xf2ffffff);
        if(index%3==0)a.sparkle(x,y,radius*1.3f,WHITE);
    }

    void obstacle(boolean high,float x,float y,float scale,int alpha){
        if(!high){
            a.oval(x,y,48*scale,10*scale,0x73375dba);
            sprite(ICE,x,y+3*scale,91*scale,1);
            a.sparkle(x-28*scale,y-54*scale,scale*(9+4*sin(a.time*4.6f)),WHITE);
            return;
        }
        // A bright red ski barrier stays distinct against white snow and blue ice.
        Canvas c=a.c;
        c.save();c.translate(x,y);c.scale(scale,scale);
        if(alpha<255)c.saveLayerAlpha(-139,-149,139,16,alpha);
        a.oval(0,0,88,8,0x5a3556ab);
        c.translate(0,-101+sin(a.time*3.2f)*2.5f);
        a.rect(0,0,196,48,10,INDIGO);
        a.rect(0,0,190,42,8,0xffffbb31);
        a.rect(0,0,184,36,8,RASPBERRY);
        a.rect(0,-4,184,25,7,0xfff73658);
        for(int i=-2;i<=2;i++){
            float dx=i*30;
            a.line(dx-9,-4,dx,5,6,WHITE);
            a.line(dx,5,dx+9,-4,6,WHITE);
        }
        a.rect(0,-20,182,10,5,0xffa8eaff);
        for(int i=-4;i<=4;i++)a.oval(i*18,-23+sin(i*3.4f)*2,14,6,WHITE);
        for(int side=-1;side<=1;side+=2){
            a.rect(side*80,0,13,47,5,BRASS);
            a.rect(side*80,-2,8,43,4,GOLD);
            sprite(MEDAL,side*97,28,54,1);
        }
        if(alpha<255)c.restore();
        c.restore();
    }
    void gate(Runner.Gate gate,float x,float y,float k){
        float open=gate.open?Math.min(1,gate.crossing*3):0;
        float span=145+60*open;
        int ink=gate.open?0xff046783:INDIGO, core=gate.open?0xff32e7bd:0xff4962ed;
        Canvas c=a.c;
        c.save();c.translate(x,y);c.scale(k,k);
        for(int side=-1;side<=1;side+=2){
            float u=side*span;
            a.oval(u,0,38,9,0x62295eaa);
            a.rect(u,-81,34,162,7,ink);
            a.rect(u,-81,26,153,6,core);
            a.rect(u-6,-81,7,137,4,0xc6d6ffff);
            for(int j=0;j<3;j++){
                float v=-26-j*57;
                a.rect(u,v,40,17,4,BRASS);
                a.rect(u,v-2,40,11,4,GOLD);
            }
            sprite(gate.open?TEAL:LILAC,u,5,64,1);
            c.save();c.translate(u,-146);c.scale(-side,1);
            sprite(LAMP,11,7,58,1);
            shine(19,-38,34+4*sin(a.time*4),.7f);
            c.restore();
            if(open<1){
                float mid=u*(1+open)*.5f,len=span*(1-open);
                a.rect(mid,-81,len+1,37,5,ink);
                a.rect(mid,-81,len+1,29,4,core);
                a.rect(mid,-90,len+1,5,2,0xffb5f9ff);
                for(int j=-1;j<=1;j++)
                    a.sparkle(mid+j*len*.265f,-79,10*(1-open),WHITE);
            }
        }
        if(!gate.open){
            float my=-124+sin(a.time*3)*5;
            a.oval(0,my+1,53,53,INDIGO);
            sprite(MEDAL,0,my+52,106,1);
            a.sparkle(-28,my-35,11+6*sin(a.time*5),WHITE);
        }
        c.restore();
    }
}
