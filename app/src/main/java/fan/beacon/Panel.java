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
                count.setBackgroundColor(news?0xffd74324:MINT);count.setTextColor(news?WHITE:INK);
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
    void resetPosition(){right=false;lp.x=dp(c,8);lp.y=dp(c,68);layout();}
    private void fit(){
        Rect bounds=wm.getCurrentWindowMetrics().getBounds();
        screenWidth=bounds.width();screenHeight=bounds.height();
        int width=Math.min(dp(c,expanded?354:108),screenWidth);
        if(expanded&&dock!=null){
            int available=Math.max(dp(c,90),Math.min(dp(c,214),screenHeight-dp(c,108)));
            ViewGroup.LayoutParams body=dock.scroll.getLayoutParams();
            if(body.height!=available){body.height=available;dock.scroll.setLayoutParams(body);}
        }
        lp.width=width;
        if(right)lp.x=screenWidth-width-dp(c,8);
        lp.x=Math.max(0,Math.min(lp.x,screenWidth-width));
        lp.y=Math.max(0,Math.min(lp.y,screenHeight-dp(c,expanded?272:60)));
    }
    boolean show(){
        if(root!=null){
            if(root.isAttachedToWindow()){
                Rect area=wm.getCurrentWindowMetrics().getBounds();
                if(screenWidth!=area.width()||screenHeight!=area.height())layout();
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
    void build(boolean open){
        expanded=open;root.removeAllViews();dock=null;pad(root,0,0);
        lp.flags=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        root.setBackgroundColor(0xff161d1e);
        if(!open){
            LinearLayout tag=stack(c,true);tag.setGravity(Gravity.CENTER_VERTICAL);
            tag.setBackground(Art.outline(0xff182123,0xff77938d,dp(c,1)));
            View stripe=new View(c);stripe.setBackgroundColor(MINT);tag.addView(stripe,dp(c,4),-1);
            ImageView logo=Dock.icon(c,R.drawable.i_logo,MINT);pad(logo,5,0);tag.addView(logo,dp(c,34),dp(c,26));
            tag.addView(text(c,"信标",15,WHITE,true));
            count=text(c,String.valueOf(Signal.count()),13,INK,true);
            count.setBackgroundColor(MINT);count.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams badge=new LinearLayout.LayoutParams(dp(c,22),dp(c,22));
            badge.leftMargin=dp(c,6);tag.addView(count,badge);
            tag.setContentDescription("展开信标，可拖动吸附");Art.press(tag,v->build(true));
            tag.setOnTouchListener(new View.OnTouchListener(){
                float x,y;int left,top;boolean moved;
                public boolean onTouch(View v,MotionEvent e){
                    switch(e.getActionMasked()){
                        case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();left=lp.x;top=lp.y;moved=false;return true;
                        case MotionEvent.ACTION_MOVE:
                            float dx=e.getRawX()-x,dy=e.getRawY()-y;
                            if(Math.hypot(dx,dy)>dp(c,6))moved=true;
                            if(moved){right=false;lp.x=Math.max(0,left+(int)dx);lp.y=Math.max(0,top+(int)dy);layout();}return true;
                        case MotionEvent.ACTION_UP:if(!moved)v.performClick();
                            else{right=e.getRawX()>screenWidth/2f;lp.x=dp(c,8);layout();}return true;
                        default:return true;
                    }
                }
            });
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
