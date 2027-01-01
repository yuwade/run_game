package com.cloudhop.game;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.hardware.camera2.CameraAccessException;
import android.widget.Toast;
import android.graphics.ImageFormat;
import android.graphics.Paint;
import android.graphics.SurfaceTexture;
import android.hardware.Camera;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;

import org.tensorflow.lite.Interpreter;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

/** Shared camera pipeline. Only derived controls leave the view, never frames. */
@SuppressWarnings("deprecation")
public final class MotionCamera extends FrameLayout implements TextureView.SurfaceTextureListener {
    public interface Listener {
        void onMotion(String pose, float displacement, boolean calibrated, String hint, Gait gait);
    }
    interface PositionListener {
        void onPreviewPosition(float center,long inferredAt,boolean usableForCalibration);
        void onPreviewStatus(String message,boolean error);
    }

    private static final String TAG = "MotionCamera";
    private enum Mode { RUN, STEER, OBJECTS }
    private final Listener listener;
    private final PositionListener steering;
    private final DriveControls.Position position;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final TextureView preview;
    private final Skeleton skeleton;
    private final View targets;
    private Mode mode;
    private HandlerThread thread;
    private Handler worker;
    private boolean active, front = true;
    private final boolean[] preferDeviceRate=new boolean[2];
    private volatile int resetScene;
    private int sceneSeen;
    private MotionObject foreground;
    private int requestedRateLens=-1;
    void trackObjects(boolean enabled){
        if(!active&&mode!=Mode.RUN)captureMode(true,enabled);
    }
    void clearScene(){resetScene++;}
    private float aspect = .75f;
    private int textureRotation;
    private Runnable lensListener;
    private WideLens[] lenses;
    private boolean wide;
    private int route;
    private boolean wideUnavailable;
    private volatile int generation;
    private volatile boolean classic;
    // Ignore already queued camera results when the player requests a fresh calibration.
    private int calibrationRequest;

    // Owned by the camera thread, including all preview callbacks.
    private Camera camera;
    private WideCamera wideCamera;
    private int appliedCalibration;
    private long lastFrame;
    private Interpreter model;
    private final float[][][][] output = new float[1][1][17][3];
    private final CaptureTracker tracker = new CaptureTracker();

    public MotionCamera(Context context, Listener listener) {
        this(context,listener,null,null);
    }

    MotionCamera(Context context,PositionListener steering,View targets){
        this(context,null,steering,targets);
    }

