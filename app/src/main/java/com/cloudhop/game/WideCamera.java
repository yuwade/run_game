package com.cloudhop.game;

import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.os.Handler;
import android.util.Log;
import android.util.Range;
import android.util.Size;
import android.util.SizeF;
import android.view.Surface;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

import static android.hardware.camera2.CameraCharacteristics.*;

/** Rear-only Camera2 session. Preview and analysis always share the same request. */
@SuppressWarnings("deprecation")
final class WideCamera {
    private static final String TAG="CloudHopLens";
    interface Listener {
        // Reused for the next frame. Racing receives packed Y, running receives NV21.
        void onFrame(byte[] frame);
        void onFailure(Exception failure);
    }
    private final Handler worker;
    private final WideLens lens;
    private final Listener listener;
    private final Surface preview;
    private final ImageReader analysis;
    private final byte[] frame;
    private final boolean fast;
    private final Range<Integer> rate;
    final int width,height,rotation;
    private CameraDevice device;
    private CameraCaptureSession session;
    private boolean closed,seen,reported,usingRate;
    private int wrongZoom;

    static WideLens[] find(Context context){
        CameraManager manager=context.getSystemService(CameraManager.class);
        try{
            String[] ids=manager.getCameraIdList();
            Set<String> publicIds=new LinkedHashSet<>(Arrays.asList(ids));
            // Hi nova Hera-BD00's camera service advertises two rear logical
            // cameras (5/6) and an independent wide sensor (2). Some builds
            // omit them from Camera2's list. Use only public API metadata and
            // let the camera service validate availability and access.
            if("Hera-BD00".equalsIgnoreCase(Build.MODEL)&&"PTAC".equalsIgnoreCase(Build.MANUFACTURER)
                    &&publicIds.contains("0")){
                publicIds.add("5");
                publicIds.add("6");
                publicIds.add("2");
            }
            Log.i(TAG,"Listed cameras: "+Arrays.toString(ids));
            WideLens.Choices choices=null;
            for(String id:publicIds){
                try{
                    CameraCharacteristics info=manager.getCameraCharacteristics(id);
                    if(!Integer.valueOf(LENS_FACING_BACK).equals(info.get(LENS_FACING)))continue;
                    Log.i(TAG,"Rear metadata "+id+" f="+focal(info)+" width="+width(info));
                    if(choices==null)choices=new WideLens.Choices(focal(info),width(info));
                    else choices.separate(id,null,focal(info),width(info));
                    if(Build.VERSION.SDK_INT>=30){
                        Range<Float> range=info.get(CONTROL_ZOOM_RATIO_RANGE);
                        if(range!=null)choices.range(id,range.getLower(),range.getUpper());
                    }
                    // Some cameras expose an ultrawide only as a physical member
                    // of a logical camera and provide no zoom-out request.
                    if(Build.VERSION.SDK_INT>=29){
                        for(String child:info.getPhysicalCameraIds()){
                            if(publicIds.contains(child))continue;
                            CameraCharacteristics physical=manager.getCameraCharacteristics(child);
                            if(Integer.valueOf(LENS_FACING_BACK).equals(physical.get(LENS_FACING)))
                                choices.separate(id,child,focal(physical),width(physical));
                        }
                    }
                }catch(CameraAccessException|RuntimeException unavailable){
                    Log.i(TAG,"Skipping camera "+id+": "+unavailable.getClass().getSimpleName());
                }
            }
            if(choices!=null)return choices.ranked();
        }catch(CameraAccessException|RuntimeException ignored){
            Log.i(TAG,"No Camera2 lens information");
        }
        return new WideLens[0];
    }
    private static float focal(CameraCharacteristics info){
        float[] mm=info.get(LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        return mm!=null&&mm.length>0?mm[0]:0;
    }
    private static float width(CameraCharacteristics info){
        SizeF size=info.get(SENSOR_INFO_PHYSICAL_SIZE);
        return size==null?0:size.getWidth();
    }
    // Check concurrent YUV and TextureView durations. High-speed recording
    // configurations do not guarantee that a normal ImageReader can keep up.
    private static int streamLimit(StreamConfigurationMap config,Size size){
        try{
            return PreviewRate.limit(config.getOutputMinFrameDuration(SurfaceTexture.class,size),
                    config.getOutputMinFrameDuration(ImageFormat.YUV_420_888,size));
        }catch(RuntimeException unavailable){return 30;}
    }

    private static Range<Integer>[] rates(CameraManager manager,CameraCharacteristics info,WideLens lens){
        try{
            Range<Integer>[] supported=info.get(CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
            if(supported==null||lens.physicalId==null)return supported;
            // A physical output still uses a request built by the logical parent.
            Range<Integer>[] parent=manager.getCameraCharacteristics(lens.id)
                    .get(CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
            if(parent==null)return null;
            Range<Integer>[] shared=supported.clone();
            for(int i=0;i<shared.length;i++)
                if(!Arrays.asList(parent).contains(shared[i]))shared[i]=null;
            return shared;
        }catch(CameraAccessException|RuntimeException unavailable){return null;}
    }

    private static Range<Integer> pick(Range<Integer>[] rates, int cap){
        if(rates==null)return null;
        int[] low=new int[rates.length],high=new int[rates.length];
        for(int i=0;i<rates.length;i++){
            if(rates[i]==null)continue;
            low[i]=rates[i].getLower();
            high[i]=rates[i].getUpper();
        }
        int index=PreviewRate.pick(low,high,1,cap);
        return index<0?null:rates[index];
    }

    private static Size choose(CameraCharacteristics info,int rotation,float desired,
                               Range<Integer>[] rates) throws IOException {
        StreamConfigurationMap config=info.get(SCALER_STREAM_CONFIGURATION_MAP);
        if(config==null)throw new IOException("No output configuration");
        Size[] texture=config.getOutputSizes(SurfaceTexture.class);
        Size[] yuv=config.getOutputSizes(ImageFormat.YUV_420_888);
        if(texture==null||yuv==null)throw new IOException("No preview and analysis outputs");
        Set<Size> common=new HashSet<>(Arrays.asList(texture));
        Size chosen=null;
        float best=Float.MAX_VALUE;
        for(Size size:yuv){
            int w=size.getWidth(),h=size.getHeight(),side=Math.max(w,h);
            if(!common.contains(size)||((w|h)&1)!=0||side>1920||side<320)continue;
            float ratio=rotation%180==0?(float)w/h:(float)h/w;
            float score=Math.abs(ratio-Math.max(.75f,desired))+Math.abs(side-800)/4500f;
            if(side<640||side>1280)score+=1;
            if(rates!=null){
                Range<Integer> target=pick(rates,streamLimit(config,size));
                // Prefer a faster stream at a matching aspect ratio without
                // changing the crop just to get a higher nominal camera rate.
                if(target!=null)score-=.005f*(target.getUpper()-30);
            }
            if(score<best){best=score;chosen=size;}
        }
        if(chosen==null)throw new IOException("No matching preview and analysis sizes");
        return chosen;
    }
    WideCamera(Context context,Handler handler,SurfaceTexture texture,WideLens lens,
               int display,float desired,Listener listener) throws CameraAccessException,IOException {
        this(context,handler,texture,lens,display,desired,listener,false);
    }
    WideCamera(Context context,Handler handler,SurfaceTexture texture,WideLens lens,
               int display,float desired,Listener listener,boolean fast) throws CameraAccessException,IOException {
        this.fast=fast;
        this.listener=listener;
        this.lens=lens;
        worker=handler;
        CameraManager manager=context.getSystemService(CameraManager.class);
        CameraCharacteristics info=manager.getCameraCharacteristics(lens.physicalId==null?lens.id:lens.physicalId);
        Integer sensor=info.get(SENSOR_ORIENTATION);
        if(sensor==null)throw new IOException("Missing orientation");
        rotation=(sensor-display+360)%360;
        Range<Integer>[] rates=fast?rates(manager,info,lens):null;
        Size size=choose(info,rotation,desired,rates);
        rate=rates==null?null:pick(rates,streamLimit(info.get(SCALER_STREAM_CONFIGURATION_MAP),size));
        width=size.getWidth();
        height=size.getHeight();
        frame=new byte[fast?width*height:width*height*3/2];
        texture.setDefaultBufferSize(width,height);
        preview=new Surface(texture);
        try{
            analysis=ImageReader.newInstance(width,height,ImageFormat.YUV_420_888,3);
        }catch(RuntimeException failure){
            preview.release();
            throw failure;
        }
    }

    private final Runnable watchdog=()->{
        if(!closed&&!seen)retryDefaultOrFail(new IOException("No ultrawide frames"));
    };
    @android.annotation.SuppressLint("MissingPermission")
    void open(Context context) throws CameraAccessException {
        Log.i(TAG,"Opening rear "+lens.id+" "+lens.label);
        analysis.setOnImageAvailableListener(this::image,worker);
        worker.postDelayed(watchdog,3000);
        context.getSystemService(CameraManager.class).openCamera(lens.id,new CameraDevice.StateCallback(){
            @Override public void onOpened(CameraDevice camera){
                if(closed){camera.close();return;}
                device=camera;
                try{
                    if(lens.physicalId!=null&&Build.VERSION.SDK_INT>=28){
                        OutputConfiguration a=new OutputConfiguration(preview);
                        OutputConfiguration b=new OutputConfiguration(analysis.getSurface());
                        a.setPhysicalCameraId(lens.physicalId);
                        b.setPhysicalCameraId(lens.physicalId);
                        camera.createCaptureSessionByOutputConfigurations(Arrays.asList(a,b),configured,worker);
                    }else camera.createCaptureSession(Arrays.asList(preview,analysis.getSurface()),configured,worker);
                }catch(CameraAccessException|RuntimeException error){fail(error);}
            }
            @Override public void onDisconnected(CameraDevice camera){
                camera.close();
                fail(new IOException("Camera disconnected"));
            }
            @Override public void onError(CameraDevice camera,int code){
                camera.close();
                fail(new IOException("Camera error "+code));
            }
        },worker);
    }
    private void repeat(boolean custom) throws CameraAccessException {
        usingRate=custom;
        CaptureRequest.Builder request=device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
        request.addTarget(preview);
        request.addTarget(analysis.getSurface());
        if(lens.zoom&&Build.VERSION.SDK_INT>=30)request.set(CaptureRequest.CONTROL_ZOOM_RATIO,lens.ratio);
        if(custom){
            request.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,rate);
            request.setTag(Boolean.TRUE);
        }
        session.setRepeatingRequest(request.build(),results,worker);
        if(custom)Log.i(TAG,"Rear wide preview FPS requested "+rate);
    }

    // A few logical cameras report a range for the main lens only. Retain
    // the wide route and retry its default exposure before falling back to 1x.
    private void retryDefaultOrFail(Exception cause){
        if(closed)return;
        if(!usingRate){fail(cause);return;}
        Log.i(TAG,"Retrying rear wide with default FPS: "+cause.getMessage());
        seen=reported=false;
        wrongZoom=0;
        worker.removeCallbacks(watchdog);
        worker.postDelayed(watchdog,3000);
        try{repeat(false);}
        catch(CameraAccessException|RuntimeException error){fail(error);}
    }
    private final CameraCaptureSession.StateCallback configured=new CameraCaptureSession.StateCallback(){
        @Override public void onConfigured(CameraCaptureSession ready){
            if(closed){ready.close();return;}
            session=ready;
            try{repeat(rate!=null);}
            catch(CameraAccessException|RuntimeException error){retryDefaultOrFail(error);}
        }
        @Override public void onConfigureFailed(CameraCaptureSession failed){
            failed.close();
            fail(new IOException("Wide session unavailable"));
        }
    };
    private final CameraCaptureSession.CaptureCallback results=new CameraCaptureSession.CaptureCallback(){
        @Override public void onCaptureCompleted(CameraCaptureSession source,CaptureRequest request,TotalCaptureResult result){
            if(closed||!lens.zoom||Build.VERSION.SDK_INT<30)return;
            if(!usingRate&&Boolean.TRUE.equals(request.getTag()))return;
            Float ratio=result.get(CaptureResult.CONTROL_ZOOM_RATIO);
            if(ratio==null)return;
            if(Math.abs(ratio-lens.ratio)>.035f){
                if(++wrongZoom>=8)retryDefaultOrFail(new IOException("Zoom request ignored by camera"));
                return;
            }
            wrongZoom=0;
            if(!reported){
                reported=true;
                Log.i(TAG,"Camera confirmed zoom "+ratio);
            }
        }
    };
    private void image(ImageReader reader){
        if(closed)return;
        try(Image image=reader.acquireLatestImage()){
            if(image==null)return;
            Image.Plane[] p=image.getPlanes();
            if(image.getWidth()!=width||image.getHeight()!=height||p.length!=3)
                throw new IOException("Unexpected YUV dimensions");
            if(fast)Yuv420.toLuma(width,height,p[0].getBuffer(),p[0].getRowStride(),p[0].getPixelStride(),frame);
            else Yuv420.toNv21(width,height,
                p[0].getBuffer(),p[0].getRowStride(),p[0].getPixelStride(),
                p[1].getBuffer(),p[1].getRowStride(),p[1].getPixelStride(),
                p[2].getBuffer(),p[2].getRowStride(),p[2].getPixelStride(),frame);
        }catch(IOException|RuntimeException error){fail(error);return;}
        try{
            listener.onFrame(frame);
            if(!seen){
                seen=true;
                worker.removeCallbacks(watchdog);
                Log.i(TAG,"Wide analysis active "+lens.label+" "+width+"x"+height+" rotation="+rotation);
            }
        }catch(RuntimeException|LinkageError error){fail(new IOException("Wide analysis failed",error));}
    }
    private void fail(Exception cause){
        if(closed)return;
        close();
        listener.onFailure(cause);
    }
    void close(){
        if(closed)return;
        closed=true;
        worker.removeCallbacks(watchdog);
        if(session!=null)session.close();
        if(device!=null)device.close();
        analysis.close();
        preview.release();
    }
}
