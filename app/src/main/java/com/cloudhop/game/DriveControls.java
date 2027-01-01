package com.cloudhop.game;

/** Pure steering filters. All times are monotonic milliseconds. */
final class DriveControls {
    private DriveControls(){}

    /** MoveNet supplies upright, unmirrored [y,x,confidence] landmarks. */
    static final class Position {
        private float center=-1,raw=-1,previousStep,shoulderY,shoulderWidth;
        private long last,lastShoulders;
        private boolean both;

        void reset(){
            center=raw=-1;
            previousStep=0;
            lastShoulders=-1;
            both=false;
        }

        /** True only when the latest accepted observation includes both shoulders. */
        boolean shoulders(){return both;}

        private static boolean visible(float[] p){
            return p[2]>=.22f && p[0]>=0 && p[0]<=1 && p[1]>=0 && p[1]<=1;
        }

        private static boolean pair(float[] l,float[] r,float aspect,float minWidth){
            float width=Math.abs(l[1]-r[1]);
            return visible(l)&&visible(r)&&width>=minWidth&&width<=.75f
                    &&Math.abs(l[0]-r[0])<=.82f*aspect*width;
        }

        private static float midpoint(float[] a,float[] b){return (a[1]+b[1])*.5f;}

        // A profile or a clipped shoulder is common on the outside lanes. Use
        // current landmarks only, after the player has established a track.
        // Strong multi-part observations can support a full crossing while a
        // single visible pair is trusted for only a fraction of a second.
        private float partial(float[][] joints,float aspect,long now){
            long age=now-lastShoulders;
            if(lastShoulders<0||age>2400||center<0&&age>300)return -1;
            float[] l=joints[5],r=joints[6],hl=joints[11],hr=joints[12];
            boolean hasL=visible(l),hasR=visible(r);
            if((!hasL&&l[2]>=.22f)||(!hasR&&r[2]>=.22f))return -1;
            if(hasL&&hasR&&!pair(l,r,aspect,.006f))return -1;
            float[] shoulder=hasL?l:hasR?r:null;
            if(shoulder!=null&&Math.abs(shoulder[0]-shoulderY)>.20f)return -1;
            float[] eyeL=joints[1],eyeR=joints[2];
            boolean eyes=pair(eyeL,eyeR,aspect,.008f)&&eyeL[2]>=.35f&&eyeR[2]>=.35f
                    &&Math.abs(eyeL[1]-eyeR[1])<.18f;
            float face=eyes?midpoint(eyeL,eyeR):-1;
            float eyeY=(eyeL[0]+eyeR[0])*.5f;
            float top=shoulder==null?shoulderY:shoulder[0];
            if(!(eyeY<top-.025f&&eyeY>top-.38f))face=-1;
            if(pair(hl,hr,aspect,.02f)&&hl[2]>=.35f&&hr[2]>=.35f){
                float hip=midpoint(hl,hr);
                float drop=(hl[0]+hr[0])*.5f-top;
                if(drop>.07f&&drop<.72f){
                    if(shoulder!=null&&Math.abs(hip-shoulder[1])<.21f)return hip;
                    if(face>=0&&Math.abs(hip-face)<.13f)return hip;
                    if(shoulder==null&&face<0&&age<=400&&Math.abs(1-hip-center)<.18f)return hip;
                }
            }
            if(face>=0&&shoulder!=null&&Math.abs(face-shoulder[1])<.21f)return face;
            return -1;
        }

        // Both camera previews are mirrors. No full-body reference or neutral pose is needed.
        float update(float[][] joints,long now,float aspect){
            both=false;
            long dt=now-last;
            if(dt<=0||dt>450)reset();
            last=now;
            float[] l=joints[5],r=joints[6];
            boolean full=pair(l,r,aspect,.035f);
            float x;
            if(full){
                x=midpoint(l,r);
                float[] hl=joints[11],hr=joints[12];
                if(pair(hl,hr,aspect,.02f)){
                    float hip=midpoint(hl,hr);
                    float drop=(hl[0]+hr[0]-l[0]-r[0])*.5f;
                    if(drop>.07f&&drop<.72f&&Math.abs(hip-x)<.12f)x+=.3f*(hip-x);
                }
            }else{
                x=partial(joints,aspect,now);
                // After a gap, accept incomplete poses only near the outer
                // edges, where a shoulder can actually be cropped by the lens.
                if(x<0||center<0&&x>.30f&&x<.70f){
                    // No steering while out of view. Retain only a short-lived
                    // shoulder reference so two coherent edge observations
                    // can reacquire after one blurred frame.
                    if(lastShoulders<0||now-lastShoulders>300)reset();
                    else {center=raw=-1;previousStep=0;}
                    return -1;
                }
            }

            float target=1-x;
            // A second person at a very different height must establish a new
            // track. Their horizontal movement cannot confirm this runner's step.
            if(full&&center>=0&&Math.abs((l[0]+r[0])*.5f-shoulderY)>.20f)reset();
            if(raw<0){raw=target;return -1;}
            // Compare consecutive observations, not a smoothed position that
            // trails a fast runner. A jump needs corroboration from another
            // sample at that spot, or a second step in the same direction.
            float step=target-raw;
            float limit=.14f+.0012f*Math.min(150,dt);
            // At 8–10 Hz a sprint can cross most of a lane in a single frame.
            // Only relax the jump guard when face, shoulders and hips agree
            // with the established track, never for a lone shoulder estimate.
            if(full&&center>=0&&Math.abs(step)>limit&&Math.abs(step)<=Math.min(.42f,.04f+.0036f*dt)
                    &&Math.abs((l[0]+r[0])*.5f-shoulderY)<.09f
                    &&Math.abs(Math.abs(l[1]-r[1])-shoulderWidth)<.06f){
                float[] a=joints[1],b=joints[2],hl=joints[11],hr=joints[12];
                if(pair(a,b,aspect,.008f)&&pair(hl,hr,aspect,.02f)
                        &&a[2]>.35f&&b[2]>.35f&&hl[2]>.35f&&hr[2]>.35f
                        &&Math.abs(midpoint(a,b)-x)<.09f&&Math.abs(midpoint(hl,hr)-x)<.09f
                        &&(a[0]+b[0])*.5f<shoulderY-.03f&&(hl[0]+hr[0])*.5f>shoulderY+.07f)
                    limit=.42f;
            }
            boolean continuing=step*previousStep>0&&Math.abs(previousStep)>.04f
                    &&Math.abs(step)<=Math.min(.52f,.08f+2.4f*Math.abs(previousStep));
            boolean returned=center>=0&&Math.abs(target-center)<.065f;
            // Returning from an isolated outlier is not a direction cue.
            previousStep=returned&&Math.abs(step)>limit?0:step;
            raw=target;
            if(Math.abs(step)>limit&&!continuing&&!returned)return -1;
            if(full){
                both=true;
                lastShoulders=now;
                shoulderY=(l[0]+r[0])*.5f;
                shoulderWidth=Math.abs(l[1]-r[1]);
            }
            float delta=target-center;
            float magnitude=Math.abs(delta);
            if(center<0||magnitude>=.16f)center=target;
            else if(magnitude>.0025f){
                float tau=65-49*Math.min(1,magnitude/.025f);
                center+=delta*dt/(dt+tau);
            }
            return center;
        }
    }