    MotionCamera(Context context,Listener listener,PositionListener steering,View targets){
        super(context);
        this.listener = listener;
        this.steering = steering;
        this.targets = targets;
        mode = listener == null ? Mode.STEER : Mode.RUN;
        position = steering == null ? null : new DriveControls.Position();
        setBackgroundColor(0xff112e37);
        preview = new TextureView(context);
        preview.setSurfaceTextureListener(this);
        preview.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->orientTexture());
        skeleton = listener == null ? null : new Skeleton(context);
        addView(preview, new LayoutParams(-1, -1, Gravity.CENTER));
        if (skeleton != null) addView(skeleton, new LayoutParams(-1, -1, Gravity.CENTER));
        if (targets != null) {
            targets.setVisibility(mode == Mode.RUN ? GONE : VISIBLE);
            addView(targets, new LayoutParams(-1, -1, Gravity.CENTER));
        }
    }

    // The phone follows the TV on the main thread. Keep the same surface, worker
    // and lens selection, but never interpret an old frame using the new mode.
    void captureMode(boolean race,boolean objects) {
        if (race ? steering == null : listener == null) return;
        Mode next = !race ? Mode.RUN : objects ? Mode.OBJECTS : Mode.STEER;
        if (mode == next) return;
        mode = next;
        if (race) tracker.gameState("", 0);
        if (skeleton != null) skeleton.setVisibility(race ? GONE : VISIBLE);
        if (targets != null) targets.setVisibility(race ? VISIBLE : GONE);
        if (active && preview.isAvailable()) openPreview();
        else closePreview(null);
    }

    public void start() {
        if (active) return;
        active = true;
        if (preview.isAvailable()) openPreview();
    }

    void classic(boolean enabled){
        if(classic==enabled)return;
        classic=enabled;
        if(active&&mode==Mode.RUN){
            skeleton.show(null,false);
            listener.onMotion("LOST",0,false,"保持站立，正在校准",Gait.IDLE);
        }
    }

    void gameState(String state, long now) {
        if (mode == Mode.RUN) tracker.gameState(state, now);
    }

    void retryPreview() {
        if (active && preview.isAvailable()) openPreview();
    }
    void recoverPreview(){
        // A driver may accept a requested rate but never deliver any buffers.
        if(worker!=null)worker.post(()->{
            if(requestedRateLens>=0)preferDeviceRate[requestedRateLens]=true;
        });
        retryPreview();
    }

    public void stop() {
        active = false;
        tracker.gameState("", 0);
        closePreview(null);
    }

    void setLensListener(Runnable changed){lensListener=changed;}
    boolean isRear(){return !front;}
    boolean isWide(){return !front&&wide;}
    String wideLabel(){
        return front||wideUnavailable||lenses==null||route>=lenses.length?null:lenses[route].label;
    }
    private void notifyLens(){if(lensListener!=null)lensListener.run();}
    void setWide(boolean selected){
        if(!active||front||selected==wide||selected&&wideLabel()==null)return;
        wide=selected;
        notifyLens();
        if(preview.isAvailable())openPreview();
    }

    public void flip() {
        front = !front;
        wideUnavailable=false;
        wide=false;
        route=0;
        notifyLens();
        if (active && preview.isAvailable()) openPreview();
    }

    public void calibrate() {
        if (mode != Mode.RUN || !active || !preview.isAvailable()) return;
        int token = generation;
        int request = ++calibrationRequest;
        if (worker != null) worker.post(() -> {
            if (token != generation) return;
            if ((camera == null && wideCamera == null) || SystemClock.elapsedRealtime() - lastFrame > 550) {
                main.post(() -> { if (token == generation) openPreview(); });
            } else {
                tracker.reset();
                appliedCalibration = request;
            }
        });
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
        if (active) openPreview();
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
        // Let the camera finish the current frame before freeing its surface.
        closePreview(surface);
        if (active) unavailable("正在启动相机",false);
        return false;
    }

    @Override protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
        if (thread != null) {
            thread.quitSafely();
            thread = null;
            worker = null;
        }
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        fitPreview();
    }

    private void fitPreview() {
        if (getWidth() == 0 || getHeight() == 0) return;
        int w = Math.min(getWidth(), Math.round(getHeight() * aspect));
        int h = Math.min(getHeight(), Math.round(getWidth() / aspect));
        preview.setLayoutParams(new LayoutParams(w, h, Gravity.CENTER));
        if (skeleton != null) skeleton.setLayoutParams(new LayoutParams(w, h, Gravity.CENTER));
        if (targets != null) targets.setLayoutParams(new LayoutParams(w, h, Gravity.CENTER));
    }

    // Camera1 applies display orientation at the source. A Camera2 TextureView
    // already accounts for sensor orientation but still needs display rotation.
    private void orientTexture(){
        int w=preview.getWidth(),h=preview.getHeight();
        if(w<=0||h<=0)return;
        Matrix m=new Matrix();
        if(textureRotation%180!=0)m.setScale((float)h/w,(float)w/h,w/2f,h/2f);
        if(textureRotation!=0)m.postRotate(-textureRotation,w/2f,h/2f);
        preview.setTransform(m);
    }

    private void showLens(int token,boolean mirrored,float ratio,int display){
        main.post(()->{
            if(token!=generation)return;
            aspect=ratio;
            front=mirrored;
            textureRotation=display;
            // Use a mirror for either racing lens. Pose previews mirror the selfie lens only.
            preview.setScaleX(mode!=Mode.RUN&&!mirrored?-1f:1f);
            fitPreview();
            orientTexture();
            notifyLens();
        });
    }

    private void unavailable(String message,boolean error){
        if(mode!=Mode.RUN)steering.onPreviewStatus(message,error);
        else listener.onMotion("LOST",0,false,message,Gait.IDLE);
    }

    private void closePreview(SurfaceTexture releaseAfter) {
        generation++;
        if (skeleton != null) skeleton.show(null, false);
        if (worker != null) {
            worker.post(() -> {
                releaseResources();
                if (releaseAfter != null) releaseAfter.release();
            });
        } else if (releaseAfter != null) {
            releaseAfter.release();
        }
    }

    private void openPreview() {
        SurfaceTexture surface = preview.getSurfaceTexture();
        if (!active || surface == null) return;
        if (worker == null) {
            thread = new HandlerThread("CloudHopPose");
            thread.start();
            worker = new Handler(thread.getLooper());
        }
        int token = ++generation;
        Mode session=mode;
        int request = calibrationRequest;
        int displayAngle = getDisplay() == null ? 0 : getDisplay().getRotation() * 90;
        float aspectRatio = getHeight() > 0 ? (float)getWidth() / getHeight() : .75f;
        // A small preview, a live controller and the calibration view must sample
        // the same sensor area. Never let a layout change crop the saved endpoints.
        boolean portrait = getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        float desired = session == Mode.RUN ? aspectRatio : portrait ? .75f : 16f/9f;
        boolean preferFront = front;
        boolean discover=lenses==null;
        WideLens selected=wide&&wideLabel()!=null?lenses[route]:null;
        if (skeleton != null) skeleton.show(null, false);
        unavailable("正在启动相机",false);
        worker.post(() -> {
            if (generation != token) return;
            releaseResources();
            if(discover){
                WideLens[] found=WideCamera.find(getContext());
                main.post(()->{
                    if(token!=generation)return;
                    lenses=found;
                    Log.i("CloudHopLens","Available rear wide: "+(found.length==0?"none":found[0].label));
                    notifyLens();
                });
            }
            if (session == Mode.STEER) position.reset();
            if (session == Mode.RUN) tracker.reset();
            appliedCalibration = request;
            lastFrame = SystemClock.elapsedRealtime();
            if(session!=Mode.OBJECTS)try {
                model = loadModel();
            } catch (IOException | RuntimeException | LinkageError e) {
                failed(token, "模型加载失败，正在自动重试", e);
                return;
            }
            if (generation != token) return;
            if(selected!=null){
                openWide(token,surface,displayAngle,desired,selected,session);
                return;
            }
            try {
                openDevice(token, surface, displayAngle, desired, preferFront,session);
            } catch (IOException | RuntimeException e) {
                failed(token, "无法使用相机，请检查授权或切换镜头", e);
            }
        });
    }

    private Interpreter loadModel() throws IOException {
        try (InputStream stream = getContext().getAssets().open("movenet.tflite")) {
            ByteBuffer buffer = ByteBuffer.allocateDirect(stream.available()).order(ByteOrder.nativeOrder());
            byte[] chunk = new byte[16384];
            int n;
            while ((n = stream.read(chunk)) != -1) buffer.put(chunk, 0, n);
            buffer.flip();
            return new Interpreter(buffer, new Interpreter.Options().setNumThreads(3).setUseXNNPACK(true));
        }
    }

    private static int[] fastest(Camera.Parameters params){
        List<int[]> rates=params.getSupportedPreviewFpsRange();
        if(rates==null||rates.isEmpty())return null;
        int[] low=new int[rates.size()],high=new int[rates.size()];
        for(int i=0;i<rates.size();i++){
            int[] pair=rates.get(i);
            if(pair!=null&&pair.length==2){low[i]=pair[0];high[i]=pair[1];}
        }
        int index=PreviewRate.pick(low,high,1000,60);
        return index<0?null:rates.get(index);
    }

    private void openDevice(int token, SurfaceTexture surface, int displayAngle,
                            float desired, boolean preferFront,Mode session) throws IOException {
        boolean fast=session==Mode.OBJECTS;
        Camera.CameraInfo info = new Camera.CameraInfo();
        int id = 0;
        int count = Camera.getNumberOfCameras();
        if (count < 1) throw new IOException("No camera available");
        for (int i = 0; i < count; i++) {
            Camera.getCameraInfo(i, info);
            if ((info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) == preferFront) {
                id = i;
                break;
            }
        }
        Camera.getCameraInfo(id, info);
        boolean mirrored = info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT;
        int rotation = (info.orientation + (mirrored ? displayAngle : -displayAngle) + 360) % 360;
        Camera device = camera = Camera.open(id);
        Camera.Parameters params = device.getParameters();
        Camera.Size chosen = params.getPreviewSize();
        // A 4:3 sensor view leaves more horizontal room for outstretched hands.
        desired = Math.max(desired, .75f);
        float best = Float.MAX_VALUE;
        for (Camera.Size s : params.getSupportedPreviewSizes()) {
            int side = Math.max(s.width, s.height);
            float ratio = rotation % 180 == 0 ? (float)s.width / s.height : (float)s.height / s.width;
            float score = Math.abs(ratio - desired) + Math.abs(side - 800) / 4500f;
            if (side < 640 || side > 1280) score += 1;
            if (score < best) {
                chosen = s;
                best = score;
            }
        }
        params.setPreviewSize(chosen.width, chosen.height);
        params.setPreviewFormat(ImageFormat.NV21);
        List<String> modes = params.getSupportedFocusModes();
        if (modes != null && modes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO)) {
            params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
        }
        // Some devices list rates that are incompatible with a particular
        // sensor + preview size. Keep an unmodified set for immediate fallback.
        int side=mirrored?0:1;
        boolean configured=false;
        if(fast&&!preferDeviceRate[side]){
            try{
                int[] fps=fastest(params);
                if(fps!=null){
                    Camera.Parameters tuned=device.getParameters();
                    tuned.setPreviewSize(chosen.width,chosen.height);
                    tuned.setPreviewFormat(ImageFormat.NV21);
                    if(params.getFocusMode()!=null)tuned.setFocusMode(params.getFocusMode());
                    tuned.setPreviewFpsRange(fps[0],fps[1]);
                    device.setParameters(tuned);
                    configured=true;
                    requestedRateLens=side;
                    Log.i("CloudHopLens","Preview FPS requested "+fps[0]+".."+fps[1]+" (x1000)");
                }
            }catch(RuntimeException unsupported){
                preferDeviceRate[side]=true;
                Log.i("CloudHopLens","Using default preview FPS");
            }
        }
        if(!configured)device.setParameters(params);
        Camera.Size size = device.getParameters().getPreviewSize();
        device.setDisplayOrientation(mirrored ? (360 - rotation) % 360 : rotation);
        device.setPreviewTexture(surface);
        float ratio = rotation % 180 == 0 ? (float)size.width / size.height : (float)size.height / size.width;
        showLens(token,mirrored,ratio,0);

        MoveNetInput input = fast?null:new MoveNetInput(size.width, size.height, rotation);
        if(fast)foreground=new MotionObject(size.width,size.height,rotation);
        device.setErrorCallback((code, current) -> {
            if (token == generation && camera == current) {
                failed(token, "相机中断，正在自动重试", new IOException("Camera error " + code));
            }
        });
        device.setPreviewCallbackWithBuffer((data, current) -> {
            if (token != generation || camera != current) return;
            try {
                if (data == null) throw new IllegalStateException("Invalid NV21 buffer");
                infer(token,session,input,data,ratio,mirrored);
                current.addCallbackBuffer(data);
            } catch (RuntimeException | LinkageError e) {
                failed(token, "识别中断，正在自动重试", e);
            }
        });
        // Two buffers bound work in flight, without queuing old frames.
        for (int i = 0; i < 2; i++) device.addCallbackBuffer(new byte[size.width * size.height * 3 / 2]);
        device.startPreview();
        Log.i("CloudHopLens",mirrored?"Front active":"Rear 1x active");
    }

    private void infer(int token,Mode session,MoveNetInput input,byte[] data,float ratio,boolean mirrored){
        if(token!=generation)return;
        if(session==Mode.OBJECTS){
            int request=resetScene;
            if(sceneSeen!=request){
                foreground.reset();
                sceneSeen=request;
            }
            long at=lastFrame=SystemClock.elapsedRealtime();
            float center=foreground.update(data,at);
            main.post(()->{
                if(token==generation&&request==resetScene&&SystemClock.elapsedRealtime()-at<130)
                    steering.onPreviewPosition(center,at,center>=0);
            });
            return;
        }
        model.run(input.convert(data), output);
        float[][] joints = output[0][0];
        input.unpad(joints);
        long inferredAt = lastFrame = SystemClock.elapsedRealtime();
        if (session == Mode.STEER) {
            float x=position.update(joints,inferredAt,ratio);
            boolean both=position.shoulders();
            main.post(()->{
                if(token==generation&&SystemClock.elapsedRealtime()-inferredAt<=350)
                    steering.onPreviewPosition(x,inferredAt,both);
            });
            return;
        }
        int calibration = appliedCalibration;
        // Classify before mirroring. MoveNet already identifies anatomical
        // left/right, and only the front-facing preview should flip.
        boolean classicFrame=classic;
        BodyMotion.Result result = tracker.update(joints, lastFrame, ratio, classicFrame);
        float[] points = new float[17 * 3];
        for (int i = 0; i < 17; i++) {
            points[3 * i] = mirrored ? 1 - joints[i][1] : joints[i][1];
            points[3 * i + 1] = joints[i][0];
            points[3 * i + 2] = joints[i][2];
        }
        main.post(() -> {
            if (token != generation || calibration != calibrationRequest || classicFrame!=classic
                    || SystemClock.elapsedRealtime() - inferredAt > 550) return;
            skeleton.show(points, result.calibrated);
            Move move = Move.parse(result.pose);
            String hint = move != null && !result.pose.equals("STAND") ? move.label : result.hint;
            listener.onMotion(result.pose, result.displacement, result.calibrated, hint, result.gait);
        });
    }

    private void openWide(int token,SurfaceTexture surface,int display,float desired,WideLens lens,Mode session){
        boolean fast=session==Mode.OBJECTS;
        try{
            wideCamera=new WideCamera(getContext(),worker,surface,lens,display,desired,new WideCamera.Listener(){
                MoveNetInput input;
                float ratio;
                @Override public void onFrame(byte[] frame){
                    if(token!=generation||wideCamera==null)return;
                    if(input==null&&foreground==null){
                        int w=wideCamera.width,h=wideCamera.height,angle=wideCamera.rotation;
                        if(fast)foreground=new MotionObject(w,h,angle);
                        else input=new MoveNetInput(w,h,angle);
                        ratio=angle%180==0?(float)w/h:(float)h/w;
                    }
                    infer(token,session,input,frame,ratio,false);
                }
                @Override public void onFailure(Exception error){wideFailed(token,error);}
            },fast);
            float ratio=wideCamera.rotation%180==0?(float)wideCamera.width/wideCamera.height:
                    (float)wideCamera.height/wideCamera.width;
            showLens(token,false,ratio,display);
            wideCamera.open(getContext());
        }catch(CameraAccessException|IOException|RuntimeException error){
            wideFailed(token,error);
        }
    }
    private void wideFailed(int token,Exception error){
        if(token!=generation)return;
        Log.w("CloudHopLens","Unable to stream selected rear lens",error);
        releaseResources();
        main.post(()->{
            if(token!=generation||!active||!wide)return;
            if(++route>=lenses.length){
                route=0;
                wide=false;
                wideUnavailable=true;
                Toast.makeText(getContext(),"广角暂时不可用，已切回 1×",Toast.LENGTH_SHORT).show();
            }
            notifyLens();
            if(preview.isAvailable())openPreview();
        });
    }

    private void failed(int token, String hint, Throwable cause) {
        if (token != generation) return;
        if(requestedRateLens>=0)preferDeviceRate[requestedRateLens]=true;
        Log.w(TAG, hint, cause);
        releaseResources();
        main.post(() -> {
            if (token != generation) return;
            if (skeleton != null) skeleton.show(null, false);
            unavailable(hint,true);
        });
    }

    private void releaseResources() {
        foreground=null;
        requestedRateLens=-1;
        if(wideCamera!=null){
            wideCamera.close();
            wideCamera=null;
        }
        if (camera != null) {
            Camera old = camera;
            camera = null;
            try {
                old.setPreviewCallbackWithBuffer(null);
                old.stopPreview();
            } catch (RuntimeException ignored) {
                // The OS may already have reclaimed the camera.
            }
            old.release();
        }
        if (model != null) {
            model.close();
            model = null;
        }
    }

    private static final class Skeleton extends View {
        private static final int[] BONES = {
            5,6, 5,7, 7,9, 6,8, 8,10, 5,11, 6,12, 11,12, 11,13, 13,15, 12,14, 14,16
        };
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        private float[] points;
        private boolean ready;

        Skeleton(Context context) {
            super(context);
            density = getResources().getDisplayMetrics().density;
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        void show(float[] points, boolean ready) {
            this.points = points;
            this.ready = ready;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            // Cover the last frame while the camera is stopped. Keep TextureView
            // drawable so its SurfaceTexture is allocated even on the first visit.
            if (points == null) canvas.drawColor(0xff112e37);
            float w = getWidth(), h = getHeight();
            int tint = ready ? 0xff67f4ca : 0xffffdc80;
            paint.setColor(tint);
            paint.setStrokeWidth(2.5f * density);
            float margin = 14 * density, l = 20 * density;
            for (int i = 0; i < 4; i++) {
                int sx = i % 2 == 0 ? 1 : -1, sy = i < 2 ? 1 : -1;
                float x = sx == 1 ? margin : w - margin, y = sy == 1 ? margin : h - margin;
                canvas.drawLine(x, y, x + sx * l, y, paint);
                canvas.drawLine(x, y, x, y + sy * l, paint);
            }
            if (points == null) return;
            paint.setStrokeWidth(2f * density);
            paint.setAlpha(185);
            for (int i = 0; i < BONES.length; i += 2) {
                int a = BONES[i] * 3, b = BONES[i + 1] * 3;
                if (points[a + 2] < .23f || points[b + 2] < .23f) continue;
                canvas.drawLine(points[a] * w, points[a+1] * h, points[b] * w, points[b+1] * h, paint);
            }
            for (int i = 5 * 3; i < points.length; i += 3) {
                if (points[i + 2] < .23f) continue;
                paint.setColor(tint);
                canvas.drawCircle(points[i] * w, points[i+1] * h, density * 3.5f, paint);
                paint.setColor(0xfffcfffb);
                canvas.drawCircle(points[i] * w, points[i+1] * h, density * 1.8f, paint);
            }
        }
    }
}
