package com.cloudhop.game;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared capture UI. The preview stays attached across both rotation and game changes. */
final class CapturePanel extends FrameLayout {
    interface Actions {
        void back();
        void network();
        void permission();
        void flip();
        void wide(boolean enabled);
        void calibrate();
        void range();
        void tracking();
    }

    private static final int WHITE=0xffffffff, MINT=0xff85f4c7, LEMON=0xffffd567, DARK=0xff0b3550;
    private static final int BLUE=0xff1e5773, SKY=0xffbfeeff;
    final TextView title,status,networkTip,info,target,action,steps,targetTitle,actionTitle,stepsTitle;
    final TextView authorize,wideLens,mainLens,noWideLens,calibrate,range,tracking;
    private final LinearLayout header,connection,poses,raceControls,lenses;
    private final FrameLayout preview;
    private final TextView privacy;

    CapturePanel(Activity host,View camera,Actions handlers){
        super(host);
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff115875,DARK,0xff09283e}));
        setPadding(dp(12),dp(12),dp(12),dp(12));

        header=row();
        button(header,"‹ 返回",62,0x243ce6fc,WHITE,v->handlers.back());
        title=text("动作采集",20,WHITE);
        header.addView(title,new LinearLayout.LayoutParams(0,-1,1));
        button(header,"配对",62,0x243ce6fc,WHITE,v->handlers.network());

        connection=row();
        connection.setOrientation(LinearLayout.VERTICAL);
        connection.setPadding(dp(6),dp(3),dp(6),dp(3));
        connection.setBackground(pill(0x41062137,16));
        connection.setOnClickListener(v->handlers.network());
        status=text("",15,LEMON);
        networkTip=text("",12,SKY);
        networkTip.setMaxLines(2);
        connection.addView(status,new LinearLayout.LayoutParams(-1,0,1));
        connection.addView(networkTip,new LinearLayout.LayoutParams(-1,0,1));

        preview=new FrameLayout(host);
        preview.setBackground(shape(0xff112e37,22));
        preview.setClipToOutline(true);
        addView(preview);
        preview.addView(camera,new LayoutParams(-1,-1));
        authorize=text("允许使用相机",17,DARK);
        authorize.setBackground(pill(LEMON,28));
        authorize.setOnClickListener(v->handlers.permission());
        preview.addView(authorize,new LayoutParams(dp(190),dp(52),Gravity.CENTER));

        poses=row();
        targetTitle=text("目标动作",13,LEMON);
        actionTitle=text("当前动作",13,MINT);
        stepsTitle=text("脚步状态",13,0xff9ce1ff);
        target=poseCard(targetTitle,0x25ffd567);
        action=poseCard(actionTitle,0x1985f4c7);
        steps=poseCard(stepsTitle,0x249ce1ff);
        info=text("",14,SKY);
        info.setMaxLines(2);
        addView(info);

        raceControls=row();
        range=button(raceControls,"移动距离 · 80%",0,BLUE,WHITE,v->handlers.range());
        tracking=button(raceControls,"移动物体",0,BLUE,WHITE,v->handlers.tracking());
        racing(false);

        lenses=row();
        button(lenses,"切换镜头",0,BLUE,WHITE,v->handlers.flip());
        wideLens=button(lenses,"广角",0,BLUE,WHITE,v->handlers.wide(true));
        mainLens=button(lenses,"1× 标准",0,BLUE,WHITE,v->handlers.wide(false));
        noWideLens=text("设备未开放广角",14,SKY);
        lenses.addView(noWideLens,cell(0));
        calibrate=button(lenses,"重新校准",0,LEMON,DARK,v->handlers.calibrate());
        showLenses(false,null,false);
        privacy=text("仅在本机识别动作，不传输相机画面",12,0xff92bcd0);
        addView(privacy);
    }

    void racing(boolean active){
        raceControls.setVisibility(active?VISIBLE:GONE);
    }

    void showLenses(boolean rear,String label,boolean wide){
        boolean available=rear&&label!=null;
        noWideLens.setVisibility(rear&&!available?VISIBLE:GONE);
        wideLens.setVisibility(available?VISIBLE:GONE);
        mainLens.setVisibility(available?VISIBLE:GONE);
        if(available){
            wideLens.setText(label+" 广角");
            lensStyle(wideLens,wide);
            lensStyle(mainLens,!wide);
        }
    }

    private void lensStyle(TextView button,boolean selected){
        button.setSelected(selected);
        button.setBackground(pill(selected?MINT:BLUE,22));
        button.setTextColor(selected?DARK:WHITE);
    }

    private int dp(int d){return Math.round(getResources().getDisplayMetrics().density*d);}
    private GradientDrawable shape(int color,int radius){
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }
    private RippleDrawable pill(int color,int radius){
        return new RippleDrawable(ColorStateList.valueOf(0x45ffffff),shape(color,radius),null);
    }
    private TextView text(String value,int size,int color){
        TextView t=new TextView(getContext());
        t.setText(value);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setIncludeFontPadding(false);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setAutoSizeTextTypeUniformWithConfiguration(10,size,1,TypedValue.COMPLEX_UNIT_SP);
        return t;
    }
    private LinearLayout row(){
        LinearLayout row=new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER);
        addView(row);
        return row;
    }
    private LinearLayout.LayoutParams cell(int width){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(width),-1,width==0?1:0);
        p.setMargins(dp(3),0,dp(3),0);
        return p;
    }
    private TextView button(LinearLayout row,String label,int width,int fill,int ink,OnClickListener click){
        TextView b=text(label,16,ink);
        b.setBackground(pill(fill,22));
        b.setPadding(dp(4),0,dp(4),0);
        b.setOnClickListener(click);
        row.addView(b,cell(width));
        return b;
    }
    private TextView poseCard(TextView title,int color){
        LinearLayout card=new LinearLayout(getContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(3),dp(4),dp(3),dp(4));
        card.setBackground(shape(color,16));
        poses.addView(card,cell(0));
        card.addView(title,new LinearLayout.LayoutParams(-1,0,2));
        TextView value=text("",22,WHITE);
        card.addView(value,new LinearLayout.LayoutParams(-1,0,3));
        return value;
    }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets insets){
        if(Build.VERSION.SDK_INT>=28){
            DisplayCutout cutout=insets.getDisplayCutout();
            int edge=dp(12);
            if(cutout==null)setPadding(edge,edge,edge,edge);
            else setPadding(edge+cutout.getSafeInsetLeft(),edge+cutout.getSafeInsetTop(),
                    edge+cutout.getSafeInsetRight(),edge+cutout.getSafeInsetBottom());
        }
        return super.onApplyWindowInsets(insets);
    }

    // FrameLayout uses these bounds on its normal measure/layout pass. Never detach
    // the TextureView just to move it from the middle of the page to the left.
    private static void place(View view,int x,int y,int width,int height){
        LayoutParams p=(LayoutParams)view.getLayoutParams();
        p.gravity=Gravity.TOP|Gravity.LEFT;
        p.leftMargin=x;
        p.topMargin=y;
        p.width=Math.max(1,width);
        p.height=Math.max(1,height);
    }

    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int w=MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight();
        int h=MeasureSpec.getSize(heightSpec)-getPaddingTop()-getPaddingBottom();
        boolean landscape=w>h;
        boolean race=raceControls.getVisibility()==VISIBLE;
        int column=landscape?Math.min(w/2,Math.max(dp(300),Math.min(dp(460),w*2/5))):w;
        int x=w-column;

        // Keep enough room for the third button row on compact landscape phones.
        int buttons=race?3:2;
        int button=Math.min(dp(46),h/(landscape?buttons+4:11));
        int network=button*5/4, cards=button*3/2, hint=button*4/5;
        int footer=Math.min(dp(20),button/2);
        int rows=buttons+3;
        int controls=buttons*button+network+cards+hint;
        int gap=landscape?Math.min(dp(16),(h-controls)/(rows-1)):Math.min(dp(6),h/70);
        int y=landscape?(h-controls-gap*(rows-1))/2:0;
        place(header,x,y,column,button);
        y+=button+gap;
        place(connection,x,y,column,network);
        y+=network+gap;
        if(landscape){
            place(preview,0,0,x-dp(12),h-footer);
            place(privacy,0,h-footer,x-dp(12),footer);
        }else{
            int height=h-controls-gap*(rows+1)-footer;
            place(preview,0,y,w,height);
            y+=height+gap;
            place(privacy,0,h-footer,w,footer);
        }
        place(poses,x,y,column,cards);
        y+=cards+gap;
        place(info,x,y,column,hint);
        y+=hint+gap;
        if(race){
            place(raceControls,x,y,column,button);
            y+=button+gap;
        }
        place(lenses,x,y,column,button);
        super.onMeasure(widthSpec,heightSpec);
    }
}
