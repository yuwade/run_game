package com.cloudhop.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A route is either an advertised zoom-out ratio or a separately selectable wider lens. */
final class WideLens {
    final String id,physicalId,label;
    final float ratio;
    final boolean zoom;

    private WideLens(String id,String physicalId,float ratio,boolean zoom){
        this.id=id;
        this.physicalId=physicalId;
        this.ratio=ratio;
        this.zoom=zoom;
        String value=String.format(Locale.ROOT,"%.2f",ratio);
        if(value.endsWith("0"))value=value.substring(0,value.length()-1);
        label=(zoom?"":"≈")+value+"×";
    }

    static final class Choices {
        private final List<WideLens> routes=new ArrayList<>();
        private final float mainScale;
        Choices(float mainFocal,float mainWidth){
            mainScale=scale(mainFocal,mainWidth);
        }
        private static float scale(float focal,float width){
            return width>0&&focal>0&&Float.isFinite(width)&&Float.isFinite(focal)?focal/width:0;
        }
        void range(String id,float min,float max){
            if(!(min>0&&min<.995f&&max>=1))return;
            routes.add(new WideLens(id,null,Math.max(.5f,min),true));
        }
        void separate(String id,String physical,float focal,float width){
            // Compare fields of view, not just millimetres. A short focal length
            // on a tiny macro sensor need not be wider than the main camera.
            if(!(mainScale>0))return;
            float relative=scale(focal,width)/mainScale;
            if(relative>=.15f&&relative<=.9f)routes.add(new WideLens(id,physical,relative,false));
        }
        WideLens[] ranked(){
            routes.sort((a,b)->Float.compare(a.score(),b.score()));
            return routes.toArray(new WideLens[0]);
        }
    }

    private float score(){
        // Prefer the vendor-calibrated zoom range over a similar optical estimate.
        return Math.abs(ratio-.5f)+(zoom?0:physicalId==null?.045f:.055f);
    }
}
