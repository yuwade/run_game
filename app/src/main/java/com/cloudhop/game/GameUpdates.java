package com.cloudhop.game;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.widget.ProgressBar;
import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** A check is initiated only by the home button. An APK transfer needs a second, explicit choice. */
final class GameUpdates {
    private final MainActivity host;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> job;
    private volatile int token;
    private AlertDialog dialog;
    private boolean foreground;
    private Runnable pending;
    private UpdateRelease awaitingPermission;

    GameUpdates(MainActivity host){this.host=host;}

    void resume(){
        foreground=true;
        if(awaitingPermission!=null){
            UpdateRelease release=awaitingPermission;
            awaitingPermission=null;
            if(!host.inMenu())return;
            if(allowed())download(release); // Re-check the private cache after leaving for Settings.
            else message("更新未安装","尚未允许安装。可以稍后从主页重新检查更新。");
        }else if(pending!=null){
            Runnable action=pending;
            pending=null;
            action.run();
        }
    }
    void pause(){foreground=false;}
    void close(){
        cancel();
        worker.shutdownNow();
        main.removeCallbacksAndMessages(null);
        if(dialog!=null)dialog.dismiss();
    }
    private void cancel(){
        token++;
        if(job!=null)job.cancel(true);
        job=null;
        pending=null;
    }
    private void finish(int id,Runnable action){
        main.post(()->{
            if(id!=token)return;
            job=null;
            if(!host.inMenu())return;
            Runnable deliver=()->{
                if(id!=token||!host.inMenu())return;
                if(dialog!=null)dialog.dismiss();
                action.run();
            };
            if(foreground)deliver.run();else pending=deliver;
        });
    }
    private void message(String title,String text){
        dialog=new AlertDialog.Builder(host).setTitle(title).setMessage(text)
            .setPositiveButton("知道了",null).show();
    }
    private ProgressBar progress(String title,boolean loading){
        int pad=(int)(host.getResources().getDisplayMetrics().density*24);
        ProgressBar bar=new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        bar.setPadding(pad,pad,pad,pad/2);
        bar.setMax(100);
        bar.setIndeterminate(loading);
        dialog=new AlertDialog.Builder(host).setTitle(title).setView(bar)
            .setNegativeButton("取消",(d,w)->cancel()).setOnCancelListener(d->cancel()).show();
        return bar;
    }

    void manual(){
        if(!foreground||!host.inMenu()||(dialog!=null&&dialog.isShowing()))return;
        int id=++token;
        progress("正在检查更新",true);
        job=worker.submit(()->{
            try{
                PackageInfo current=host.getPackageManager().getPackageInfo(host.getPackageName(),0);
                UpdateRelease release=UpdateRelease.parse(UpdateDownload.manifest(),host.getPackageName());
                cleanOldFiles(UpdateRelease.version(current),false);
                cleanOldFiles(UpdateRelease.version(current),true);
                Log.i("CloudHop","Checked game release "+release.code);
                finish(id,()->{
                    if(release.code<=UpdateRelease.version(current)){
                        message("已是最新版本",host.getTitle()+" "+current.versionName);
                        return;
                    }
                    String text=String.format(Locale.CHINA,"当前版本 %s　·　安装包 %.1f MB",
                        current.versionName,release.size/1048576.0);
                    if(!release.notes.isEmpty())text+="\n\n"+release.notes;
                    dialog=new AlertDialog.Builder(host).setTitle("发现新版本 "+release.name)
                        .setMessage(text).setNegativeButton("暂不更新",null)
                        .setPositiveButton("确认更新",(d,w)->download(release)).show();
                });
            }catch(Exception e){
                Log.w("CloudHop","Update check failed: "+e.getClass().getSimpleName());
                finish(id,()->message("未能检查更新","请检查网络连接，稍后再试。游戏仍可正常使用。"));
            }
        });
    }

    private void cleanOldFiles(long installed,boolean fallback){
        try{
            File dir=fallback?UpdateApkProvider.fallback(host):UpdateApkProvider.directory(host);
            cleanDirectory(dir,installed);
        }catch(RuntimeException ignored){
            // A missing cache on TV must not block the version dialog or the fallback path.
        }
    }
    private static void cleanDirectory(File dir,long installed){
        File[] files=dir.listFiles();
        if(files==null)return;
        for(File file:files){
            String name=file.getName();
            if(name.matches("CloudHop-[1-9][0-9]{0,9}[.]apk") &&
                Long.parseLong(name.substring(9,name.length()-4))<=installed)file.delete();
            else if(name.startsWith(".cloudhop-")&&name.endsWith(".part")&&
                System.currentTimeMillis()-file.lastModified()>86400000)file.delete();
        }
    }

