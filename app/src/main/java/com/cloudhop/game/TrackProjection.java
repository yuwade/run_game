package com.cloudhop.game;

/** Pinhole projection, shared by the ground material and the objects planted on it. */
final class TrackProjection {
    private static final float FOCAL=420;
    private static final float REPEAT=890;
    static final float HALF_ROAD=.19f;

    // Match each painting's road width to the same lane markers in world space.
    enum Surface {
        GRASS(.412f,.316f), OCEAN(.437f,.36f), VOLCANO(.453f,.36f), POLAR(.455f,.39f),
        GALAXY(.443f,.786f);
        final float horizon, tileWidth;
        Surface(float horizon,float roadFraction){
            this.horizon=horizon;
            tileWidth=2*HALF_ROAD/roadFraction;
        }
    }

    static float depth(float z){return FOCAL/(FOCAL+z);}

    // Texture coordinates to screen, homogeneous coordinates. The camera advances
    // through the tile. Mirror tiling needs two lengths for the same orientation.
    static void matrix(float[] m,float width,float horizon,float feet,float distance,
                       int textureWidth,int textureHeight,float startX,float tileWidth){
        float sx=width*tileWidth/textureWidth;
        float p=-REPEAT/(textureHeight*FOCAL);
        float offset=1+(2.32f*REPEAT-distance%(2*REPEAT))/FOCAL;
        float middle=.5f*width;
        m[0]=sx; m[1]=middle*p; m[2]=middle*offset+sx*(startX-textureWidth*.5f);
        m[3]=0;  m[4]=horizon*p; m[5]=horizon*offset+feet-horizon;
        m[6]=0;  m[7]=p; m[8]=offset;
    }
}
