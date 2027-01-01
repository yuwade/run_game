package com.cloudhop.game;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;

/** Metadata is a hint. Only a higher-version APK from our installed signer may be used. */
final class UpdateRelease {
    final int code;
    final long size;
    final String name, sha256, notes;

    private UpdateRelease(int code,String name,long size,String sha256,String notes){
        this.code=code;this.name=name;this.size=size;this.sha256=sha256;this.notes=notes;
    }

    static UpdateRelease parse(String json,String packageName) throws JSONException {
        JSONObject o=new JSONObject(json);
        long code=o.getLong("versionCode"), size=o.getLong("size");
        String name=o.getString("versionName"), hash=o.getString("sha256");
        String notes=o.optString("notes","").trim();
        if(!packageName.equals(o.getString("packageName")) || code<1 || code>Integer.MAX_VALUE ||
            !UpdateDownload.url((int)code).equals(o.getString("url")) ||
            size<=0 || size>160L*1024*1024 || !hash.matches("[a-f0-9]{64}") ||
            !name.matches("[0-9]+([.][0-9]+)+") || name.length()>30 || notes.length()>360)
            throw new JSONException("Invalid release metadata");
        return new UpdateRelease((int)code,name,size,hash,notes);
    }

    static long version(PackageInfo info){
        return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
    }

    static final class VerificationError extends IOException {
        private VerificationError(String message){super(message);}
    }

    private void checkPackage(String packageName,PackageInfo current,PackageInfo next) throws VerificationError {
        if(current==null||next==null||next.applicationInfo==null)
            throw new VerificationError("系统未能读取应用或安装包信息，请使用官方安装包由系统验证。");
        if(!packageName.equals(current.packageName)||!packageName.equals(next.packageName))
            throw new VerificationError("安装包与当前应用的包名不一致，已停止更新。");
        if(version(next)!=code||!name.equals(next.versionName))
            throw new VerificationError("安装包版本与发布信息不符，请重新检查更新。");
        if(code<=version(current))
            throw new VerificationError("安装包版本不高于当前版本，请重新检查更新。");
        if(next.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT)
            throw new VerificationError("当前系统版本过低，无法安装此版本。");
    }

    private static Signature single(Signature[] signers) throws VerificationError {
        if(signers==null||signers.length==0)return null;
        if(signers.length!=1||signers[0]==null||signers[0].toByteArray().length==0)
            throw new VerificationError("应用签名数量或格式异常，已停止更新。");
        return signers[0];
    }

    private static Signature activeSigner(PackageInfo info) throws VerificationError {
        if(info.signingInfo==null)return null;
        if(info.signingInfo.hasMultipleSigners()||info.signingInfo.hasPastSigningCertificates())
            throw new VerificationError("检测到多个签名或签名变更，已停止更新。");
        return single(info.signingInfo.getApkContentsSigners());
    }

    // Keep the first observed certificate across both reads. Neither legacy
    // fields nor a retry may replace an identity already reported by Android.
    private static Signature consistent(Signature expected,Signature observed) throws VerificationError {
        if(expected==null)return observed;
        if(observed!=null&&!expected.equals(observed))
            throw new VerificationError("安装包签名与当前应用不一致，已停止更新。");
        return expected;
    }

    void verify(Context context,File apk) throws VerificationError {
        boolean modern=Build.VERSION.SDK_INT>=28;
        int flags=modern?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        Signature expected=null;
        while(true){
            PackageInfo current,next;
            try{
                PackageManager pm=context.getPackageManager();
                String packageName=context.getPackageName();
                current=pm.getPackageInfo(packageName,flags);
                next=pm.getPackageArchiveInfo(apk.getAbsolutePath(),flags);
                checkPackage(packageName,current,next);
            }catch(PackageManager.NameNotFoundException|RuntimeException|LinkageError e){
                throw new VerificationError("系统未能读取应用或安装包信息，请使用官方安装包由系统验证。");
            }
            try{
                Signature installed=single(current.signatures),incoming=single(next.signatures);
                expected=consistent(expected,installed);
                expected=consistent(expected,incoming);
                if(modern){
                    installed=activeSigner(current);
                    incoming=activeSigner(next);
                    expected=consistent(expected,installed);
                    expected=consistent(expected,incoming);
                }
                if(installed!=null&&incoming!=null)return;
            }catch(RuntimeException|LinkageError e){
                throw new VerificationError("系统读取签名时出错，已停止更新。");
            }
            // Some TV parsers need the old flag to collect certificates.
            // On API 28+ that field alone can identify a past signer, so
            // always require SigningInfo for both packages, even on retry.
            if((flags&PackageManager.GET_SIGNATURES)!=0)
                throw new VerificationError("系统未返回签名信息，请使用官方安装包由系统验证。");
            flags|=PackageManager.GET_SIGNATURES;
        }
    }
}
