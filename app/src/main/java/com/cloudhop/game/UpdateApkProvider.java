package com.cloudhop.game;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/** The installer receives a read grant for one versioned file, never a directory. */
public final class UpdateApkProvider extends ContentProvider {
    static final String TYPE="application/vnd.android.package-archive";
    private static final String AUTHORITY="com.cloudhop.game.updates";
    private static final String[] COLUMNS={OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};

    private static final String BACKUP_DIR="update-fallback";
    static File directory(Context context){
        File cache=context.getCacheDir();
        if(cache==null)throw new IllegalStateException("No cache directory");
        return new File(cache,"updates");
    }
    static File fallback(Context context){
        File files=context.getFilesDir();
        if(files==null)throw new IllegalStateException("No files directory");
        return new File(files,BACKUP_DIR);
    }
    static File apk(File dir,int code){return new File(dir,"CloudHop-"+code+".apk");}
    static Uri uri(File file){
        Uri.Builder path=new Uri.Builder().scheme("content").authority(AUTHORITY);
        if(BACKUP_DIR.equals(file.getParentFile().getName()))path.appendPath("fallback");
        return path.appendPath(file.getName()).build();
    }
    private File resolve(Uri value){
        String name=value.getLastPathSegment();
        if(name==null||!name.matches("CloudHop-[1-9][0-9]{0,9}[.]apk"))
            throw new IllegalArgumentException("Unknown update");
        File dir=value.getPathSegments().size()==2?fallback(getContext()):directory(getContext());
        File file=new File(dir,name);
        if(!uri(file).equals(value))throw new IllegalArgumentException("Invalid update path");
        return file;
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri value){resolve(value);return TYPE;}
    @Override public ParcelFileDescriptor openFile(Uri value,String mode) throws FileNotFoundException {
        if(!"r".equals(mode))throw new FileNotFoundException("Read only");
        return ParcelFileDescriptor.open(resolve(value),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri value,String[] columns,String selection,String[] args,String order){
        File file=resolve(value);
        if(columns==null)columns=COLUMNS;
        MatrixCursor result=new MatrixCursor(columns,1);
        MatrixCursor.RowBuilder row=result.newRow();
        for(String name:columns){
            if(OpenableColumns.DISPLAY_NAME.equals(name))row.add(file.getName());
            else if(OpenableColumns.SIZE.equals(name))row.add(file.length());
            else row.add(null);
        }
        return result;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
