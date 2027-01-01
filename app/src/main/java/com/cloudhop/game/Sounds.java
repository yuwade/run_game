package com.cloudhop.game;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Main-thread owner of a small bank of short, preloaded game effects. */
public final class Sounds {
    private static final String[] NAMES = {"count", "start", "jump", "duck", "score", "crash", "end", "vroom", "slam", "cheer"};
    private final SoundPool pool;
    private final Map<String, Cue> cues = new HashMap<>();
    private boolean released;

    private static final class Cue {
        final int id;
        boolean ready;
        long pendingUntil;
        int stream;
        Cue(int id) { this.id = id; }
    }

    public Sounds(Context context) {
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        pool = new SoundPool.Builder().setAudioAttributes(attrs).setMaxStreams(5).build();
        pool.setOnLoadCompleteListener(new SoundPool.OnLoadCompleteListener() {
            @Override public void onLoadComplete(SoundPool source, int id, int status) {
                if (released) return;
                for (Map.Entry<String, Cue> entry : cues.entrySet()) {
                    Cue cue = entry.getValue();
                    if (cue.id != id) continue;
                    if (status != 0) {
                        Log.w("CloudHop", "Cannot decode " + entry.getKey());
                        return;
                    }
                    cue.ready = true;
                    if (cue.pendingUntil > SystemClock.uptimeMillis()) play(entry.getKey());
                    return;
                }
            }
        });
        for (String name : NAMES) {
            try {
                int id = load(context, "sfx/" + name + ".wav");
                if (id == 0) throw new IOException("SoundPool refused sample");
                cues.put(name, new Cue(id));
            } catch (IOException e) {
                Log.w("CloudHop", "Cannot load " + name, e);
            }
        }
    }

    private int load(Context context, String path) throws IOException {
        AssetManager assets = context.getAssets();
        try (AssetFileDescriptor descriptor = assets.openFd(path)) {
            return pool.load(descriptor, 1);
        } catch (IOException compressed) {
            // openFd requires stored entries. Support APKs that compress WAVs too.
            File temp = File.createTempFile("cue", ".wav", context.getCacheDir());
            try {
                try (InputStream in = assets.open(path);
                     FileOutputStream out = new FileOutputStream(temp)) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
                }
                return pool.load(temp.getAbsolutePath(), 1);
            } finally {
                temp.delete();
            }
        }
    }

    public void play(String name) {
        Cue cue = cues.get(name);
        if (released || cue == null) return;
        if (!cue.ready) {
            // A first tap may race the asynchronous decoder. Never replay stale input.
            cue.pendingUntil = SystemClock.uptimeMillis() + 150;
            return;
        }
        cue.pendingUntil = 0;
        cue.stream = pool.play(cue.id, 1f, 1f, 1, 0, 1f);
    }

    void stopCountdown() {
        if (released) return;
        stop("count");
        stop("start");
    }

    private void stop(String name) {
        Cue cue = cues.get(name);
        if (cue == null) return;
        cue.pendingUntil = 0;
        if (cue.stream != 0) {
            pool.stop(cue.stream);
            cue.stream = 0;
        }
    }

    public void release() {
        if (released) return;
        released = true;
        pool.setOnLoadCompleteListener(null);
        pool.release();
        cues.clear();
    }
}
