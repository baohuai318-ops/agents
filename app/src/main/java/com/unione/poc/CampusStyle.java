package com.unione.poc;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.*;
import android.widget.*;

/** Small native component palette used throughout the campus app. */
final class CampusStyle {
    static final int BG=0xfff5f7f8, PAPER=0xffffffff, INK=0xff182b28, MUTED=0xff65746f,
        GREEN=0xff147659, LINE=0xffe0e7e3, SOFT=0xffe7f3ed, ERROR=0xffad4939;
    final Context c;
    CampusStyle(Context context){c=context;}
    int dp(float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int color,int radius,int border){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;}
    LinearLayout column(){LinearLayout v=new LinearLayout(c);v.setOrientation(LinearLayout.VERTICAL);return v;}
    LinearLayout row(){LinearLayout v=new LinearLayout(c);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    TextView text(String s,int size,int color,boolean bold){TextView v=new TextView(c);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setIncludeFontPadding(false);v.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));return v;}
    void pad(View v,int l,int t,int r,int b){v.setPadding(dp(l),dp(t),dp(r),dp(b));}
    void space(LinearLayout p,int h){p.addView(new View(c),new LinearLayout.LayoutParams(1,dp(h)));}
    void divider(LinearLayout p){View v=new View(c);v.setBackgroundColor(LINE);p.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    void click(View v,int fill,int radius,int border,Runnable action){v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22147659),shape(fill,radius,border),null));v.setClickable(true);v.setFocusable(true);v.setOnClickListener(w->action.run());}
    TextView button(String s,boolean solid,Runnable action){TextView v=text(s,15,solid?PAPER:GREEN,true);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(48));pad(v,16,10,16,10);click(v,solid?GREEN:SOFT,14,0,action);return v;}
    View icon(String type,int color){return new Glyph(c,type,color);}
    private final class Glyph extends View {
        final String type; final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Glyph(Context c,String t,int color){super(c);type=t;p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void line(Canvas c,float... points){Path path=new Path();path.moveTo(points[0],points[1]);for(int i=2;i<points.length;i+=2)path.lineTo(points[i],points[i+1]);c.drawPath(path,p);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float scale=Math.min(getWidth(),getHeight())/24f;c.save();c.translate((getWidth()-24*scale)/2,(getHeight()-24*scale)/2);c.scale(scale,scale);
            switch(type){
                case "home": c.drawRoundRect(4,4,20,20,3,3,p);line(c,8,9,16,9);line(c,8,13,16,13);line(c,8,17,12,17);break;
                case "sources": c.drawRoundRect(3,3,10,10,1.5f,1.5f,p);c.drawRoundRect(14,3,21,10,1.5f,1.5f,p);c.drawRoundRect(3,14,10,21,1.5f,1.5f,p);c.drawRoundRect(14,14,21,21,1.5f,1.5f,p);break;
                case "settings": c.drawCircle(12,12,8,p);c.drawCircle(12,12,3,p);line(c,12,2,12,4);line(c,12,20,12,22);line(c,2,12,4,12);line(c,20,12,22,12);break;
                case "back": line(c,15,5,8,12,15,19);break;
                case "next": line(c,9,5,16,12,9,19);break;
                case "book": c.drawRoundRect(4,4,20,20,2,2,p);line(c,9,4,9,20);line(c,12,8,17,8);line(c,12,12,17,12);break;
                case "refresh": c.drawArc(4,4,20,20,40,300,false,p);line(c,20,3,20,10,13,10);break;
                default: c.drawRoundRect(4,4,20,20,3,3,p);line(c,8,12,11,15,16,9);break;
            }c.restore();}
    }
}
