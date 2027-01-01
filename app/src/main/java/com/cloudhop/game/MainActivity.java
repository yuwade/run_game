package com.cloudhop.game;

import android.app.Activity;
import android.view.KeyEvent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Build;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.text.InputType;
import android.media.AudioManager;

public class MainActivity extends Activity {
    private GameView game;
    private GameUpdates updates;
    boolean television;
    private boolean onTelevision(){
        PackageManager pm=getPackageManager();
        int type=getResources().getConfiguration().uiMode&Configuration.UI_MODE_TYPE_MASK;
        return this instanceof TvActivity || type==Configuration.UI_MODE_TYPE_TELEVISION
                || pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
                || pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
                || !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(game!=null && television && game.remote(event))return true;
        // Boxes with a phone profile can enter the TV interface with a D-pad.
        if(!television&&game!=null&&game.atHome()&&event.getAction()==KeyEvent.ACTION_DOWN
                && event.getRepeatCount()==0&&TvRemote.directional(event.getKeyCode())){
            startActivity(new Intent(this,TvActivity.class));
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    static void full(Activity activity) {
        activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT>=28) {
            WindowManager.LayoutParams attrs=activity.getWindow().getAttributes();
            attrs.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            activity.getWindow().setAttributes(attrs);
        }
        activity.getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|
            View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    static void network(Activity activity,LanLink link) {
        network(activity,link,link::setPeerAddress);
    }
    static void network(Activity activity,LanLink link,java.util.function.Consumer<String> select) {
        EditText input=new EditText(activity);
        input.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789."));
        input.setRawInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setHint("对方设备的 IPv4 地址");
        input.setSingleLine();
        input.setTextColor(Color.rgb(14,68,93));
        int pad=(int)(24*activity.getResources().getDisplayMetrics().density);
        input.setPadding(pad,pad,pad,pad);
        String local=link.localAddress();
        AlertDialog dialog=new AlertDialog.Builder(activity)
            .setTitle("局域网配对")
            .setMessage("本机 IP  "+(local.isEmpty()?"尚未连接局域网":local)+"\n\n游戏端和采集手机需连接同一局域网，可用 Wi-Fi 或网线。自动配对失败时，可在任意一端输入对方的地址。")
            .setView(input)
            .setNegativeButton("取消",null)
            .setNeutralButton("恢复自动", (d,i)->select.accept(""))
            .setPositiveButton("连接",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String ip=input.getText().toString().trim();
            if(ip.equals(local)||!android.util.Patterns.IP_ADDRESS.matcher(ip).matches()||ip.contains(":")
                ||ip.startsWith("0.")||ip.startsWith("127.")||Integer.parseInt(ip.split("\\.")[0])>=224) {
                input.setError("请填写对方设备的 IPv4 地址");
                return;
            }
            select.accept(ip);
            dialog.dismiss();
        });
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        full(this);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        television=onTelevision();
        game=new GameView(this);
        updates=new GameUpdates(this);
        setContentView(game);
        if(state==null)game.shortcut(getIntent().getAction());
    }
    boolean inMenu(){return game.atHome()&&!isFinishing()&&!isDestroyed();}
    void checkUpdates(){updates.manual();}
    void openRace(){startActivity(new Intent(this,RaceActivity.class).putExtra("tv",television));}
    void openCamera(){ if(!television)startActivity(new Intent(this,CameraActivity.class)); }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)full(this);
    }
    @Override public void onBackPressed(){ if(!game.back()) super.onBackPressed(); }
    @Override protected void onResume(){ super.onResume(); game.resume(); updates.resume(); }
    @Override protected void onPause(){ updates.pause(); game.suspend(); super.onPause(); }
    @Override protected void onDestroy(){ updates.close(); game.release(); super.onDestroy(); }
}
