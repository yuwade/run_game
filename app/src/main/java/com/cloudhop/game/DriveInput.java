package com.cloudhop.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.FrameLayout;

/** Landscape local/remote input. The host owns camera permission and lifecycle. */
public final class DriveInput extends FrameLayout implements MotionCamera.PositionListener {
    public interface Listener {
        void onPosition(float center,long at);
        void onLens(int lens);
        void onFlick();
        void onInputStatus(String message);
    }

    private static final String HOLD="请横握手机，保持平稳";
    private static final String UNAVAILABLE="加速度计不可用，请切换到摄像头模式";
    private final Listener listener;
    private final RangeMenu ranges;
    private boolean restoreWide;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final DriveControls.Flick flick=new DriveControls.Flick();
    private final CameraRetry retry=new CameraRetry();
    private MotionCamera camera;
    private Targets targets;
    private SensorManager sensors;
    private SensorEventListener receiver;
    private boolean active,handheld,tracking;
    private String message,previewState;
    private int rotation;
    private long lastData;

    DriveInput(Context context,Listener listener,RangeMenu ranges){
        super(context);
        this.listener=listener;
        this.ranges=ranges;
    }

    public void start(boolean handheld){
        if(active&&this.handheld==handheld)return;
        stop();
        this.handheld=handheld;
        active=true;
        rotation=displayRotation();
        lastData=SystemClock.elapsedRealtime();
        ui.postDelayed(watch,250);
        if(handheld){
            startSensor();
        }else{
            if(camera==null){
                targets=new Targets(getContext(),ranges);
                camera=new MotionCamera(getContext(),this,targets);
                if(ranges.lens!=RangeMenu.FRONT)camera.flip();
                restoreWide=ranges.lens==RangeMenu.WIDE;
                camera.setLensListener(()->{
                    if(!active||this.handheld)return;
                    if(restoreWide&&camera.isRear()&&camera.wideLabel()!=null){
                        restoreWide=false;
                        camera.setWide(true);
                        return;
                    }
                    restoreWide=false;
                    listener.onLens(camera.isRear()?(camera.isWide()?RangeMenu.WIDE:RangeMenu.REAR):RangeMenu.FRONT);
                });
                addView(camera,new LayoutParams(-1,-1));
            }
            retry.reset();
            camera.trackObjects(ranges.objects);
            camera.setVisibility(VISIBLE);
            onPreviewStatus("正在启动相机",false);
            if(active&&!this.handheld)camera.start();
        }
    }

    public void stop(){
        active=tracking=false;
        ui.removeCallbacks(watch);
        if(receiver!=null){
            sensors.unregisterListener(receiver);
            receiver=null;
        }
        if(camera!=null&&camera.getVisibility()==VISIBLE){
            camera.stop();
            camera.setVisibility(GONE);
        }
        flick.reset();
        message=null;
    }

    void background(){
        if(!active||handheld||!ranges.objects)return;
        camera.clearScene();
        tracking=false;
        ranges.interrupted();
        targets.show(true,-1);
        listener.onPosition(-1,SystemClock.elapsedRealtime());
        status("已记录背景，请移入目标");
    }

    public void flip(){
        if(active&&!handheld){
            retry.reset();
            restoreWide=false;
            camera.flip();
        }
    }

    boolean rear(){return active&&!handheld&&camera!=null&&camera.isRear();}
    String wideLabel(){return rear()?camera.wideLabel():null;}
    boolean isWide(){return rear()&&camera.isWide();}
    void setWide(boolean wide){
        if(wideLabel()==null||wide==isWide())return;
        retry.reset();
        // Discard the previous field of view immediately on both local and TV input.
        onPreviewStatus("正在切换镜头",false);
        camera.setWide(wide);
    }

    public boolean ready(){
        return active&&tracking&&SystemClock.elapsedRealtime()-lastData<=(handheld?650:450);
    }

    @Override protected void onDetachedFromWindow(){
        stop();
        super.onDetachedFromWindow();
    }

    private int displayRotation(){return getDisplay()==null?0:getDisplay().getRotation();}

    private void status(String text){
        if(!active||text.equals(message))return;
        message=text;
        listener.onInputStatus(text);
    }

    @Override public void onPreviewStatus(String hint,boolean error){
        if(!active||handheld)return;
        tracking=false;
        lastData=SystemClock.elapsedRealtime();
        previewState=error?"ERROR":"START";
        targets.show(false,-1);
        listener.onPosition(-1,SystemClock.elapsedRealtime());
        status(hint);
    }

    @Override public void onPreviewPosition(float center,long inferredAt,boolean usableForCalibration){
        if(!active||handheld)return;
        if(ranges.camera()&&!usableForCalibration)center=-1;
        lastData=inferredAt;
        if(!"LIVE".equals(previewState))android.util.Log.i("CloudHopRace",ranges.objects?"Object tracking active":"Pose tracking active");
        previewState="LIVE";
        tracking=center>=0;
        targets.sample(center,inferredAt);
        listener.onPosition(center,inferredAt);
        if(ranges.objects)status(tracking?"已锁定目标，左右移动即可":"固定手机，让目标移入画面");
        else status(tracking?"左右移动身体控制方向":"请面向镜头，让双肩入镜");
    }

