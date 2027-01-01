package com.cloudhop.game;

/**
 * Interprets MoveNet [17][y,x,confidence] in upright, unmirrored camera space.
 * Distances are fractions of standing height, with x corrected for camera aspect.
 * MoveNet's odd indices are the player's anatomical left, even indices right.
 */
final class BodyMotion {
    static final class Result {
        final String pose, hint;
        final float displacement;
        final boolean calibrated;
        final Gait gait;

        Result(String pose, float displacement, boolean calibrated, String hint, Gait gait) {
            this.gait = gait;
            this.pose = pose;
            this.displacement = displacement;
            this.calibrated = calibrated;
            this.hint = hint;
        }
    }

    /**
     * Track each signed knee-and-ankle excursion. Require a switch of
     * supporting foot before moving. The movement watchdog advances on
     * the rise and return, never on a held position.
     */
    private static final class Steps {
        private static final float SMALL = .018f;
        private long lastFrame, onset, changed;
        private float previous, previousKnees, previousAnkles, previousFoot;
        private float marker, peak, period, recoverySwing;
        private int side, blocked, skipped;
        private boolean returning, strong, priorStrong, recovering;
        private Gait gait;

        void reset() {
            gait = Gait.IDLE;
            side = blocked = skipped = 0;
            recovering = strong = priorStrong = false;
            previous = period = 0;
            lastFrame = -1;
        }

        boolean recent(long now) {
            return side != 0 && now >= changed && now - changed <= 600 && now - onset <= 1050;
        }

        // A momentarily obscured knee or ankle must stop travel immediately.
        // Keep the phase across at most two missing frames, without consuming
        // their coordinates or replaying the old gait on the first good frame.
        void skip(long now) {
            if (++skipped > 2 || !recent(now) || now-lastFrame > 260) reset();
        }

        Gait update(float knees, float ankles, float kneesUp, float feet, long now) {
            if (lastFrame >= 0 && (now <= lastFrame || now-lastFrame > (skipped>0 ? 390 : 300))) reset();
            float swing = .52f * knees + .48f * ankles;
            int sign = swing > 0 ? 1 : -1;
            float amplitude = Math.abs(swing);
            boolean afterGap = skipped > 0;
            if (afterGap) {
                skipped = 0;
                recovering = true;
                recoverySwing = swing;
            } else if (recovering && Math.abs(swing-recoverySwing) >= .007f) {
                recovering = false;
            }
            if (side != 0 && !recent(now)) {
                // Do not seed a new sequence from the same frozen leg.
                blocked = side;
                side = 0;
                gait = Gait.IDLE;
                period = 0;
            }
            if (sign != blocked || amplitude < .014f) blocked = 0;
            float highFoot = feet + Math.abs(ankles)*.5f;
            float lowFoot = feet - Math.abs(ankles)*.5f;
            // Coarse cameras may sample a fast step only once at the peak.
            // At higher frame rates corroborate it with the preceding rise.
            float before = previous*sign;
            boolean adjacent = !afterGap && before > .006f && now-lastFrame <= 150;
            boolean supported = lastFrame >= 0 && (adjacent || now-lastFrame >= 90);
            boolean large = amplitude >= .032f && knees*sign > .012f && ankles*sign > .016f
                    && highFoot > .021f && Math.abs(lowFoot) < .085f;
            // On short steps either joint can move very little in projection.
            // The knee often leads the ankle by one sample. Let neighbouring
            // frames of the SAME swing corroborate each other, but require an
            // extra alternation to start travel unless both steps are large.
            float reach = amplitude;
            float knee = knees*sign, ankle = ankles*sign, lift = highFoot;
            if (adjacent && amplitude > .006f) {
                reach = Math.max(before,amplitude);
                knee = Math.max(knee,previousKnees*sign);
                ankle = Math.max(ankle,previousAnkles*sign);
                lift = Math.max(lift,previousFoot);
            }
            // A small left/right split can come from rocking in place. At
            // least one joint must also rise above its calibrated height.
            float floor = gait != Gait.IDLE && adjacent ? .004f : .005f;
            boolean elevated = lift > .014f || kneesUp + knees*sign*.5f > .014f;
            boolean step = sign != blocked && sign != side && supported && reach >= SMALL
                    && knee > floor && ankle > floor && lift > floor && elevated && Math.abs(lowFoot) < .085f;
            if (step) {
                // Interpolate the threshold crossing to reduce cadence jitter
                // when a step occupies just two or three camera frames. If
                // confirmation took a second frame use the pair's midpoint.
                float fraction = before < SMALL ? (SMALL-before)/(amplitude-before) : .5f;
                long event = lastFrame + Math.round((now-lastFrame)*fraction);
                long interval = event - onset;
                if (side != 0 && interval >= 155 && interval <= 1050) {
                    if (period > 0) {
                        period = .45f*period + .55f*interval;
                        gait = period < (gait == Gait.RUN ? 535 : 490) ? Gait.RUN : Gait.WALK;
                    } else {
                        period = interval;
                    }
                } else {
                    gait = Gait.IDLE;
                    period = 0;
                }
                onset = event;
                changed = now;
                marker = peak = reach;
                returning = false;
                priorStrong = strong;
                strong = large;
                side = sign;
            } else if (side != 0) {
                reach = Math.max(0,side*swing);
                peak = Math.max(peak,reach);
                if (side == sign && large) strong = true;
                float progress = Math.min(.017f,peak*.30f);
                if (!returning && reach > marker + progress) {
                    marker = reach;
                    changed = now;
                } else if (reach < (returning ? marker : peak) - progress) {
                    marker = reach;
                    changed = now;
                    returning = true;
                }
            }
            if (gait == Gait.IDLE && period > 0 && priorStrong && strong) {
                gait = period < 490 ? Gait.RUN : Gait.WALK;
            }
            previous = swing;
            previousKnees = knees;
            previousAnkles = ankles;
            previousFoot = highFoot;
            lastFrame = now;
            return recovering ? Gait.IDLE : gait;
        }
    }

