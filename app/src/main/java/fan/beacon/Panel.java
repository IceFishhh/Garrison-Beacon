package fan.beacon;

import android.content.*;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import static fan.beacon.Ui.*;

final class Panel {
    private final Context c;
    private final WindowManager wm;
    private final WindowManager.LayoutParams lp;
    private LinearLayout root;
    private TextView count;
    private boolean right;
    private int savedX=-1,savedY;
    private int shown;
    private Dock dock;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean expanded;
    private final Runnable refresh=new Runnable(){
        public void run(){
            if(root==null)return;
            Courier link=Signal.social();
            root.setVisibility(Role.capturing?View.INVISIBLE:View.VISIBLE);
            if(!Role.capturing&&Role.resultId!=shown&&Role.fromOverlay&&Role.draft!=null){
                shown=Role.resultId;Role.fromOverlay=false;build(true);if(dock!=null)dock.open(dock::review);
            }
            if(dock!=null)dock.refresh();
            else if(count!=null){
                boolean news=link!=null&&link.unread()>0;
                count.setText(String.valueOf(Signal.count()));
                count.setTextColor(news?0xffff895e:MINT);
                root.getChildAt(0).setContentDescription("展开信标，附近 "+Signal.count()+" 位"+(news?"，有新消息":"")+"，可拖动吸附");
            }
            handler.postDelayed(this,900);
        }
    };
    Panel(Context context){
        Context visual=context;
        try{
            Display d=context.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            visual=context.createDisplayContext(d).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,null);
        }catch(RuntimeException ignored){}
        c=visual;wm=c.getSystemService(WindowManager.class);
        lp=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.LEFT|Gravity.TOP;lp.x=dp(c,12);lp.y=dp(c,68);
    }
    private long added;
    private int screenWidth,screenHeight;
    String state(){
        if(root==null)return "未挂载";
        if(!root.isAttachedToWindow())return "等待挂载";
        return root.getWindowVisibility()==View.VISIBLE && root.isShown()?"已挂载":"已挂载 · 窗口不可见";
    }
    void resetPosition(){savedX=-1;right=false;lp.x=dp(c,8);lp.y=dp(c,68);layout();}
    private void fit(){
        WindowMetrics metrics=wm.getCurrentWindowMetrics();
        Rect bounds=metrics.getBounds();
        screenWidth=bounds.width();screenHeight=bounds.height();
        Insets inset=metrics.getWindowInsets().getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
        int usableWidth=screenWidth-inset.left-inset.right,usableHeight=screenHeight-inset.top-inset.bottom;
        int width=Math.min(dp(c,expanded?354:112),usableWidth);
        if(expanded&&dock!=null){
            int available=Math.max(dp(c,90),Math.min(dp(c,214),usableHeight-dp(c,42)));
            ViewGroup.LayoutParams body=dock.scroll.getLayoutParams();
            if(body.height!=available){body.height=available;dock.scroll.setLayoutParams(body);}
        }
        lp.width=width;
        if(right)lp.x=usableWidth-width-dp(c,8);
        lp.x=Math.max(0,Math.min(lp.x,usableWidth-width));
        int height=expanded&&dock!=null?dp(c,42)+dock.scroll.getLayoutParams().height:dp(c,46);
        lp.y=Math.max(0,Math.min(lp.y,usableHeight-height));
    }
    boolean show(){
        if(root!=null){
            if(root.isAttachedToWindow()){
                Rect area=wm.getCurrentWindowMetrics().getBounds();
                if(screenWidth!=area.width()||screenHeight!=area.height()){savedX=-1;layout();}
                return root!=null;
            }
            if(SystemClock.elapsedRealtime()-added<2000)return true;
            hide();
        }
        if(!Settings.canDrawOverlays(c))return false;
        root=stack(c,false);root.setBackgroundColor(0xfa111c1f);
        build(false);
        try{fit();wm.addView(root,lp);added=SystemClock.elapsedRealtime();refresh.run();return true;}
        catch(RuntimeException e){hide();return false;}
    }
    void hide(){
        handler.removeCallbacksAndMessages(null);
        if(root!=null)try{wm.removeViewImmediate(root);}catch(RuntimeException ignored){}
        root=null;dock=null;count=null;
    }
    private void layout(){
        if(root==null||!root.isAttachedToWindow())return;
        try{fit();wm.updateViewLayout(root,lp);}catch(RuntimeException e){hide();}
    }
    // Cancel the child's click as soon as the gesture becomes a drag, even
    // when the window is already against the screen edge.
    final class Handle extends LinearLayout {
        final int slop=ViewConfiguration.get(c).getScaledTouchSlop();
        float downX,downY;
        int startX,startY;
        boolean moved,cancelled;
        Handle(){super(Panel.this.c);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);}
        private void cancelPress(MotionEvent event){
            MotionEvent cancel=MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);cancel.recycle();
        }
        @Override public boolean dispatchTouchEvent(MotionEvent event){
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                downX=event.getRawX();downY=event.getRawY();startX=lp.x;startY=lp.y;
                moved=cancelled=false;
                super.dispatchTouchEvent(event);return true;
            }
            if(action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_CANCEL){
                cancelPress(event);cancelled=true;return true;
            }
            if(cancelled||root==null)return true;
            float dx=event.getRawX()-downX,dy=event.getRawY()-downY;
            if(!moved&&dx*dx+dy*dy>slop*slop){
                moved=true;cancelPress(event);right=false;savedX=-1;
            }
            if(!moved){super.dispatchTouchEvent(event);return true;}
            lp.x=startX+Math.round(dx);lp.y=startY+Math.round(dy);
            if(action==MotionEvent.ACTION_UP&&!expanded){
                right=event.getRawX()>=screenWidth/2f;lp.x=dp(c,8);
            }
            Panel.this.layout();return true;
        }
    }
    void build(boolean open){
        if(root==null)return;
        if(!open&&expanded&&dock!=null){
            savedX=lp.x;savedY=lp.y;
            right=lp.x+lp.width/2>=screenWidth/2;lp.x=dp(c,8);
        }else if(open&&savedX>=0){
            right=false;lp.x=savedX;lp.y=savedY;
        }
        expanded=open;root.removeAllViews();dock=null;count=null;pad(root,0,0);
        lp.flags=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        root.setBackgroundColor(0xff161d1e);
        if(!open){
            Handle tag=new Handle();
            tag.setBackgroundResource(R.drawable.signal_tag);
            ImageView logo=new ImageView(c);logo.setImageResource(R.drawable.signal_mark);
            LinearLayout.LayoutParams mark=new LinearLayout.LayoutParams(dp(c,32),dp(c,32));
            mark.leftMargin=dp(c,7);tag.addView(logo,mark);
            LinearLayout word=stack(c,false);word.setGravity(Gravity.CENTER);
            word.addView(text(c,"信标",14,WHITE,true));
            TextView en=text(c,"BEACON",8,0xffa0c0b9,true);
            en.setTypeface(c.getResources().getFont(R.font.bender));word.addView(en);
            tag.addView(word,dp(c,38),-2);
            count=text(c,String.valueOf(Signal.count()),20,MINT,true);
            count.setTypeface(c.getResources().getFont(R.font.bender));count.setGravity(Gravity.CENTER);
            count.setSingleLine();count.setAutoSizeTextTypeUniformWithConfiguration(11,20,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            tag.addView(count,dp(c,32),dp(c,32));
            tag.setContentDescription("展开信标，可拖动吸附");Art.press(tag,v->build(true));
            add(root,tag,46,0);layout();return;
        }
        dock=new Dock(this,c,root);layout();
    }
    void identify(){
        if(Role.busy){Toast.makeText(c,"正在处理，请稍候",Toast.LENGTH_SHORT).show();return;}
        build(false);
        if(root!=null)root.setVisibility(View.INVISIBLE);
        Role.capture(c);
    }
    void paste(java.util.function.Consumer<Invite> callback){
        Dock here=dock;
        lp.flags=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM;
        layout();
        if(root==null)return;
        handler.postDelayed(()->{
            if(root==null||!expanded||dock!=here)return;
            Invite value=null;
            try{
                if(root.hasWindowFocus()){
                    ClipData data=c.getSystemService(ClipboardManager.class).getPrimaryClip();
                    if(data!=null&&data.getItemCount()==1){
                        CharSequence raw=data.getItemAt(0).getText();
                        if(raw!=null&&raw.length()<=320)value=Invite.parse(raw.toString());
                    }
                }
            }catch(RuntimeException ignored){}
            finally{lp.flags=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;layout();}
            if(root!=null)callback.accept(value);
        },230);
    }
    void copyValue(String value){
        c.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("同盟邀请",value));
        build(false);
    }
}
