package com.cloudhop.game;

import android.content.SharedPreferences;

/** Shared camera steering settings for local play and the paired phone. */
final class CapturePreferences {
    private CapturePreferences(){}

    static void load(SharedPreferences p,RangeMenu ranges){
        ranges.objects=p.getBoolean("drive_objects",true);
        ranges.restore(p.getInt("drive_mode",RangeMenu.LARGE),p.getInt("drive_lens",RangeMenu.FRONT));
        for(int i=RangeMenu.FRONT;i<=RangeMenu.WIDE;i++){
            ranges.restorePoints(i,p.getFloat("drive_left_"+i,-1),p.getFloat("drive_right_"+i,-1));
        }
    }

    static boolean select(SharedPreferences p,RangeMenu ranges,int index){
        if(!ranges.select(index))return false;
        SharedPreferences.Editor edit=p.edit().putInt("drive_mode",index);
        if(index==RangeMenu.CUSTOM){
            edit.putFloat("drive_left_"+ranges.lens,ranges.active().left)
                .putFloat("drive_right_"+ranges.lens,ranges.active().right);
        }
        edit.apply();
        return true;
    }
}