    private final Steps steps = new Steps();
    private final boolean classic;
    private boolean floorKnown;
    private int floorSamples;
    private long lastGrounded, risingSince;
    private float kneeBias, ankleBias, measuredFloor;
    private static final int UNKNOWN = 0, DOWN = 1, UP = 2, OUT = 3;
    private static final String OTHER = "OTHER";
    private int samples;
    private long started, lastSeen, jumpStarted, crouchSince, lastUpdate, pendingSince;
    private float shoulder0, hip0, knee0, ankle0, height, leftSign, spread0;
    private boolean calibrated, jumpArmed;
    private String pose, pending;
    private Result previous;

    BodyMotion() { this(false); }
    BodyMotion(boolean classic) {
        this.classic=classic;
        reset();
    }

    void reset() {
        steps.reset();
        samples = 0;
        calibrated = jumpArmed = floorKnown = false;
        lastGrounded = risingSince = -10000L;
        floorSamples = 0;
        pose = pending = OTHER;
        crouchSince = jumpStarted = lastSeen = lastUpdate = -10000L;
        previous = null;
    }

    private boolean visible(float[][] p, int i) {
        return p[i][2] >= (classic ? .14f : .18f) && p[i][0] >= 0 && p[i][0] <= 1 && p[i][1] >= 0 && p[i][1] <= 1;
    }

    private boolean both(float[][] p, int i) {
        return visible(p,i) && visible(p,i+1);
    }

    private float pair(float[][] p, int i, int axis) {
        if (both(p,i)) return (p[i][axis] + p[i+1][axis]) * .5f;
        if (visible(p,i)) return p[i][axis];
        if (visible(p,i+1)) return p[i+1][axis];
        return Float.NaN;
    }

    private Result missing(long now, String text) {
        steps.reset();
        if (now - lastSeen > 150) samples = 0;
        if (calibrated && now - lastSeen <= 150 && previous != null) {
            // Preserve the short obstacle-pose grace period, but never forward
            // an old walking or running sample when the body is obscured.
            return new Result(previous.pose,previous.displacement,true,previous.hint,Gait.IDLE);
        }
        if (calibrated && now - lastSeen > 2500) reset();
        jumpArmed = false;
        lastGrounded = risingSince = crouchSince = -10000L;
        pose = pending = OTHER;
        return new Result("LOST", 0, calibrated, text, Gait.IDLE);
    }

