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
    static Panel active;
    private final Context c;
    Context context(){return c;}
    void openAlert(boolean invite){
        if(root==null)return;
        if(!expanded||closing)build(true);
        if(dock!=null)dock.open(invite?dock::received:dock::people);
    }
    private final WindowManager wm;
    private final WindowManager.LayoutParams lp;
    private LinearLayout root;
    private static final int TOUCH=48, BADGE=36, LABEL=112, EDGE_SLOP=8;
    private TextView count;
    private ImageView logo;
    private int lastCount=-1;
    private boolean lastUnread;
    // Zero is a free floating label. Only deliberate edge placement makes a mini badge.
    private int edge,usableWidth;
    private int collapsedX=-1,collapsedY,expandedX=-1,expandedY;
    private int shown;
    private Dock dock;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean expanded,closing;
    private final Runnable refresh=new Runnable(){
        public void run(){
            if(root==null)return;
            root.setVisibility(Role.capturing?View.INVISIBLE:View.VISIBLE);
            if(!Role.capturing&&Role.resultId!=shown&&Role.fromOverlay&&Role.draft!=null){
                shown=Role.resultId;Role.fromOverlay=false;build(true);if(dock!=null)dock.open(dock::review);
            }
            if(dock!=null)dock.refresh();
            else refreshBadge();
            handler.postDelayed(this,900);
        }
    };
    private void refreshBadge(){
        if(count==null)return;
        Courier link=Signal.social();
        int n=Signal.count();
        boolean unread=link!=null&&link.unread()>0;
        if(n==lastCount&&unread==lastUnread)return;
        boolean changed=lastCount>=0&&(lastCount!=n||unread&&!lastUnread);
        lastCount=n;lastUnread=unread;
        logo.setVisibility(edge==0||n==0?View.VISIBLE:View.GONE);
        count.setVisibility(edge!=0&&n==0?View.GONE:View.VISIBLE);
        int accent=unread?0xffff895e:MINT;
        if(edge!=0||unread)logo.setColorFilter(accent);else logo.clearColorFilter();
        count.setTextColor(accent);count.setText(n>99?"99+":String.valueOf(n));
        if(changed)Motion.slide(count.getVisibility()==View.VISIBLE?count:logo,0,4,Motion.NORMAL);
        root.getChildAt(0).setContentDescription("展开信标，附近 "+n+" 位"+(unread?"，有新消息":"")+"，可拖动吸附");
    }
    Panel(Context context){
        Context visual=context;
        try{
            Display d=context.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            visual=context.createDisplayContext(d).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,null);
        }catch(RuntimeException ignored){}
        c=visual;wm=c.getSystemService(WindowManager.class);
        lp=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.LEFT|Gravity.TOP;lp.x=dp(c,20);lp.y=dp(c,68);
    }
    private long added;
    private int screenWidth,screenHeight;
    String state(){
        if(root==null)return "未挂载";
        if(!root.isAttachedToWindow())return "等待挂载";
        return root.getWindowVisibility()==View.VISIBLE && root.isShown()?"已挂载":"已挂载 · 窗口不可见";
    }
    void resetPosition(){
        collapsedX=expandedX=-1;edge=0;lp.x=dp(c,20);lp.y=dp(c,68);
        if(root!=null&&!expanded)build(false);else layout();
    }
    private void fit(boolean dragging){
        WindowMetrics metrics=wm.getCurrentWindowMetrics();
        Rect bounds=metrics.getBounds();
        screenWidth=bounds.width();screenHeight=bounds.height();
        Insets inset=metrics.getWindowInsets().getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
        usableWidth=screenWidth-inset.left-inset.right;
        int usableHeight=screenHeight-inset.top-inset.bottom;
        int width=Math.min(dp(c,expanded?354:edge==0?LABEL:TOUCH),usableWidth);
        if(expanded&&dock!=null){
            int available=Math.max(dp(c,90),Math.min(dp(c,dock.preferredHeight),usableHeight-dp(c,Dock.HEADER)));
            ViewGroup.LayoutParams body=dock.scroll.getLayoutParams();
            if(body.height!=available){body.height=available;dock.scroll.setLayoutParams(body);}
        }
        lp.width=width;
        if(!dragging&&!expanded&&edge!=0)lp.x=edge<0?0:usableWidth-width;
        lp.x=Math.max(0,Math.min(lp.x,usableWidth-width));
        int height=expanded&&dock!=null?dp(c,Dock.HEADER)+dock.scroll.getLayoutParams().height:dp(c,TOUCH);
        lp.y=Math.max(0,Math.min(lp.y,usableHeight-height));
    }
    boolean show(){
        if(root!=null){
            if(root.isAttachedToWindow()){
                Rect area=wm.getCurrentWindowMetrics().getBounds();
                if(screenWidth!=area.width()||screenHeight!=area.height()){collapsedX=expandedX=-1;layout();}
                return root!=null;
            }
            if(SystemClock.elapsedRealtime()-added<2000)return true;
            hide();
        }
        if(!Settings.canDrawOverlays(c))return false;
        root=stack(c,false);root.setBackgroundColor(0xfa111c1f);
        build(false);
        try{fit(false);wm.addView(root,lp);active=this;added=SystemClock.elapsedRealtime();refresh.run();return true;}
        catch(RuntimeException e){hide();return false;}
    }
    void hide(){
        if(active==this){active=null;Alerts.dismissCurrent();}
        handler.removeCallbacksAndMessages(null);
        closing=false;
        if(root!=null)Motion.resetPanel(root);
        if(root!=null)try{wm.removeViewImmediate(root);}catch(RuntimeException ignored){}
        root=null;dock=null;count=null;logo=null;
    }
    void layout(){layout(false);}
    private void layout(boolean dragging){
        if(root==null||!root.isAttachedToWindow())return;
        try{fit(dragging);wm.updateViewLayout(root,lp);}catch(RuntimeException e){hide();}
    }
    // Cancel the child's click as soon as the gesture becomes a drag, even
    // when the window is already against the screen edge.
    final class Handle extends LinearLayout {
        final int slop=ViewConfiguration.get(c).getScaledTouchSlop();
        float downX,downY;
        int startX,startY,startEdge;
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
                if(expanded&&root!=null){closing=false;Motion.resetPanel(root);}
                downX=event.getRawX();downY=event.getRawY();startX=lp.x;startY=lp.y;startEdge=edge;
                moved=cancelled=false;
                super.dispatchTouchEvent(event);return true;
            }
            if(action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_CANCEL){
                cancelPress(event);cancelled=true;if(moved)Panel.this.layout();return true;
            }
            if(cancelled||root==null)return true;
            float dx=event.getRawX()-downX,dy=event.getRawY()-downY;
            if(!moved&&dx*dx+dy*dy>slop*slop){
                moved=true;cancelPress(event);
                collapsedX=expandedX=-1;
            }
            if(!moved){super.dispatchTouchEvent(event);return true;}
            lp.x=startX+Math.round(dx);lp.y=startY+Math.round(dy);
            if(action==MotionEvent.ACTION_UP&&!expanded){
                int margin=dp(c,EDGE_SLOP);
                int side=lp.x<=margin?-1:lp.x+lp.width>=usableWidth-margin?1:0;
                if(side!=startEdge){
                    if(side==0)lp.x=Math.max(margin+1,Math.min(lp.x-dp(c,(LABEL-TOUCH)/2),usableWidth-dp(c,LABEL)-margin-1));
                    edge=side;build(false);return true;
                }
            }
            Panel.this.layout(action==MotionEvent.ACTION_MOVE);
            return true;
        }
    }
    private void animatePanel(Runnable finish){
        // WindowManager may clamp the panel away from the original edge tag.
        float x=collapsedX<0?0:collapsedX-lp.x+dp(c,edge==0?LABEL:TOUCH)*.5f;
        float y=collapsedX<0?0:collapsedY-lp.y+dp(c,TOUCH)*.5f;
        int height=dp(c,Dock.HEADER)+dock.scroll.getLayoutParams().height;
        Motion.panel(root,Math.max(0,Math.min(lp.width,x)),Math.max(0,Math.min(height,y)),finish);
    }
    void fold(){
        if(root==null||!expanded||closing)return;
        closing=true;
        Dock source=dock;
        animatePanel(()->{if(closing&&dock==source)build(false);});
    }
    void build(boolean open){
        if(root==null)return;
        boolean opening=open&&!expanded;
        closing=false;Motion.resetPanel(root);
        if(!open&&expanded){
            expandedX=lp.x;expandedY=lp.y;
            if(collapsedX>=0){lp.x=collapsedX;lp.y=collapsedY;}
            else edge=lp.x<=dp(c,EDGE_SLOP)?-1:lp.x+lp.width>=usableWidth-dp(c,EDGE_SLOP)?1:0;
        }else if(open&&!expanded){
            collapsedX=lp.x;collapsedY=lp.y;
            if(expandedX>=0){lp.x=expandedX;lp.y=expandedY;}
        }
        expanded=open;root.removeAllViews();dock=null;count=null;logo=null;pad(root,0,0);
        lp.flags=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        Palette colors=Palette.get(c,true);
        root.setBackgroundColor(open?(colors.dark?colors.bar:INK):Color.TRANSPARENT);
        if(!open){
            Handle tag=new Handle();tag.setGravity(Gravity.CENTER);
            if(edge==0){
                tag.setBackgroundResource(R.drawable.signal_normal);
                logo=new ImageView(c);logo.setImageResource(R.drawable.signal_mark);
                tag.addView(logo,dp(c,32),dp(c,32));
                LinearLayout word=stack(c,false);word.setGravity(Gravity.CENTER);
                word.addView(text(c,"信标",14,WHITE,true));
                TextView en=text(c,"BEACON",8,0xffa0c0b9,true);
                en.setTypeface(c.getResources().getFont(R.font.bender));word.addView(en);
                tag.addView(word,dp(c,40),-2);
                count=text(c,"",20,MINT,true);count.setGravity(Gravity.CENTER);
                count.setTypeface(c.getResources().getFont(R.font.bender));count.setSingleLine();
                count.setAutoSizeTextTypeUniformWithConfiguration(10,20,1,android.util.TypedValue.COMPLEX_UNIT_SP);
                tag.addView(count,dp(c,30),dp(c,32));
            }else{
                FrameLayout badge=new FrameLayout(c);badge.setBackgroundResource(R.drawable.signal_tag);
                logo=new ImageView(c);logo.setImageResource(R.drawable.signal_mono);
                badge.addView(logo,new FrameLayout.LayoutParams(dp(c,25),dp(c,25),Gravity.CENTER));
                count=text(c,"",23,MINT,true);count.setGravity(Gravity.CENTER);
                count.setTypeface(c.getResources().getFont(R.font.bender));count.setSingleLine();
                count.setAutoSizeTextTypeUniformWithConfiguration(10,23,1,android.util.TypedValue.COMPLEX_UNIT_SP);
                badge.addView(count,new FrameLayout.LayoutParams(dp(c,28),dp(c,32),Gravity.CENTER));
                tag.addView(badge,dp(c,BADGE),dp(c,BADGE));
            }
            Art.press(tag,v->build(true));
            add(root,tag,TOUCH,0);lastCount=-1;refreshBadge();layout();return;
        }
        dock=new Dock(this,c,root);layout();
        if(opening&&root!=null)animatePanel(null);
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
