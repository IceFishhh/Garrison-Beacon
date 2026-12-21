package fan.beacon;

import android.animation.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import static fan.beacon.Ui.*;

final class Art {
    static final int PAPER=0xfff8f9f7,LINE=0xffc6cecb,DARK=0xff10191b;
    static Drawable outline(int bg,int color,int width){
        GradientDrawable d=new GradientDrawable();d.setColor(bg);d.setStroke(width,color);return d;
    }
    static Drawable ripple(Drawable base){
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33748487),base,new ColorDrawable(WHITE));
    }
    static void press(View v,View.OnClickListener onTap){
        v.setFocusable(true);v.setOnClickListener(onTap);
        if(v.getBackground()==null)v.setBackground(ripple(new ColorDrawable(Color.TRANSPARENT)));
        else if(!(v.getBackground() instanceof RippleDrawable))v.setBackground(ripple(v.getBackground()));
        StateListAnimator a=new StateListAnimator();
        a.addState(new int[]{android.R.attr.state_pressed},ObjectAnimator.ofFloat(v,"translationY",dp(v.getContext(),2)).setDuration(65));
        a.addState(new int[]{},ObjectAnimator.ofFloat(v,"translationY",0f).setDuration(135));
        v.setStateListAnimator(a);
    }
    static void enter(View v,boolean vertical,int direction){
        if(!ValueAnimator.areAnimatorsEnabled())return;
        v.setAlpha(.35f);
        if(vertical)v.setTranslationY(dp(v.getContext(),12));else v.setTranslationX(dp(v.getContext(),direction*12));
        v.animate().alpha(1).translationX(0).translationY(0).setDuration(200)
            .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }
    static final class Pattern extends View {
        final int kind;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Pattern(Context c,int style){super(c);kind=style;}
        @Override protected void onDraw(Canvas canvas){
            int w=getWidth(),h=getHeight();float d=getResources().getDisplayMetrics().density;
            boolean badge=kind==1;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0,0,w,h,0xff101719,badge?0xff67101d:0xff20403d,Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,w,h,paint);paint.setShader(null);
            paint.setColor(badge?0x24ffffff:0x3378e6c7);paint.setStrokeWidth(d*.6f);paint.setStyle(Paint.Style.STROKE);
            if(badge)for(float x=0;x<w+h;x+=10*d)canvas.drawLine(x,0,x-h*.6f,h,paint);
            else for(int i=1;i<24;i++)canvas.drawCircle(w*.93f,h*.66f,i*22*d,paint);
        }
    }
    static final class BeaconArt extends FrameLayout{
        final ImageView landscape;
        final View ring;
        ObjectAnimator wave;
        Boolean enabled;
        BeaconArt(Context c,boolean night){
            super(c);setBackgroundColor(DARK);
            landscape=new ImageView(c);landscape.setScaleType(ImageView.ScaleType.CENTER_CROP);landscape.setImageResource(night?R.drawable.tower_night:R.drawable.tower);
            addView(landscape,-1,-1);
            ring=new View(c){
                final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas canvas){
                    float w=getWidth(),h=getHeight(),s=Math.max(w/420f,h/248f);
                    paint.setColor(MINT);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(s);
                    float pos=1-getAlpha()/.68f;
                    canvas.drawCircle(w/2+94*s,w>h*3?h*.32f:h/2-40*s,(25+pos*76)*s,paint);
                }
            };
            addView(ring,-1,-1);
        }
        @Override protected void onSizeChanged(int w,int h,int oldWidth,int oldHeight){
            super.onSizeChanged(w,h,oldWidth,oldHeight);
            if(h>0&&w>h*3){
                // Shift the crop slightly to keep the transmitter light inside the compact banner.
                landscape.setScaleType(ImageView.ScaleType.MATRIX);
                Drawable d=landscape.getDrawable();
                float scale=(float)w/d.getIntrinsicWidth();
                Matrix m=new Matrix();m.setScale(scale,scale);
                m.postTranslate(0,h*.32f-d.getIntrinsicHeight()*scale*.34f);
                landscape.setImageMatrix(m);
            }
        }
        void live(boolean on){
            if(enabled!=null&&enabled==on)return;
            enabled=on;
            ColorMatrix mono=new ColorMatrix();mono.setSaturation(0);
            landscape.setColorFilter(on?null:new ColorMatrixColorFilter(mono));
            landscape.setAlpha(on?1f:.54f);
            if(wave!=null)wave.cancel();
            ring.setAlpha(0f);
            if(on&&ValueAnimator.areAnimatorsEnabled()){
                wave=ObjectAnimator.ofFloat(ring,"alpha",.68f,0f);
                wave.addUpdateListener(a->ring.invalidate());wave.setDuration(3800);wave.setRepeatCount(ValueAnimator.INFINITE);wave.start();
            }
        }
        @Override protected void onDetachedFromWindow(){if(wave!=null)wave.cancel();enabled=null;super.onDetachedFromWindow();}
    }
    static final class Crest extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int id;
        Crest(Context c,int id){super(c);this.id=id;}
        @Override protected void onDraw(Canvas canvas){
            canvas.scale(getWidth()/64f,getHeight()/64f);
            int[] bg={0xffc2dad5,0xffe6c993,0xffb3c6d8,0xffc3d8e0};
            canvas.drawColor(bg[id%4]);p.setColor(0x77ffffff);p.setStrokeWidth(.8f);
            canvas.drawLine(0,48,48,0,p);canvas.drawLine(18,64,64,18,p);
            p.setColor(0xff19363b);
            Path path=new Path();path.moveTo(8,9);path.lineTo(32,22);path.lineTo(56,9);path.lineTo(51,34);
            path.lineTo(60,42);path.lineTo(32,62);path.lineTo(4,42);path.lineTo(13,34);path.close();canvas.drawPath(path,p);
            p.setColor(PAPER);
            if(id%2==0){canvas.drawCircle(22,34,8,p);canvas.drawCircle(42,34,8,p);p.setColor(INK);canvas.drawRect(19,31,25,37,p);canvas.drawRect(39,31,45,37,p);}
            else {canvas.drawLine(15,31,27,36,p);canvas.drawLine(37,36,49,31,p);}
            path.reset();path.moveTo(11,43);path.lineTo(27,44);path.lineTo(32,50);path.lineTo(37,44);path.lineTo(53,43);path.lineTo(32,59);path.close();p.setColor(PAPER);canvas.drawPath(path,p);
        }
    }
}