    /** Positive x points away from the torso on this side of the player. */
    private int arm(float[][] p, int side, float height, float signedAspect) {
        int s = 5 + side, e = s + 2, w = s + 4;
        if (!visible(p,s) || !visible(p,w)) return UNKNOWN;
        float wy = (p[w][0] - p[s][0]) / height;
        float wx = (p[w][1] - p[s][1]) * signedAspect / height;
        boolean elbow = visible(p,e);
        float ey = (p[e][0] - p[s][0]) / height;
        float ex = (p[e][1] - p[s][1]) * signedAspect / height;
        if (wy < -.14f && (elbow ? ey < .045f : wy < -.19f)) return UP;
        if (elbow && wx > .19f && ex > .055f && ex < wx - .035f
                && Math.abs(wy) < .105f && Math.abs(ey) < .08f) return OUT;
        if (wy > .16f && wx > -.09f && wx < .155f
                && (elbow ? ey > .055f && Math.abs(ex) < .135f && wy > ey + .025f
                          : wy > .215f && Math.abs(wx) < .09f)) return DOWN;
        return UNKNOWN;
    }

    private Result calibrate(float[][] p, long now, float aspect, float shoulder,
                             float hip, float knee, float ankle) {
        float torso = hip - shoulder;
        boolean feetVisible=both(p,15);
        // Only estimate scale when the shins actually extend to the bottom
        // edge. A hidden foot in the middle of the frame isn't a close-up.
        boolean cropped=classic&&!feetVisible&&torso>.20f&&knee>.68f
                &&knee+.73f*torso>.955f&&(!Float.isFinite(ankle)||ankle>.88f);
        if(cropped)ankle=knee+.73f*torso;
        float size = ankle - shoulder + torso * .48f;
        if (!(torso > (classic?.047f:.055f) && (classic||ankle < .995f) && ankle - knee > .1f * size
                && knee - hip > (classic?.14f:.105f) * size && ankle - hip > .98f * torso)
                || !both(p,5) || !both(p,11) || !both(p,13) || (!feetVisible&&!cropped)
                || (!classic&&shoulder < .58f * torso)) {
            return missing(now, classic?"请站直，让肩膀、膝盖和双脚入镜":"请站直，让头和双脚都入镜");
        }
        if (size < (classic?.22f:.31f)) return missing(now, "请稍微靠近镜头");
        if (Math.abs(pair(p,11,1) - .5f) > (classic?.38f:.31f)) return missing(now, "请移到画面中央");
        float shoulders = (p[5][1] - p[6][1]) * aspect;
        float spread = feetVisible ? Math.abs(p[15][1] - p[16][1]) * aspect : 0;
        float leftAspect = Math.copySign(aspect,shoulders);
        if (Math.abs(shoulders) < (classic?.065f:.085f) * size
                || Math.abs(pair(p,5,1) - pair(p,11,1)) * aspect > (classic?.112f:.085f) * size
                || Math.abs(p[13][0] - p[14][0]) > (classic?.085f:.072f) * size
                || (feetVisible&&Math.abs(p[15][0] - p[16][0]) > (classic?.075f:.055f) * size)
                || spread > (classic?.40f:.30f) * size
                || (!classic&&(arm(p,0,size,leftAspect) != DOWN || arm(p,1,size,-leftAspect) != DOWN))) {
            return missing(now,classic?"请正对镜头站直，双膝保持平齐":"请正对镜头站直，双手自然下垂");
        }
        if (samples == 0 || now - lastSeen > 350 || Math.abs(hip - hip0) > .04f * size
                || Math.abs(shoulder - shoulder0) > .04f * size
                || Math.abs(ankle - ankle0) > .05f * size) {
            samples = 0;
            started = now;
            hip0 = shoulder0 = ankle0 = knee0 = spread0 = leftSign = 0;
            kneeBias = ankleBias = measuredFloor = 0;
            floorSamples=0;
        }
        lastSeen = now;
        samples++;
        hip0 += (hip - hip0) / samples;
        knee0 += (knee - knee0) / samples;
        shoulder0 += (shoulder - shoulder0) / samples;
        ankle0 += (ankle - ankle0) / samples;
        spread0 += (spread - spread0) / samples;
        kneeBias += (p[14][0] - p[13][0] - kneeBias) / samples;
        if(feetVisible){
            floorSamples++;
            ankleBias += (p[16][0] - p[15][0] - ankleBias) / floorSamples;
            measuredFloor += (ankle-measuredFloor) / floorSamples;
        }
        // Freeze direction while standing: at a deep bend the shoulders may
        // align vertically or cross, so their current x order is unreliable.
        leftSign += shoulders;
        if (now - started < (classic?500:700) || samples < (classic?4:5)) {
            return new Result("STAND", 0, false, "保持站立，正在校准", Gait.IDLE);
        }
        leftSign = Math.signum(leftSign);
        floorKnown=floorSamples*2>=samples;
        if(floorKnown)ankle0=measuredFloor;
        height = ankle0 - shoulder0 + .48f * (hip0 - shoulder0);
        lastGrounded=now;
        calibrated = jumpArmed = true;
        pose = "STAND";
        return null;
    }