    static File fetch(Context context,UpdateRelease release,UpdateDownload.Progress progress) throws IOException {
        File cache;
        try{cache=UpdateApkProvider.directory(context);}
        catch(RuntimeException unavailable){cache=null;}
        if(cache!=null){
            File target=UpdateApkProvider.apk(cache,release.code);
            try{
                UpdateDownload.fetch(release.code,release.size,release.sha256,target,progress);
                return target;
            }catch(UpdateDownload.Failure error){
                if(!error.storage)throw error;
                Log.w("CloudHop","Private update cache unavailable, trying files directory");
            }
        }
        File backup=UpdateApkProvider.apk(UpdateApkProvider.fallback(context),release.code);
        UpdateDownload.fetch(release.code,release.size,release.sha256,backup,progress);
        return backup;
    }
    private void download(UpdateRelease release){
        int id=++token;
        ProgressBar bar=progress("正在准备更新",false);
        job=worker.submit(()->{
            try{
                File apk=fetch(host,release,new UpdateDownload.Progress(){
                    private int last=-1;
                    public boolean keepGoing(int percent){
                        if(token!=id)return false;
                        if(percent==last)return true;
                        boolean restarting=percent<last;
                        last=percent;
                        main.post(()->{
                            if(token!=id)return;
                            bar.setProgress(percent);
                            dialog.setTitle(percent==100?"正在校验安装包":
                                restarting?"正在重新下载":percent==0?"正在连接下载服务":"正在下载更新　"+percent+"%");
                        });
                        return true;
                    }
                });
                if(token!=id)return;
                release.verify(host,apk);
                Log.i("CloudHop","Verified update "+release.code);
                finish(id,()->install(release,apk));
            }catch(UpdateDownload.Failure e){
                failed(id,release,"安装包下载失败",e.getMessage(),e,true);
            }catch(UpdateRelease.VerificationError e){
                failed(id,release,"安装包校验失败",e.getMessage(),e,false);
            }catch(Exception e){
                failed(id,release,"更新中断","系统无法完成更新，请稍后重试。",e,true);
            }
        });
    }
    private void failed(int id,UpdateRelease release,String title,String reason,Exception error,boolean retry){
        if(id!=token)return;
        Throwable cause=error.getCause()==null?error:error.getCause();
        Log.w("CloudHop",title+" ("+cause.getClass().getSimpleName()+") "+reason);
        finish(id,()->{
            String text=reason+"当前版本已保留。";
            if(retry)text+="\n\n也可用浏览器或 U 盘覆盖安装\n"+UpdateDownload.BASE+"/CloudHop.apk";
            dialog=new AlertDialog.Builder(host).setTitle(title).setMessage(text)
                .setNegativeButton("关闭",null)
                .setPositiveButton(retry?"重试":"重新检查",(d,w)->{
                    d.dismiss();
                    if(retry)download(release);else manual();
                }).show();
        });
    }

    private boolean allowed(){
        try{return host.getPackageManager().canRequestPackageInstalls();}
        catch(RuntimeException unsupported){return false;}
    }
    private void install(UpdateRelease release,File apk){
        if(!allowed()){
            dialog=new AlertDialog.Builder(host).setTitle("允许安装游戏更新")
                .setMessage("安装包已通过校验。请在系统设置中允许「"+host.getTitle()+"」安装应用，然后返回游戏确认安装。")
                .setNegativeButton("稍后",null)
                .setPositiveButton("去设置",(d,w)->{
                    awaitingPermission=release;
                    try{
                        host.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:"+host.getPackageName())));
                    }catch(RuntimeException unsupported){
                        awaitingPermission=null;
                        unsupported();
                    }
                }).show();
            return;
        }
        Intent view=new Intent(Intent.ACTION_VIEW)
            .setDataAndType(UpdateApkProvider.uri(apk),UpdateApkProvider.TYPE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{host.startActivity(view);}
        catch(RuntimeException ex){unsupported();}
    }
    private void unsupported(){
        message("无法打开系统安装界面","可在浏览器中访问 "+UpdateDownload.BASE+"/CloudHop.apk 下载同一安装包。");
    }
}
