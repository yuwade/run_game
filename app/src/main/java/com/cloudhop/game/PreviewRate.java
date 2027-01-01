package com.cloudhop.game;

/** Camera1 advertises thousandths of a frame per second and Camera2 whole fps.
 * Only request an actual range from the camera's ordinary preview list. */
final class PreviewRate {
    private PreviewRate(){}

    // Both outputs use the same capture request. Round to accommodate e.g.
    // 29.97 Hz and 59.94 Hz. Missing metadata gives no evidence for 60 fps.
    static int limit(long textureNs,long yuvNs){
        long longest=Math.max(textureNs,yuvNs);
        if(longest<=0)return 30;
        int cap=textureNs<=0||yuvNs<=0?30:60;
        return (int)Math.min(cap,Math.round(1_000_000_000d/longest));
    }

    /** Prefer a steady rate if two ranges have the same ceiling. A -1 leaves
     * the device's default intact, including on devices with malformed metadata. */
    static int pick(int[] low,int[] high,int units,int limitFps){
        if(low==null||high==null||low.length!=high.length||limitFps<=0
                ||units!=1&&units!=1000)return -1;
        int cap=Math.min(60,limitFps)*units,best=-1;
        for(int i=0;i<low.length;i++){
            if(low[i]<=0||high[i]<low[i]||high[i]>cap)continue;
            if(best<0||high[i]>high[best]||high[i]==high[best]&&low[i]>low[best])best=i;
        }
        return best;
    }
}
