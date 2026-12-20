package fan.beacon;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

final class Ui {
    static final int INK=0xff151d1e, BG=0xffeff1f0,MINT=0xff78e6c7, BLUE=0xff22bbff, MID=0xff536161,WHITE=0xffffffff;
    static int dp(Context c,int n){return Math.round(c.getResources().getDisplayMetrics().density*n);}
    static LinearLayout stack(Context c,boolean horizontal){
        LinearLayout box=new LinearLayout(c);box.setOrientation(horizontal?0:1);
        if(horizontal)box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }
    static TextView text(Context c,String label,int size,int color,boolean bold){
        TextView v=new TextView(c);v.setText(label);v.setTextSize(size);v.setTextColor(color);
        v.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));v.setIncludeFontPadding(false);return v;
    }
    static TextView button(Context c,String label,int bg,int fg,View.OnClickListener tap){
        TextView b=text(c,label,16,fg,true);b.setGravity(Gravity.CENTER);b.setMinHeight(dp(c,46));
        b.setPadding(dp(c,10),0,dp(c,10),0);b.setFocusable(true);b.setOnClickListener(tap);
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x2266aabb),new ColorDrawable(bg),null));
        b.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo n){
                super.onInitializeAccessibilityNodeInfo(v,n);n.setClassName("android.widget.Button");
            }
        });
        return b;
    }
    static void add(LinearLayout box,View v,int height,int gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,height<0?height:dp(box.getContext(),height));
        lp.topMargin=dp(box.getContext(),gap);box.addView(v,lp);
    }
    static void stretch(LinearLayout row,View v){row.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    static void pad(View v,int x,int y){int a=dp(v.getContext(),x),b=dp(v.getContext(),y);v.setPadding(a,b,a,b);}
    static void insets(View v){
        v.setOnApplyWindowInsetsListener((view,insets)->{
            Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            view.setPadding(i.left,i.top,i.right,i.bottom);return insets;
        });
    }
}
