package com.cloudhop.game;

/** Horizontal endpoints in the mirrored camera preview, after letterboxing. */
final class DriveRange {
    static final DriveRange SMALL=new DriveRange(.28f,.72f);
    static final DriveRange NORMAL=new DriveRange(.175f,.825f);
    static final DriveRange LARGE=new DriveRange(.10f,.90f);
    static final float MIN_SPAN=.20f;

    final float left,right;

    private DriveRange(float left,float right){
        this.left=left;
        this.right=right;
    }

    private static boolean usable(float left,float right){
        // Allow for subtraction rounding at exact boundaries such as .7f - .5f.
        return left>=0 && right<=1 && right-left>=MIN_SPAN-1e-7f;
    }

    static DriveRange custom(float left,float right){
        return usable(left,right)?new DriveRange(left,right):null;
    }

    float axis(float center){
        if(!(center>=0&&center<=1))return -1;
        float x=(center-left)/(right-left);
        return x<.01f?0:x>.99f?1:x;
    }

    /** Sample only fresh observations, using their monotonic inference timestamps. */
    static final class Calibration {
        private static final long HOLD_MS=1200,MAX_GAP_MS=300;
        private static final float MAX_SWAY=.035f;
        private float left=-1,min,max;
        private long start,last;
        private int count;
        private double sum;
        private DriveRange result;

        void reset(){
            left=-1;
            result=null;
            count=0;
        }

        int step(){return result!=null?2:left>=0?1:0;}
        float left(){return left;}
        DriveRange result(){return result;}
        float progress(){
            if(result!=null)return 1;
            return count==0?0:(last-start)/(float)HOLD_MS;
        }

        void sample(float center,long nowMillis){
            if(result!=null)return;
            if(nowMillis<0||!(left<0?usable(center,1):usable(left,center))){
                count=0;
                return;
            }

            // Limit the spread of the entire hold, so a slow walk cannot look
            // stationary just because adjacent frames are close together.
            if(count==0||nowMillis<last||nowMillis-last>MAX_GAP_MS
                    ||Math.max(max,center)-Math.min(min,center)>MAX_SWAY){
                start=last=nowMillis;
                min=max=center;
                sum=center;
                count=1;
                return;
            }
            if(nowMillis==last)return;
            last=nowMillis;
            min=Math.min(min,center);
            max=Math.max(max,center);
            sum+=center;
            count++;
            if(last-start<HOLD_MS)return;

            float endpoint=(float)(sum/count);
            if(left<0)left=endpoint;
            else result=custom(left,endpoint);
            count=0;
        }
    }
}
