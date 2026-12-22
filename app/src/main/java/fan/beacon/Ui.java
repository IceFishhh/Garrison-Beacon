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
        b.setPadding(dp(c,10),0,dp(c,10),0);b.setFocusable(true);b.setOnClickListener(tap);Motion.touch(b);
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
    static void insets(android.app.Activity activity,View v,boolean dark,int background){
        Window window=activity.getWindow();
        window.setDecorFitsSystemWindows(false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setNavigationBarContrastEnforced(false);
        // Some three-button navigation bars keep the system icon color even when
        // the activity requests a different one. Give those buttons their own strip.
        boolean night=(activity.getResources().getConfiguration().uiMode&
            android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        v.setBackgroundColor(background);
        v.setOnApplyWindowInsetsListener((view,insets)->{
            Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            Insets nav=insets.getInsets(WindowInsets.Type.navigationBars());
            Insets buttons=insets.getInsets(WindowInsets.Type.tappableElement());
            boolean keys=buttons.bottom>0||buttons.left>0||buttons.right>0;
            boolean navDark=keys?night:dark;
            int status=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
            int navigation=WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            window.getInsetsController().setSystemBarsAppearance((dark?0:status)|(navDark?0:navigation),status|navigation);
            int strip=navDark==dark?background:navDark?0xff172327:0xffc8d6d5;
            LayerDrawable layers=new LayerDrawable(new Drawable[]{new ColorDrawable(strip),new ColorDrawable(background)});
            layers.setLayerInset(1,nav.left,0,nav.right,nav.bottom);
            view.setBackground(layers);
            view.setPadding(i.left,i.top,i.right,i.bottom);return insets;
        });
    }
}
