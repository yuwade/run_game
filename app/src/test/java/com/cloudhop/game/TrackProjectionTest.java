package com.cloudhop.game;

import com.cloudhop.game.TrackProjection.Surface;

/** A painted spot on the ground must stay under a marker at the same course position. */
public final class TrackProjectionTest {
    private static final float F=540*.805f;
    private static void close(double a,double b){
        if(!(Math.abs(a-b)<.02))throw new AssertionError(a+" vs "+b);
    }
    private static void check(float w,float d,float z,int tw,int th,int start,int side,Surface surface){
        float[] m=new float[9];
        float h=540*surface.horizon;
        TrackProjection.matrix(m,w,h,F,d,tw,th,start,surface.tileWidth);
        double halfRoad;
        switch(surface){
            case GRASS:halfRoad=.158;break;
            case POLAR:halfRoad=.195;break;
            case GALAXY:halfRoad=.393;break;
            default:halfRoad=.18;
        }
        double u=(.5+side*halfRoad)*tw-start;
        double v=(2.32-(d%1780+z)/890)*th;
        double den=m[6]*u+m[7]*v+m[8];
        double x=(m[0]*u+m[1]*v+m[2])/den;
        double y=(m[3]*u+m[4]*v+m[5])/den;
        double k=TrackProjection.depth(z);
        close(x,w*(.5+side*.19*k));
        close(y,h+(F-h)*k);
    }
    public static void main(String[] args){
        for(float w:new float[]{920,960,1200,1280}){
            for(float d:new float[]{0,95,889.99f,890.01f,1779.99f,1780,1780.01f,83421}){
                for(float z:new float[]{-146,-45,0,237,1160,2100}){
                    for(int side=-1;side<=1;side++){
                        for(Surface surface:Surface.values()){
                            check(w,d,z,1254,1254,0,side,surface);
                            check(w,d,z,627,313,0,side,surface);
                            check(w,d,z,627,313,471,side,surface);
                        }
                    }
                }
            }
        }
        System.out.println("Grass, reef, volcano, glacier and galaxy tracks align with markers at four landscape widths, both texture scales and tile boundaries");
    }
}
