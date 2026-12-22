package fan.beacon;

import android.*;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import android.widget.Toast;

public final class Signal extends Service {
    static final String[] REQUIRED={Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_ADVERTISE,Manifest.permission.BLUETOOTH_CONNECT};
    static boolean allowed(Context c){
        for(String p:REQUIRED)if(c.checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)return false;
        return true;
    }
    static Signal instance;
    static String last="信标已关闭";
    static final String[] modes={"手动模式","仅游戏期间","全天发现"};
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Game game=new Game();
    Alerts alerts;
    private Panel panel;
    static int range(Context c){return state(c).getInt("range",Peers.STANDARD);}
    static int power(Context c){return state(c).getInt("power",ScanPolicy.BALANCED);}
    static boolean autoSave(Context c){return state(c).getBoolean("autoSave",true);}
    static String powerDetail(){return discovering()?instance.radio.detail():instance==null?"发现已关闭":"等待开始发现";}
    static void refreshPower(){
        if(instance!=null){
            instance.handler.removeCallbacks(instance.tick);
            instance.tick.run();
        }
    }
    static String awareStatus(Context c){
        if(!Aware.supported(c))return "仅蓝牙 · "+(Build.VERSION.SDK_INT<33?"需 Android 13+":"设备未报告支持");
        if(!Aware.enabled(c))return "仅蓝牙 · 辅助发现未开启";
        if(!Aware.granted(c))return "仅蓝牙 · 未授权";
        if(instance==null)return "未启动 · 请在首页开启发现";
        if(!instance.radio.enabled())return "等待蓝牙发现启动";
        return instance.aware.status();
    }
    private Aware aware;
    private Radio radio;
    private final BroadcastReceiver powerEvents=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            if(Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())){
                radio.policy.battery(intent.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),
                    intent.getIntExtra(BatteryManager.EXTRA_SCALE,-1),intent.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0);
            }else previousTick=0;
            aware.invalidate();
            if(instance==Signal.this)refreshPower();
        }
    };
    private int mode;
    private boolean playing;
    private String previous="";
    private long pinnedUntil,previewUntil,previousTick,manualUntil;
    private static final String MANUAL="fan.beacon.MANUAL";
    boolean temporary(){return mode==1&&manualUntil>SystemClock.elapsedRealtime();}
    boolean canOverride(){return mode==1&&!playing;}
    void toggleTemporary(){
        if(!canOverride()||!Game.unlocked(this))return;
        manualUntil=temporary()?0:SystemClock.elapsedRealtime()+600000;
        if(temporary()&&!pinned())panel.resetPosition();
        previous="";refreshPower();
    }
    static String bluetooth(Context c){
        if(!allowed(c))return "请允许附近设备权限";
        if(instance!=null){
            if(instance.canOverride()&&!instance.temporary())return "待命中 · 未广播或扫描";
            return instance.radio.bluetooth();
        }
        try{
            BluetoothAdapter adapter=c.getSystemService(BluetoothManager.class).getAdapter();
            return adapter==null?"设备不支持蓝牙":adapter.isEnabled()?"已开启 · 发现未启动":"蓝牙已关闭";
        }catch(RuntimeException e){return "蓝牙暂不可用";}
    }
    static String gameStatus(){
        if(instance==null)return "服务未运行";
        if(instance.temporary())return "临时发现中 · 锁屏或到期后结束";
        return instance.playing?"已识别游戏":instance.game.likely?"仅检测到横屏提示":instance.mode==1?"待命 · 未识别游戏":"未识别到游戏";
    }
    void prepareLaunch(){
        previewUntil=SystemClock.elapsedRealtime()+12000;
        panel.resetPosition();
        handler.removeCallbacks(tick);tick.run();
    }
    void cancelPreview(){
        if(previewUntil>0){previewUntil=0;handler.removeCallbacks(tick);tick.run();}
    }
    private String previousReport="";
    static final String PIN="fan.beacon.PIN";
    boolean pinned(){return pinnedUntil>SystemClock.elapsedRealtime();}
    static SharedPreferences state(Context c){return c.getSharedPreferences("watch",MODE_PRIVATE);}
    static void record(Context c,String detail){
        SharedPreferences p=state(c);
        String line=new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.ROOT).format(new java.util.Date())+"  "+detail;
        String[] old=p.getString("history","").split("\\n");
        StringBuilder list=new StringBuilder(line);
        for(int i=0;i<Math.min(old.length,9);i++)if(!old[i].isEmpty())list.append("\n").append(old[i]);
        p.edit().putString("history",list.toString()).apply();
    }
    void togglePin(){
        if(pinned()){pinnedUntil=0;}
        else{pinnedUntil=SystemClock.elapsedRealtime()+600000;panel.resetPosition();}
        handler.removeCallbacks(tick);tick.run();
    }
    static java.util.List<Peers.Seen> nearby(){
        return instance==null?java.util.Collections.emptyList():instance.radio.peers.snapshot();
    }
    static Courier social(){return instance==null?null:instance.radio.courier;}
    static int count(){return instance==null?0:instance.radio.peers.count();}
    static int players(){return instance==null?0:instance.radio.peers.playing();}
    static boolean live(){return instance!=null&&instance.radio.active();}
    static boolean discovering(){return instance!=null&&instance.radio.enabled();}
    static String scanning(){return instance==null?"已暂停":instance.radio.status();}
    static void rescan(){if(discovering())instance.radio.boost();}
    private Notification notification(String summary){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Home.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,Signal.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent pin=PendingIntent.getService(this,2,new Intent(this,Signal.class).setAction(PIN),PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder=new Notification.Builder(this,"signal").setSmallIcon(R.drawable.signal_mono)
            .setContentTitle("卫戍信标 · "+modes[mode]).setContentText(summary).setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open)
            .setStyle(new Notification.BigTextStyle().bigText(summary))
            .addAction(new Notification.Action.Builder(null,pinned()?"取消临时显示":"临时显示 10 分钟",pin).build());
        if(canOverride()){
            PendingIntent manual=PendingIntent.getService(this,3,new Intent(this,Signal.class).setAction(MANUAL),PendingIntent.FLAG_IMMUTABLE);
            builder.addAction(new Notification.Action.Builder(null,temporary()?"结束临时发现":"临时发现 10 分钟",manual).build());
        }
        return builder.addAction(new Notification.Action.Builder(null,"停止服务",stop).build()).build();
    }
    @Override public void onCreate(){
        super.onCreate();
        alerts=new Alerts(this);
        radio=new Radio(this,alerts);
        aware=new Aware(this,radio);
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("signal","信标运行状态",NotificationManager.IMPORTANCE_LOW));
        panel=new Panel(this);
        IntentFilter filter=new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        Intent initial=registerReceiver(powerEvents,filter);
        if(initial!=null)powerEvents.onReceive(this,initial);
    }
    @Override public int onStartCommand(Intent command,int flags,int id){
        SharedPreferences prefs=state(this);
        if(command!=null&&MANUAL.equals(command.getAction())){
            if(instance==this)toggleTemporary();
            else if(instance==null)stopSelf();
            return instance==null||mode==0?START_NOT_STICKY:START_STICKY;
        }
        if(command!=null&&PIN.equals(command.getAction())){
            if(instance==this&&Settings.canDrawOverlays(this))togglePin();
            else if(instance==null)stopSelf();
            else Toast.makeText(this,"请先允许显示悬浮窗",Toast.LENGTH_SHORT).show();
            return instance==null||mode==0?START_NOT_STICKY:START_STICKY;
        }
        if((command==null&&!prefs.getBoolean("started",false))||(command!=null&&"STOP".equals(command.getAction()))){
            end("信标已关闭");return START_NOT_STICKY;
        }
        manualUntil=0;
        mode=command==null?prefs.getInt("mode",1):command.getIntExtra("mode",0);
        if(!allowed(this)){end("请允许附近设备");return START_NOT_STICKY;}
        try{startForeground(71,notification("正在启动"));}
        catch(RuntimeException e){end("启动失败，请从首页重试");return START_NOT_STICKY;}
        instance=this;
        prefs.edit().putBoolean("started",mode!=0).putInt("mode",mode).apply();
        record(this,(command==null?"恢复待命 · ":"启动 · ")+modes[mode]);
        handler.removeCallbacks(tick);previous="";tick.run();
        return mode==0?START_NOT_STICKY:START_STICKY;
    }
    private final Runnable tick=new Runnable(){
        @Override public void run(){
            if(!allowed(Signal.this)){end("附近设备权限已撤回");return;}
            long now=SystemClock.elapsedRealtime();
            boolean awake=Game.unlocked(Signal.this);
            if(previousTick>0&&now-previousTick>6500&&awake)
                record(Signal.this,"检查间隔 "+((now-previousTick)/1000)+" 秒 · 请检查后台限制或锁屏");
            previousTick=now;
            boolean usage=Game.allowed(Signal.this);
            playing=game.current(Signal.this,usage&&awake);
            if(!awake||playing||mode!=1)manualUntil=0;
            boolean override=temporary();
            boolean wanted=mode!=1||playing||override;
            radio.run(wanted,playing,awake,SystemClock.elapsedRealtime());
            aware.update(wanted&&radio.enabled(),awake,playing,SystemClock.elapsedRealtime());
            if(!awake||Role.capturing)alerts.hide();
            boolean authorized=Settings.canDrawOverlays(Signal.this);
            if(!authorized||!awake)pinnedUntil=0;
            if(playing||!authorized||!awake)previewUntil=0;
            boolean preview=now<previewUntil;
            boolean display=playing||(override&&Home.active==null)||pinned()||preview||game.likely;
            String window;
            if(display&&authorized){
                try{window=panel.show()?panel.state():"添加失败";}
                catch(RuntimeException e){panel.hide();window="添加失败";}
            }else{
                panel.hide();window=authorized?"已收起":"未授权";
            }
            String gameState=!usage?"缺少使用情况访问":playing?"已识别游戏":game.likely?"横屏备用判断":preview?"游戏启动中":!game.issue.isEmpty()?game.issue:"未识别到游戏";
            String radioState=!wanted?"蓝牙待命":!radio.error.isEmpty()?radio.error:radio.enabled()?radio.status():"正在启动蓝牙";
            last=override?"临时发现 · "+radioState:mode==1&&!playing?(usage&&game.issue.isEmpty()?"待命中 · 等待游戏进入前台":gameState):
                playing?"游戏前台 · "+window+" · "+radioState:radioState;
            String report=gameState+" · "+(override?"临时发现 · ":"")+(pinned()?"临时显示 · ":"")+"悬浮窗"+window;
            if(playing&&radio.enabled())report+=" · "+radio.diagnostic();
            if(!report.equals(previousReport)){record(Signal.this,report);previousReport=report;}
            String summary=report+" · "+radioState;
            if(radio.courier.unread()>0)summary=(override?"临时发现 · ":"")+"有 "+radio.courier.unread()+" 条通讯动态 · 打开通讯查看";
            if(!summary.equals(previous)){
                getSystemService(NotificationManager.class).notify(71,notification(summary));
                previous=summary;
                state(Signal.this).edit().putString("summary",summary).apply();
            }
            handler.postDelayed(this,awake?1000:5000);
        }
    };
    void end(String reason){
        last=reason;pinnedUntil=0;
        state(this).edit().putBoolean("started",false).apply();
        record(this,reason);
        handler.removeCallbacks(tick);aware.stop("发现已关闭");radio.stop();panel.hide();alerts.stop();instance=null;
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    @Override public void onDestroy(){
        unregisterReceiver(powerEvents);
        handler.removeCallbacks(tick);aware.stop("发现已关闭");radio.stop();panel.hide();alerts.stop();
        if(instance==this){instance=null;last="信标已关闭";}
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent i){return null;}
}