    // A distance change scales BOTH torso and thigh length. A held squat
    // shortens the projected thighs, while a jump translates the whole body.
    boolean newStandingScale(float[][] p){
        if(!classic||!calibrated||!both(p,5)||!both(p,11)||!both(p,13))return false;
        float shoulder=pair(p,5,0),hip=pair(p,11,0),knee=pair(p,13,0);
        float torso=(hip-shoulder)/(hip0-shoulder0);
        float thigh=(knee-hip)/(knee0-hip0);
        if(torso<=0||thigh<.78f*torso||thigh>1.24f*torso
                ||Math.abs(p[13][0]-p[14][0])>.07f*height*torso)return false;
        if(!floorKnown&&both(p,15)&&Math.abs(hip-hip0)<.03f*height
                &&Math.abs(knee-knee0)<.03f*height)return true;
        return (torso<.87f&&thigh<.90f)||(torso>1.13f&&thigh>1.10f);
    }

    private boolean raisedLeg(float[][] p, int side) {
        if (!both(p,13) || !both(p,15)) return false;
        int k = 13 + side, a = k + 2;
        float kneeGap = (p[14-side][0] - p[k][0]) / height;
        float footGap = (p[16-side][0] - p[a][0]) / height;
        // Check both the moving limb and the planted side. A high knee alone
        // can also be a squat seen at an angle, or one phase of a jump.
        return Math.abs(ankle0 - p[16-side][0]) < .085f * height
                && knee0 - p[k][0] > .035f * height && ankle0 - p[a][0] > .065f * height
                && ((footGap > .074f && kneeGap > .06f) || (footGap > .13f && kneeGap > .032f));
    }

    private String upright(float[][] p, float aspect, boolean leftLeg, boolean rightLeg,
                           float feet, float upper, float lower) {
        if(classic){
            if(!both(p,5)||!both(p,11)||!both(p,13)||leftLeg||rightLeg
                    ||Math.abs(upper)>.10f||Math.abs(lower)>.084f
                    ||Math.abs(p[13][0]-p[14][0])>.092f*height)return OTHER;
            if(both(p,15)&&(Math.abs(p[15][0]-p[16][0])>.082f*height
                    ||floorKnown&&Math.abs(feet)>.105f))return OTHER;
            return "STAND";
        }
        if (!both(p,5) || !both(p,11) || !both(p,13) || !both(p,15)
                || Math.abs(upper) > .115f || Math.abs(lower) > .105f) return OTHER;
        int left = arm(p,0,height,aspect*leftSign), right = arm(p,1,height,-aspect*leftSign);
        if (leftLeg || rightLeg) {
            if (left == DOWN && right == DOWN) return leftLeg ? "LEG_L" : "LEG_R";
            if (left == UP && right == DOWN) return leftLeg ? "HAND_L_LEG_L" : "HAND_L_LEG_R";
            if (left == DOWN && right == UP) return leftLeg ? "HAND_R_LEG_L" : "HAND_R_LEG_R";
            return OTHER;
        }
        if (Math.abs(feet) > .075f || Math.abs(p[15][0] - p[16][0]) > .055f * height
                || Math.abs(p[13][0] - p[14][0]) > .073f * height) return OTHER;
        float spread = Math.abs(p[15][1] - p[16][1]) * aspect / height;
        if (left == OUT && right == OUT && spread > Math.max(.295f,spread0/height+.07f)) {
            return "STAR";
        }
        if (spread > Math.max(.21f,spread0/height+.045f) || Math.abs(lower) > .075f) return OTHER;
        if (left == UP && right == UP) return "HAND_BOTH";
        if (left == UP && right == DOWN) return "HAND_L";
        if (left == DOWN && right == UP) return "HAND_R";
        if (left == DOWN && right == DOWN && Math.abs(upper) < .078f) return "STAND";
        return OTHER;
    }