    /** Raw accelerometer input in m/s². A rightward push must brake before
     * it counts. Re-arm only after the phone settles, including after left
     * swipes, so a rebound cannot masquerade as a new command. */
    static final class Flick {
        private static final int SETTLING=0, ARMED=1, PUSHING=2, BLOCKED=3;
        private int state,rotation;
        private long last=-1,since,quiet,blockedUntil,positiveMs;
        private float gx,gy,gz,previous,peak,impulse;

        void reset(){last=-1;state=SETTLING;}
        boolean ready(){return state!=SETTLING;}

        private void block(long now,int delay){
            state=BLOCKED;
            quiet=now;
            blockedUntil=now+delay;
        }

        private void adapt(float x,float y,float z,float weight){
            gx+=weight*(x-gx);
            gy+=weight*(y-gy);
            gz+=weight*(z-gz);
        }

        boolean update(long now,int displayRotation,float x,float y,float z){
            if(!Float.isFinite(x)||!Float.isFinite(y)||!Float.isFinite(z)){
                reset();
                return false;
            }
            boolean first=last<0;
            long dt=now-last;
            last=now;
            if(first||dt<=0||dt>180||displayRotation!=rotation){
                rotation=displayRotation;
                gx=x;gy=y;gz=z;
                state=SETTLING;
                since=now;
                return false;
            }
            float dx=x-gx,dy=y-gy,dz=z-gz;
            float energy=dx*dx+dy*dy+dz*dz;
            if(state==SETTLING){
                float gravity=x*x+y*y+z*z;
                if(energy>.65f||gravity<56||gravity>150){
                    gx=x;gy=y;gz=z;
                    since=now;
                }else{
                    adapt(x,y,z,dt/(90f+dt));
                    if(now-since>=220)state=ARMED;
                }
                return false;
            }
            if(state==BLOCKED){
                if(energy>.56f)quiet=now;
                if(energy<=.56f||now>=blockedUntil)adapt(x,y,z,dt/(90f+dt));
                if(now>=blockedUntil&&now-quiet>=110)state=ARMED;
                return false;
            }
            // Android sensor axes stay fixed to the natural orientation.
            float right;
            switch(rotation){
                case 1:right=-dy;break; // Surface.ROTATION_90
                case 2:right=-dx;break;
                case 3:right=dy;break;  // Surface.ROTATION_270
                default:right=dx;
            }
            float perpendicular=energy-right*right;
            if(state==ARMED){
                if(right< -1.05f||perpendicular>Math.max(5f,1.9f*right*right)){
                    block(now,140);
                }else if(right>=1.25f){
                    state=PUSHING;
                    since=now;
                    peak=previous=right;
                    positiveMs=0;
                    impulse=0;
                }else{
                    adapt(x,y,z,dt/(350f+dt));
                }
                return false;
            }
            if(now-since>280){
                // A new steady grip is a change in gravity, not a flick.
                block(now,0);
                return false;
            }
            if(perpendicular>Math.max(10f,3f*peak*peak)){
                block(now,160);
                return false;
            }
            // Integrate only intervals supported by consecutive positive
            // observations. A single sensor spike cannot satisfy this test.
            if(previous>.6f&&right>.6f){
                impulse+=(previous+right)*.0005f*dt;
                positiveMs+=dt;
            }
            previous=right;
            peak=Math.max(peak,right);
            if(right>-.85f)return false;
            boolean fired=peak>=1.65f&&positiveMs>=20&&impulse>=.065f;
            block(now,fired?230:140);
            return fired;
        }
    }
}
