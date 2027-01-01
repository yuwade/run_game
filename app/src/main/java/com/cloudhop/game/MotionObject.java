package com.cloudhop.game;

import java.util.Arrays;

/**
 * Horizontal foreground tracking for a fixed phone. The reference is the
 * stationary scene, not the previous frame: a moving object is one target,
 * not the two edges it left and entered. No frame-sized work per callback.
 */
final class MotionObject {
    private static final int W=128,H=72,N=W*H,MIN_AREA=12;
    private final int[] offset=new int[N], previous=new int[N], image=new int[N];
    private final int[] levels=new int[511],area=new int[W],motion=new int[W],edges=new int[W];
    private final float[] background=new float[N];
    private final boolean[] mask=new boolean[N];
    private final int[] contrast=new int[W], perimeter=new int[W];
    private final int[] tiles=new int[16];
    private final int stride,dx,dy;
    private long last=-1;
    private float position=-1;
    private int left,right;

    MotionObject(int width,int height,int angle){
        if(width<2||height<2||!(angle==0||angle==90||angle==180||angle==270))
            throw new IllegalArgumentException("Invalid camera geometry");
        stride=width;
        boolean rotated=angle%180!=0;
        int cols=rotated?H:W,rows=rotated?W:H;
        dx=Math.min(width-1,Math.max(1,width/(2*cols)));
        dy=Math.min(height-1,Math.max(1,height/(2*rows)));
        // The preview mirrors both lenses. Map the sampling grid back through
        // that mirror and display rotation once when the camera is opened.
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            float u=1-(x+.5f)/W,v=(y+.5f)/H;
            float sx,sy;
            switch(angle){
                case 90: sx=v;sy=1-u;break;
                case 180:sx=1-u;sy=1-v;break;
                case 270:sx=1-v;sy=u;break;
                default:sx=u;sy=v;
            }
            int ix=Math.max(0,Math.min(width-1-dx,(int)(sx*width)-dx/2));
            int iy=Math.max(0,Math.min(height-1-dy,(int)(sy*height)-dy/2));
            offset[y*W+x]=iy*stride+ix;
        }
    }

    void reset(){last=-1;position=-1;}

    private float rebase(long now){
        for(int i=0;i<N;i++)background[i]=previous[i]=image[i];
        last=now;
        return position=-1;
    }

    private void boundary(int i,int j){
        if(mask[i]==mask[j])return;
        int col=(mask[i]?i:j)%W;
        int gradient=Math.abs(image[i]-image[j]);
        contrast[col]+=gradient;
        edges[col]+=gradient-Math.abs(background[i]-background[j]);
        perimeter[col]++;
    }

    float update(byte[] y,long now){
        int row=dy*stride;
        Arrays.fill(levels,0);
        for(int i=0;i<N;i++){
            int p=offset[i];
            int value=((y[p]&255)+(y[p+dx]&255)+(y[p+row]&255)+(y[p+row+dx]&255)+2)>>2;
            image[i]=value;
            levels[255+value-(int)background[i]]++;
        }
        if(last<0||now<last||now-last>450)return rebase(now);
        long dt=Math.max(1,now-last);
        last=now;
        // A room light or auto-exposure changes most of the image together.
        int median=0,sum=0;
        while(sum+levels[median]<N/2)sum+=levels[median++];
        int exposure=median-255;
        Arrays.fill(area,0);
        Arrays.fill(motion,0);
        Arrays.fill(tiles,0);
        Arrays.fill(edges,0);
        Arrays.fill(contrast,0);
        Arrays.fill(perimeter,0);
        int total=0;
        for(int i=0;i<N;i++){
            int x=i%W;
            int value=Math.max(0,Math.min(255,image[i]-exposure));
            image[i]=value;
            int change=Math.abs(value-previous[i]);
            previous[i]=value;
            if(change>=13)tiles[(i/(W*18))*4+x/32]++;
            mask[i]=Math.abs(value-background[i])>=16;
            // Measure the silhouette only. Interior wall texture disappears
            // behind a solid object and must not count against the new target.
            if(x>0)boundary(i,i-1);
            if(i>=W)boundary(i,i-W);
            if(!mask[i])continue;
            total++;
            area[x]++;
            if(change>=10)motion[x]++;
        }
        int busy=0;
        for(int n:tiles)if(n>N/16/7)busy++;
        // A moving camera cannot supply an absolute track. Discard the
        // old scene rather than translating camera shake into full throttle.
        if(busy>=12||total>N*.58f||Math.abs(exposure)>95){
            for(int i=0;i<N;i++)image[i]=Math.max(0,Math.min(255,image[i]+exposure));
            return rebase(now);
        }

        int bestL=-1,bestR=-1;
        float bestScore=0,target=-1;
        for(int x=0;x<W;){
            if(area[x]<2){x++;continue;}
            int l=x,r=x,pixels=0,moving=0,edge=0,weighted=0,columns=0,border=0,energy=0;
            while(x<W&&x<=r+3){
                if(area[x]>=2){
                    r=x;
                    pixels+=area[x];
                    moving+=motion[x];
                    edge+=edges[x];
                    border+=perimeter[x];
                    energy+=contrast[x];
                    weighted+=area[x]*x;
                    columns++;
                }
                x++;
            }
            if(pixels<MIN_AREA||columns<2||r-l>W*.72f||pixels<3*columns)continue;
            float center=(weighted/(float)pixels+.5f)/W;
            boolean same=position>=0&&r>=left-2&&l<=right+2;
            // Only a new motion can acquire a target. A stationary target
            // remains valid while its foreground is still in the live frame.
            if(!same&&(moving<2||energy<10*border&&edge< -10*border))continue;
            float quality=Math.max(.35f,Math.min(1.65f,1+edge/(float)(pixels*24)));
            float score=quality*(pixels+moving*2f);
            if(same)score*=1.45f;
            if(position>=0)score/=1+Math.abs(center-position);
            if(score>bestScore){bestScore=score;bestL=l;bestR=r;target=center;}
        }

        // Learn slow changes outside the tracked subject. Never absorb a
        // stationary player during the countdown, calibration or a long wait.
        float alpha=1-(float)Math.exp(-dt/550.0);
        for(int i=0;i<N;i++){
            int x=i%W;
            if(bestL>=0&&x>=bestL-1&&x<=bestR+1)continue;
            background[i]+=(image[i]-background[i])*alpha;
        }
        left=bestL;
        right=bestR;
        if(target<0||position<0||Math.abs(target-position)>.025f)return position=target;
        if(Math.abs(target-position)>.0025f)position+=(target-position)*dt/(dt+22f);
        return position;
    }
}