    // Two observations at least 40 ms apart suppress single-frame keypoint
    // swaps. A transition never masquerades as a new standing pose.
    private String stable(String candidate, long now) {
        if (candidate.equals(pose)) {
            pending = OTHER;
            return pose;
        }
        if (candidate.equals(OTHER)) {
            pending = OTHER;
            return OTHER;
        }
        if (!candidate.equals(pending)) {
            pending = candidate;
            pendingSince = now;
        }
        if (now - pendingSince < 40) return OTHER;
        pending = OTHER;
        return candidate;
    }

    // Confirm small hops across consecutive frames. A change of camera
    // distance is slow and usually shifts shoulders and feet in opposite
    // directions. Only a recent take-off can raise a jump event.
    private boolean classicJump(float[][] p,long now,float delta,float upper,float lower,
                                float feet,boolean stride,boolean eligible) {
        boolean ankles=floorKnown&&both(p,15);
        if(delta<.020f&&(!ankles||feet<.018f))lastGrounded=now;
        boolean knees=both(p,13);
        boolean rising=eligible&&now-lastGrounded<=300&&both(p,5)&&both(p,11)
                &&delta>.039f&&upper>.024f&&lower>.026f;
        if(ankles){
            float lowFoot=(ankle0-Math.max(p[15][0],p[16][0]))/height;
            rising &= lowFoot>.017f&&Math.abs(p[15][0]-p[16][0])<.075f*height
                    &&(!knees||Math.abs(p[13][0]-p[14][0])<.085f*height);
            if(stride)rising &= knees&&delta>.066f&&lowFoot>.038f
                    &&Math.abs(p[15][0]-p[16][0])<.04f*height
                    &&Math.abs(p[13][0]-p[14][0])<.045f*height;
            if(rising&&delta>.055f&&upper>.032f&&lower>.032f&&lowFoot>.021f)return true;
            rising &= knees&&knee0-Math.max(p[13][0],p[14][0])>.008f*height;
        }else{
            // The estimated ankle used for framing is never evidence of
            // take-off. In a close-up require a stronger two-knee rise.
            rising &= !floorKnown&&!stride&&knees&&delta>.066f&&upper>.05f&&lower>.05f
                    &&knee0-Math.max(p[13][0],p[14][0])>.055f*height
                    &&Math.abs(p[13][0]-p[14][0])<.055f*height
                    &&(!both(p,15)||Math.abs(p[15][0]-p[16][0])<.05f*height);
        }
        if(!rising||now-lastUpdate>165)risingSince=-10000L;
        if(!rising)return false;
        if(risingSince<0)risingSince=now;
        return now-risingSince>=24;
    }

    Result update(float[][] p, long now) { return update(p, now, 1f); }

