package com.cloudhop.game;

import android.content.Context;
import android.graphics.*;
import com.cloudhop.game.TvRemote.Choice;
import java.io.IOException;
import java.io.InputStream;

/** Art in logical pixels. All textures are decoded once and reused across frames. */
final class Art {
    static final int INK=0xff0b4269, WHITE=0xfffffff7, GOLD=0xffffd33e, SEA=0xff1ac6da, NIGHT=0xe410476b;
    static final float GROUND=439;
    private static final Rect[] FRAMES={
        new Rect(12,2,397,415),new Rect(476,4,834,416),new Rect(928,20,1287,416),new Rect(1360,1,1739,383),
        new Rect(25,452,406,834),new Rect(442,580,895,832),new Rect(897,485,1310,853),new Rect(1376,441,1755,871)};
    private static final Rect GRASS=new Rect(8,489,1766,886),BUSH=new Rect(1135,101,1726,386),
        BOX=new Rect(117,88,413,389),BAR=new Rect(498,131,1121,318);
    private final Context assets;
    private final Bitmap fox, logo, rear;
    private Bitmap land,friends;
    private final java.util.EnumMap<Choice,Bitmap> previews=new java.util.EnumMap<>(Choice.class);
    private Scenery scenery;
    TrackWorld world;
    final PoseArt coach;
    final Bitmap stepping;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF dst=new RectF();
    private final Path path=new Path();
    private final Typeface bold=Typeface.create("sans-serif",Typeface.BOLD);
    Canvas c;
    float w,time;
    Art(Context context) {
        assets=context.getApplicationContext();
        fox=load(context,"fox");
        rear=load(context,"rear");
        logo=load(context,"logo",2);
        coach=new PoseArt(this,load(context,"coach"),load(context,"coach_extra"));
        stepping=load(context,"coach_step",2);
        p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        p.setTextAlign(Paint.Align.CENTER); p.setTypeface(bold);
    }
    // Keep only the active world's full-resolution atlases. The picker uses
    // small in-game renders, so it needn't allocate a second landscape.
    boolean ocean(){return world instanceof SeaWorld;}
    boolean volcano(){return world instanceof VolcanoWorld;}
    boolean polar(){return world instanceof PolarWorld;}
    boolean galaxy(){return world instanceof GalaxyWorld;}
    Choice skin(){return world==null?Choice.GRASS:world.choice;}
    TrackProjection.Surface surface(){return world==null?TrackProjection.Surface.GRASS:world.surface;}
    void setSkin(Choice choice){
        if(choice==skin())return;
        scenery=null;
        land=friends=null;
        world=null;
        switch(choice){
            case OCEAN:
                world=new SeaWorld(this,webp("lagoon"),webp("tidepool"),webp("lagoon_floor"));break;
            case VOLCANO:
                world=new VolcanoWorld(this,webp("caldera"),webp("cinders"),webp("basalt"));break;
            case POLAR:
                world=new PolarWorld(this,webp("aurora"),webp("tundra"),webp("floe"));break;
            case GALAXY:
                world=new GalaxyWorld(this,webp("nebula"),webp("stardust"),webp("orbit"));break;
            case GRASS:break; // Lazy-loaded by meadow().
            default:throw new IllegalArgumentException("Unknown skin "+choice);
        }
    }
    Scenery meadow(){
        if(scenery==null){
            land=load(assets,"land");
            friends=load(assets,"friends");
            scenery=new Scenery(this,load(assets,"scenery"),load(assets,"ridges"),
                load(assets,"path"),load(assets,"flowers",2));
        }
        return scenery;
    }
    private Bitmap webp(String name){
        try(InputStream in=assets.getAssets().open(name+".webp")){
            Bitmap b=BitmapFactory.decodeStream(in);
            if(b==null)throw new IOException("Invalid scenery asset "+name);
            return b;
        }catch(IOException e){throw new IllegalStateException(e);}
    }
    void preview(Choice skin,float x,float y,float width,float height){
        Bitmap preview=previews.get(skin);
        if(preview==null){
            String key=skin==Choice.OCEAN?"sea":skin.name().toLowerCase(java.util.Locale.ROOT);
            preview=webp("preview_"+key);
            previews.put(skin,preview);
        }
        image(preview,null,x,y,width,height);
    }
    private Bitmap load(Context context,String name){return load(context,name,1);}
    private Bitmap load(Context context,String name,int sample){
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inSampleSize=sample;
        try(InputStream in=context.getAssets().open(name+".png")){ return BitmapFactory.decodeStream(in,null,options); }
        catch(IOException e){ throw new IllegalStateException(e); }
    }
    void bind(Canvas canvas,float width,float tick){ c=canvas;w=width;time=tick; }
    static float sin(float v){return (float)Math.sin(v);}
    private void color(int argb){
        p.setStyle(Paint.Style.FILL);p.setColor(argb);
    }
    void oval(float x,float y,float rx,float ry,int argb){
        color(argb); c.drawOval(x-rx,y-ry,x+rx,y+ry,p);
    }
    void rect(float x,float y,float width,float h,float r,int argb){
        color(argb);c.drawRoundRect(x-width/2,y-h/2,x+width/2,y+h/2,r,r,p);
    }
    void line(float x,float y,float a,float b,float sw,int argb){
        color(argb);p.setStrokeWidth(sw);c.drawLine(x,y,a,b,p);
    }
    void text(String label,float x,float y,float size,int argb) {
        color(argb);p.setTextSize(size);
        c.drawText(label,x,y-(p.ascent()+p.descent())*.5f,p);
    }
    void headline(String s,float x,float y,float size,int ink){
        p.setTextSize(size);
        float baseline=y-(p.ascent()+p.descent())*.5f;
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(size*.21f);
        p.setColor(INK); c.drawText(s,x,baseline+3,p);
        p.setColor(WHITE);p.setStrokeWidth(size*.15f); c.drawText(s,x,baseline,p);
        color(ink); c.drawText(s,x,baseline,p);
    }
    void image(Bitmap b,Rect src,float x,float y,float width,float h){
        dst.set(x-width/2,y-h/2,x+width/2,y+h/2);
        color(WHITE);
        c.drawBitmap(b,src,dst,p);
    }
    void friend(Rect src,float x,float base,float scale,boolean right){
        float sw=src.width()*scale, sh=src.height()*scale;
        if(!right){c.save();c.scale(-1,1,x,base);}
        image(friends,src,x,base-sh*.5f,sw,sh);
        if(!right)c.restore();
    }
    void bush(float x,float base,float width){
        image(land,BUSH,x,base-width*.222f,width,width*.475f);
    }
    void rear(Rect frame,float x,float feet,float width,float height){
        image(rear,frame,x,feet-height*.5f,width,height);
    }
    void title(float x,float y,float width) {
        image(logo,null,x,y,width,width*logo.getHeight()/logo.getWidth());
    }
    void animal(int frame,float x,float feet,float h){
        Rect src=FRAMES[frame];
        float width=h*src.width()/src.height();
        image(fox,src,x,feet-h/2,width,h);
    }
    void sparkle(float x,float y,float r,int ink){
        path.rewind();
        path.moveTo(x,y-r);
        path.quadTo(x+r*.08f,y-r*.08f,x+r*.81f,y);
        path.quadTo(x+r*.08f,y+r*.08f,x,y+r);
        path.quadTo(x-r*.08f,y+r*.08f,x-r*.81f,y);
        path.quadTo(x-r*.08f,y-r*.08f,x,y-r);
        color(ink);c.drawPath(path,p);
    }
    void menuScene(float scroll){
        float heroHeight=Math.min(246,198+Math.max(0,w-1000)*.17f);
        if(world!=null){
            world.menu(scroll);
            float x=w*.245f, h=heroHeight+3*sin(time*2), feet=GROUND+5+2*sin(time*2.5f);
            oval(x,GROUND,96,13,world.menuShadow);
            animal(7,x,feet,h);
            float width=h*FRAMES[7].width()/FRAMES[7].height();
            world.gear.front(x,feet,width,h);
            return;
        }
        meadow().menu(scroll);
        for(int i=0;i<19;i++){
            float x=(i*923.1f+time*(14+i%6))%(w+120)-60;
            float y=80+(i*73)%315+sin(time*1.6f+i)*19;
            float s=sin(time*2.5f+i)*2+3;
            if(i%4==0)sparkle(x,y,s*2,0xeaffffdf);
            else oval(x,y,s,s,0x95fff9ba);
        }
        float cycle=747;
        for(int i=-1;i<4;i++){
            float x=cycle*i-(scroll*.6f)%cycle;
            image(land,BUSH,x+85,389,197,91);
            image(land,BUSH,x+183,408,126,59);
            image(land,BUSH,x+517,410,126,56);
        }
        float step=654;
        int start=(int)(scroll/step);
        for(int i=0;i<=w/step+1;i++){
            float x=(i+.5f)*step-scroll%step;
            c.save(); if(((start+i)&1)==1)c.scale(-1,1,x,0);
            image(land,GRASS,x,472,step+1,146);
            c.restore();
        }
        {
            float heroX=w*.245f;
            oval(heroX,GROUND,96,13,0x453e4e18);
            animal(7,heroX,GROUND+5,heroHeight+3*sin(time*3));
            for(int j=0;j<3;j++)sparkle(heroX-96+j*33,234-j*27,8+4*sin(time*4+j),j==0?GOLD:WHITE);
        }
    }
    void obstacle(boolean high,float x,float ground,float scale){
        obstacle(high,x,ground,scale,255);
    }
    void obstacle(boolean high,float x,float ground,float scale,int alpha){
        if(world!=null){
            world.obstacle(high,x,ground,scale,alpha);
            return;
        }
        if(high){
            float dy=sin(time*5)*2.1f;
            oval(x,ground,55*scale,6*scale,0x43504127);
            float y=ground-(101+dy)*scale;
            dst.set(x-95*scale,y-28.5f*scale,x+95*scale,y+28.5f*scale);
            color(WHITE);
            p.setAlpha(alpha);
            c.drawBitmap(land,BAR,dst,p);
        }else{
            oval(x,ground,48*scale,7*scale,0x62513b15);
            image(land,BOX,x,ground-36*scale,81*scale,82*scale);
        }
    }
    void arrow(float x,float y,float s,boolean up,int argb){
        float sign=up?-1:1;
        line(x-s*.75f,y-sign*s*.13f,x,y+sign*s*.54f,s*.33f,argb);
        line(x+s*.75f,y-sign*s*.13f,x,y+sign*s*.54f,s*.33f,argb);
        line(x,y-sign*s*.74f,x,y+sign*s*.42f,s*.33f,argb);
    }
    void icon(String id,float x,float y,int ink) {
        c.save();c.translate(x,y);
        switch(id){
        case "cam":
            rect(-4,0,28,24,6,ink);
            path.rewind();path.moveTo(9,-4);path.lineTo(19,-11);path.lineTo(19,11);path.lineTo(9,4);path.close();
            color(ink);c.drawPath(path,p);oval(-9,-4,3,3,SEA);break;
        case "timer":
            rect(0,-14,11,4,2,ink);
            oval(0,1,14,14,ink);oval(0,1,10,10,GOLD);
            line(0,1,0,-6,3,ink);line(0,1,5,4,3,ink);break;
        case "check":
            line(-13,0,-4,9,6,ink);line(-4,9,13,-10,6,ink);break;
        case "pad":
            rect(0,0,42,27,12,ink);
            line(-10,-5,-10,5,3.5f,GOLD);line(-15,0,-5,0,3.5f,GOLD);
            oval(7,3,2.7f,2.7f,GOLD);oval(13,-3,2.7f,2.7f,GOLD);break;
        case "back":
            line(-10,0,12,0,4,ink);line(-12,0,-2,-10,4,ink);line(-12,0,-2,10,4,ink);break;
        case "pause":
            rect(-6,0,7,23,3,ink);rect(6,0,7,23,3,ink);break;
        case "music":case "musicOff":
            line(-5,7,-5,-8,3,ink);line(-5,-8,10,-12,5,ink);line(10,-12,10,4,3,ink);
            oval(-9,9,6,4.7f,ink);oval(6,5,6,4.7f,ink);
            if(id.equals("musicOff"))line(-14,-14,14,14,4,0xffee533b);
            break;
        case "audio":case "muted":
            rect(-9,0,10,12,2,ink);
            path.rewind();path.moveTo(-9,0);path.lineTo(1,-12);path.lineTo(1,12);path.close();
            color(ink);c.drawPath(path,p);
            if(id.equals("muted")){line(6,-4,14,4,3,ink);line(6,4,14,-4,3,ink);}
            else {
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);
                c.drawArc(-9,-9,9,9,-40,80,false,p);c.drawArc(-15,-15,15,15,-40,80,false,p);
            }break;
        case "cup":
            color(GOLD);
            c.drawRoundRect(-11,-12,11,7,8,8,p);
            rect(0,-10,24,7,2,GOLD);
            line(0,6,0,12,4,GOLD);line(-8,13,8,13,4,GOLD);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);
            c.drawRoundRect(-15,-9,15,1,4,4,p);break;
        case "up":case "down":arrow(0,0,18,id.equals("up"),ink);break;
        default:text(id,0,0,31,ink);
        }
        c.restore();
    }
    void disc(float x,float y,String id){
        oval(x,y+3,27,27,0x49216180);
        oval(x,y,27,27,0xf8fffef3);
        icon(id,x,y,INK);
    }
    void button(float x,float y,float width,float h,String label,String symbol,int tone) {
        int edge=tone==GOLD?0xffdc690d:tone==SEA?0xff087ab0:0xff77b8cf;
        int base=tone==GOLD?0xffffb51e:tone==SEA?0xff11b8db:0xffdef5ff;
        int ink=tone==GOLD?0xff783808:tone==SEA?WHITE:INK;
        rect(x,y+6,width+7,h+9,h*.55f,0x57205269);
        rect(x,y+2,width+6,h+8,h*.55f,WHITE);
        rect(x,y+3,width,h+1,h*.5f,edge);
        rect(x,y-1,width,h-3,h*.5f,base);
        rect(x,y-h*.14f,width-3,h*.62f,h*.48f,tone);
        rect(x,y-h*.4f,width-h*.88f,3,2,0x60ffffff);
        oval(x-width*.5f+16,y-h*.22f,4,3,0x9cffffff);
        float font=h*.435f;
        if(symbol!=null)icon(symbol,x-font*label.length()*.5f-12,y-2,ink);
        text(label,x+(symbol==null?0:22),y-2,font,ink);
    }
}
