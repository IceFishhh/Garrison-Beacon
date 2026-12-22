package fan.beacon;

import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.os.*;
import android.view.*;
import android.widget.*;
import static fan.beacon.Ui.*;

// All callbacks run on the main thread. No player identity or room code in popups.
final class Alerts {
    static final String FOUND="popupFound", INVITE="popupInvite";
    private static final String CHANNEL="nearby_events";
    private final Signal service;
    private final NotificationManager manager;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private View banner;
    private WindowManager window;
    private boolean showingInvite;
    private long nextFound,nextInvite;
    private int arrivals;
    private final Runnable dismiss=this::fade;
    private void fade(){
        View current=banner;
        if(current!=null)Motion.dismiss(current,()->{if(banner==current)hide();});
    }
    private final Runnable batch=()->{
        int n=Math.min(arrivals,Signal.count());arrivals=0;
        if(n>0&&SystemClock.elapsedRealtime()>=nextFound&&!showingInvite){
            show(false,"发现 "+n+" 位附近博士");
            nextFound=SystemClock.elapsedRealtime()+15000;
        }
    };
    Alerts(Signal s){
        service=s;
        manager=s.getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"附近发现与同盟邀请",NotificationManager.IMPORTANCE_HIGH);
        channel.setSound(null,null);channel.enableVibration(false);
        manager.createNotificationChannel(channel);
    }
    static boolean enabled(Context c,String key){return Signal.state(c).getBoolean(key,true);}
    static void toggle(Context c,String key){
        boolean on=!enabled(c,key);
        Signal.state(c).edit().putBoolean(key,on).apply();
        Signal s=Signal.instance;
        if(!on&&s!=null)s.alerts.cancel(key.equals(INVITE));
    }
    void discovered(){
        if(!enabled(service,FOUND)||SystemClock.elapsedRealtime()<nextFound)return;
        if(arrivals++==0)handler.postDelayed(batch,650);
    }
    void invited(){
        if(!enabled(service,INVITE)||SystemClock.elapsedRealtime()<nextInvite)return;
        nextInvite=SystemClock.elapsedRealtime()+4000;
        show(true,"收到同盟邀请");
    }
    private void cancel(boolean invite){
        if(!invite){arrivals=0;handler.removeCallbacks(batch);}
        if(showingInvite==invite)hide();
        manager.cancel(invite?73:72);
    }
    void stop(){
        handler.removeCallbacksAndMessages(null);arrivals=0;hide();
        manager.cancel(72);manager.cancel(73);
    }
    static void dismissCurrent(){if(Signal.instance!=null)Signal.instance.alerts.hide();}
    void hide(){
        handler.removeCallbacks(dismiss);
        if(banner!=null)banner.animate().cancel();
        if(banner!=null)try{window.removeViewImmediate(banner);}catch(RuntimeException ignored){}
        banner=null;window=null;showingInvite=false;
    }
    private void show(boolean invite,String title){
        if(!enabled(service,invite?INVITE:FOUND)||Role.capturing||!Game.unlocked(service))return;
        Home home=Home.active;
        Panel panel=Panel.active;
        if(home!=null&&home.ui.step!=0)return;
        hide();
        try{
            if(home!=null||panel!=null){
                Context c=home!=null?home:panel.context();
                window=c.getSystemService(WindowManager.class);
                int width=home!=null?WindowManager.LayoutParams.MATCH_PARENT:
                    Math.min(dp(c,276),window.getCurrentWindowMetrics().getBounds().width()-dp(c,38));
                WindowManager.LayoutParams lp=new WindowManager.LayoutParams(width,dp(c,home!=null?68:50),
                    home!=null?WindowManager.LayoutParams.TYPE_APPLICATION_PANEL:WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT);
                if(home!=null)lp.token=home.getWindow().getDecorView().getWindowToken();
                lp.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;lp.y=home!=null?0:dp(c,10);
                LinearLayout row=stack(c,true);row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackgroundColor(0xff142629);
                View rule=new View(c);rule.setBackgroundColor(MINT);row.addView(rule,dp(c,3),-1);
                ImageView icon=Dock.icon(c,invite?R.drawable.i_recv:R.drawable.signal_mono,MINT);
                pad(icon,9,0);row.addView(icon,dp(c,42),dp(c,26));
                TextView label=text(c,title,15,WHITE,true);label.setSingleLine();stretch(row,label);
                if(home!=null){
                    TextView go=text(c,invite?"查看邀请":"查看附近",13,MINT,true);
                    pad(go,8,0);row.addView(go);
                }
                ImageView close=Dock.icon(c,R.drawable.i_close,WHITE);pad(close,12,12);
                close.setContentDescription("关闭提醒");Art.press(close,v->hide());row.addView(close,dp(c,46),-1);
                Art.press(row,v->{
                    hide();
                    if(home!=null&&Home.active==home)home.openAlert(invite);
                    else if(panel!=null&&Panel.active==panel)panel.openAlert(invite);
                });
                window.addView(row,lp);banner=row;showingInvite=invite;
                Motion.slide(row,0,-16,Motion.NORMAL);
                handler.postDelayed(dismiss,invite?4800:3400);
                return;
            }
        }catch(RuntimeException ignored){hide();}
        if(!manager.areNotificationsEnabled())return;
        int id=invite?73:72;
        Intent intent=new Intent(service,Home.class).setAction(invite?"fan.beacon.INVITES":"fan.beacon.NEARBY")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent open=PendingIntent.getActivity(service,id,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification note=new Notification.Builder(service,CHANNEL).setSmallIcon(R.drawable.signal_mono)
            .setContentTitle(title).setContentText(invite?"查看邀请收件箱":"查看附近博士")
            .setVisibility(Notification.VISIBILITY_PRIVATE).setTimeoutAfter(30000).setAutoCancel(true)
            .setContentIntent(open).build();
        try{manager.notify(id,note);}catch(SecurityException ignored){}
    }
}