    Result update(float[][] p, long now, float aspect) {
        float shoulder = pair(p,5,0), hip = pair(p,11,0);
        float knee = pair(p,13,0), ankle = pair(p,15,0);
        if (!(shoulder > 0 && hip < 1) || (Float.isNaN(knee) && Float.isNaN(ankle))) {
            return missing(now,"请站在画面中央，让全身入镜");
        }
        if (!calibrated) {
            Result setup = calibrate(p,now,aspect,shoulder,hip,knee,ankle);
            if (setup != null) return setup;
        }

        float upper = (shoulder0 - shoulder) / height;
        float lower = (hip0 - hip) / height;
        float feet = (ankle0 - ankle) / height;
        float delta = .53f * upper + .47f * lower;
        float dy = (hip - shoulder) / height;
        float dx = (pair(p,5,1) - pair(p,11,1)) * aspect * leftSign / height;
        float lean = Math.abs(dx);
        if (Math.abs(delta) > .65f || dy < -.18f || dy > .57f || lean > .52f) {
            return missing(now,"请在画面中央站直，等待自动校准");
        }
        long elapsed = Math.max(0,Math.min(150,now-lastUpdate));
        lastSeen = now;
        boolean legL = floorKnown && raisedLeg(p,0), legR = floorKnown && raisedLeg(p,1);
        boolean sideways = (legL || legR) ? lean > .17f : lean > .092f && lean > .31f * dy;
        boolean bending = both(p,5) && both(p,11) && lean > .145f && lean > .78f * dy
                && Math.abs(lower) < .17f && !legL && !legR;
        // Subtract each side's standing offset so a tilted camera or an
        // uneven neutral posture cannot create a phantom opposite step.
        boolean legs = floorKnown && both(p,13) && both(p,15);
        float knees = legs ? (p[14][0] - p[13][0] - kneeBias) / height : 0;
        float ankles = legs ? (p[16][0] - p[15][0] - ankleBias) / height : 0;
        // Mid-stride both shoes can be airborne. During stepping, reserve
        // JUMP for a distinct bilateral rise with little left-right split.
        boolean stride = steps.recent(now) || (Math.abs(knees) > .029f && knees*ankles > .00055f);
        boolean bilateral = legs && delta > .082f && Math.abs(knees) < .045f
                && Math.abs(ankles) < .04f && feet - Math.abs(ankles)*.5f > .045f;
        // A jump requires the lower of the two feet to actually leave the
        // ground. Never average a raised leg with a planted foot.
        boolean lifted = floorKnown && both(p,15) && ankle0 - Math.max(p[15][0],p[16][0]) > .021f * height
                && Math.abs(p[15][0] - p[16][0]) < .075f * height
                && (!both(p,13) || Math.abs(p[13][0]-p[14][0]) < .085f * height);
        boolean eligible=jumpArmed&&!sideways&&!legL&&!legR;
        boolean jump=classic?classicJump(p,now,delta,upper,lower,feet,stride,eligible)
                :eligible&&lifted&&(!stride||bilateral)&&delta>.055f&&upper>.032f&&lower>.032f;
        lastUpdate=now;
        if (jump) {
            pose = "JUMP";
            jumpStarted = now;
            jumpArmed = false;
        }
        if (pose.equals("JUMP") && now - jumpStarted >= 180 && (delta < .025f || now - jumpStarted > 680)) {
            pose = OTHER;
        }
        if (!pose.equals("JUMP")) {
            boolean centered=!sideways&&!legL&&!legR;
            boolean crouch=centered&&delta<-.122f&&upper<-.09f&&lower<-.06f;
            if(classic){
                // Translation alone (e.g. taking a step closer) is not a squat.
                // Hips must descend relative to planted feet or visible knees.
                boolean flexed=floorKnown&&both(p,15)?feet-lower>.042f
                        :both(p,13)&&(knee0-knee)/height-lower>.026f;
                crouch=centered&&flexed&&delta<-.085f&&upper<-.065f&&lower<-.053f;
            }
            if (!crouch) crouchSince = -10000L;
            else if (crouchSince < 0) crouchSince = now;
            boolean holding = pose.equals("DUCK") && delta < (classic?-.056f:-.078f) && centered;
            if (holding || (crouch && (now - crouchSince >= 40 || delta < -.17f))) {
                pose = "DUCK";
                pending = OTHER;
            } else {
                String candidate = bending ? (dx > 0 ? "BEND_L" : "BEND_R")
                        : sideways ? OTHER : upright(p,aspect,legL,legR,feet,upper,lower);
                pose = stable(candidate,now);
            }
        } else {
            crouchSince = -10000L;
            pending = OTHER;
        }
        if (!pose.equals("JUMP") && now-jumpStarted >= 400 && delta < .025f && !lifted) jumpArmed = true;
        Gait gait = Gait.IDLE;
        boolean torsoVisible = both(p,11) && both(p,5);
        if ((sideways && torsoVisible) || delta < -.10f || delta > .115f
                || pose.equals("DUCK") || pose.equals("JUMP")
                || (both(p,15) && (p[15][1]-p[16][1])*aspect*leftSign < -.025f*height)) {
            steps.reset();
        } else if (!legs || !torsoVisible) {
            steps.skip(now);
        } else {
            gait = steps.update(knees,ankles,(knee0-knee)/height,feet,now);
        }
        if (!steps.recent(now) && pose.equals("STAND") && (!classic||legs)
                && Math.abs(delta) < .028f && Math.abs(feet) < .033f) {
            float w = elapsed/5000f;
            shoulder0 += (shoulder-shoulder0)*w;
            hip0 += (hip-hip0)*w;
            knee0 += (knee-knee0)*w;
            ankle0 += (ankle-ankle0)*w;
        }
        String hint = pose.equals("STAND") ? "站立 · 已就绪"
                : classic ? "请保持动作" : !both(p,9) || !both(p,15) ? "请让双手和双脚都入镜" : "请保持动作";
        previous = new Result(pose,delta,true,hint,gait);
        return previous;
    }
}