    private void startSensor(){
        status(HOLD);
        if(!active||!handheld)return;
        try{
            sensors=(SensorManager)getContext().getSystemService(Context.SENSOR_SERVICE);
            Sensor sensor=sensors==null?null:sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if(sensor!=null){
                receiver=new SensorEventListener(){
                    @Override public void onAccuracyChanged(Sensor s,int accuracy){}
                    @Override public void onSensorChanged(SensorEvent event){
                        if(receiver!=this||!active||!handheld)return;
                        long now=event.timestamp/1000000L;
                        if(SystemClock.elapsedRealtime()-now>350)return;
                        float[] v=event.values;
                        if(v[0]==0&&v[1]==0&&v[2]==0)return;
                        lastData=now;
                        boolean fired=flick.update(now,displayRotation(),v[0],v[1],v[2]);
                        if(!tracking&&flick.ready())android.util.Log.i("CloudHopRace","Accelerometer ready");
                        tracking=flick.ready();
                        status(tracking?"向屏幕右侧轻挥手机":HOLD);
                        if(fired&&receiver==this)listener.onFlick();
                    }
                };
                if(sensors.registerListener(receiver,sensor,SensorManager.SENSOR_DELAY_GAME,ui))return;
            }
        }catch(RuntimeException unavailable){
            // Some TV and phone builds expose a sensor but reject registration.
        }
        receiver=null;
        ui.removeCallbacks(watch);
        status(UNAVAILABLE);
    }

    // A stopped stream cannot leave the last steering value latched. Reuse
    // the camera's bounded retry schedule, including during initial startup.
    private final Runnable watch=new Runnable(){
        @Override public void run(){
            if(!active)return;
            ui.postDelayed(this,250);
            long now=SystemClock.elapsedRealtime();
            if(handheld){
                if(receiver!=null&&now-lastData>650){
                    tracking=false;
                    flick.reset();
                    status("未收到加速度数据，请切换模式后重试");
                }
                return;
            }
            int current=displayRotation();
            if(rotation!=current){
                rotation=current;
                ranges.interrupted();
                retry.reset();
                camera.retryPreview();
                return;
            }
            if("LIVE".equals(previewState)&&now-lastData>450){
                tracking=false;
                previewState="ERROR";
                targets.show(false,-1);
                listener.onPosition(-1,SystemClock.elapsedRealtime());
                status("相机信号中断，正在恢复");
            }
            if(retry.retry(now,lastData,previewState))camera.recoverPreview();
        }
    };

    /** Shares the TextureView's fitted bounds, including any letterboxing. */
    static final class Targets extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        private boolean live;
        private float center;
        private String rate="";
        private long rateStart,lastFrame;
        private int frames;

        final RangeMenu ranges;
        Targets(Context context,RangeMenu ranges){
            super(context);
            this.ranges=ranges;
            density=getResources().getDisplayMetrics().density;
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        // Count processed camera callbacks, never display redraws or LAN retries.
        void sample(float center,long at){
            if(rateStart==0||at-lastFrame>450){
                rateStart=at;
                frames=0;
                rate="";
            }else{
                frames++;
                if(at-rateStart>=1000){
                    rate=Math.round(1000f*frames/(at-rateStart))+" FPS";
                    rateStart=at;
                    frames=0;
                }
            }
            lastFrame=at;
            show(true,center);
        }

        void show(boolean live,float center){
            if(!live){
                frames=0;
                rateStart=lastFrame=0;
                rate="";
            }
            this.live=live;
            this.center=center;
            invalidate();
        }

        private void line(Canvas c,float x,float y,float x2,float y2,float width,int color){
            paint.setStrokeWidth(width);
            paint.setColor(color);
            c.drawLine(x,y,x2,y2,paint);
        }

        @Override protected void onDraw(Canvas c){
            if(!live){
                c.drawColor(0xff10283e);
                return;
            }
            float w=getWidth(),h=getHeight();
            float d=Math.min(density,Math.min(w/166,h/96));
            boolean adjusting=ranges.camera()&&ranges.result()==null;
            DriveRange limits=ranges.result()!=null?ranges.result():ranges.active();
            float left=w*(adjusting?Math.max(.0f,ranges.left()):limits.left);
            float right=w*(adjusting?1f:limits.right);
            float rail=.85f*h;
            int ink=0xa8072038,tint=center>=0?0xff62ffcf:0xffffdf82;
            line(c,left,rail,right,rail,6*d,ink);
            line(c,left,rail,right,rail,2*d,0xbcffffff);
            for(int side=-1;side<=1;side+=2){
                if(adjusting&&(side>0||ranges.left()<0))continue;
                float x=side<0?left:right;
                line(c,x,h*.14f,x,rail,4*d,ink);
                line(c,x,h*.14f,x,rail,1.6f*d,tint);
                float y=.50f*h;
                paint.setColor(ink);
                c.drawCircle(x,y,10*d,paint);
                line(c,x-side*2*d,y-4*d,x+side*2*d,y,2.5f*d,tint);
                line(c,x-side*2*d,y+4*d,x+side*2*d,y,2.5f*d,tint);
            }
            if(!rate.isEmpty()){
                float unit=Math.min(w/164,h/94);
                float u=Math.min(unit,1.42f*density);
                paint.setTextSize(11*u);
                float length=paint.measureText(rate)+12*u;
                paint.setColor(0xdd0c2339);
                c.drawRoundRect(w-length-3*u,2*u,w-3*u,19*u,7*u,7*u,paint);
                paint.setColor(0xffe2fff8);
                c.drawText(rate,w-length+3*u,14.7f*u,paint);
            }
            if(center<0)return;
            float x=adjusting?center*w:left+(right-left)*limits.axis(center);
            if(adjusting){
                line(c,x,h*.25f,x,rail,3*d,ink);
                line(c,x,h*.25f,x,rail,1.5f,0xffffdf82);
            }
            paint.setColor(ink);
            c.drawCircle(x,rail,8*d,paint);
            paint.setColor(tint);
            c.drawCircle(x,rail,6*d,paint);
            paint.setColor(0xffffffff);
            c.drawCircle(x-d,rail-d,2.5f*d,paint);
        }
    }
}
