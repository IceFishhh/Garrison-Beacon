package fan.beacon;

import android.*;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import static fan.beacon.Ui.*;

public final class Home extends Activity {
    static Home active;
    int mode;
    Terminal ui;
    boolean pendingStart,returningFromGame;
    Intent pendingGame;
    final Handler handler=new Handler(Looper.getMainLooper());
    String hint="";
    private final Runnable refresh=new Runnable(){public void run(){update();handler.postDelayed(this,800);}};
    @Override protected void onCreate(Bundle state){
        applyAppearance();
        super.onCreate(state);
        mode=getPreferences(0).getInt("mode",0);
        ui=new Terminal(this);
        ui.start(state);
        if(state==null&&ui.step==0&&"fan.beacon.INVITES".equals(getIntent().getAction()))openAlert(true);
        if(state==null&&getIntent().getBooleanExtra("review",false)&&Role.draft!=null)Role.edit(ui,Role.draft);
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,this::back);
    }
    void applyAppearance(){
        setTheme(Palette.get(this,false).dark?R.style.TerminalDark:R.style.Terminal);
    }
    void back(){if(!ui.back())finish();}
    @Override public void onBackPressed(){back();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);ui.save(out);}
    void openAlert(boolean invite){
        ui.page(0);
        if(invite)ui.inbox();
    }
    @Override public void onNewIntent(Intent i){super.onNewIntent(i);if(ui.step==0)openAlert("fan.beacon.INVITES".equals(i.getAction()));}
    void update(){ui.refresh();}
    boolean granted(String p){return checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED;}
    void change(int i){
        if(mode==i)return;
        boolean resume=Signal.instance!=null&&i!=0&&Signal.allowed(this)&&(i!=1||Game.allowed(this));
        if(!resume&&Signal.instance!=null)Signal.instance.end("信标已关闭");
        mode=i;getPreferences(0).edit().putInt("mode",i).apply();hint="";update();
        if(resume)startSignal();
    }
    void toggle(){
        hint="";
        if(Signal.instance!=null){Signal.instance.end("信标已关闭");update();return;}
        startSignal();
    }
    boolean startSignal(){
        if(!Signal.allowed(this)){pendingStart=true;requestNearby();return false;}
        if(mode==1&&!Game.allowed(this)){special(Settings.ACTION_USAGE_ACCESS_SETTINGS);return false;}
        try{
            startForegroundService(new Intent(this,Signal.class).putExtra("mode",mode));
            return true;
        }catch(RuntimeException e){hint="无法启动，请检查系统限制";Signal.record(this,hint);return false;}
    }
    Intent target(int i){return getPackageManager().getLaunchIntentForPackage(Game.PACKAGES[i]);}
    void openGame(){
        if(!Settings.canDrawOverlays(this)){special(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);return;}
        if(!Game.allowed(this)){special(Settings.ACTION_USAGE_ACCESS_SETTINGS);return;}
        Intent a=target(0),b=target(1);
        if(a!=null&&b!=null){
            new AlertDialog.Builder(this).setTitle("选择游戏").setItems(new String[]{"官服","B 服"},(d,i)->enter(i==0?a:b)).show();
        }else enter(a==null?b:a);
    }
    void enter(Intent intent){
        pendingGame=intent;
        if(Signal.instance==null&&!startSignal())return;
        pendingGame=null;
        if(intent==null){Toast.makeText(this,"未找到启动入口，请手动打开游戏",Toast.LENGTH_LONG).show();return;}
        awaitService(intent,0);
    }
    void awaitService(Intent intent,int attempt){
        if(isFinishing()||isDestroyed()||!hasWindowFocus())return;
        if(Signal.instance==null){
            if(attempt<20){handler.postDelayed(()->awaitService(intent,attempt+1),80);return;}
            Toast.makeText(this,"待命服务未启动，请查看诊断",Toast.LENGTH_LONG).show();
            return;
        }
        Signal.instance.prepareLaunch();
        returningFromGame=true;
        handler.postDelayed(()->{
            if(isFinishing()||isDestroyed()||!hasWindowFocus())return;
            try{startActivity(intent);}
            catch(RuntimeException e){
                if(Signal.instance!=null)Signal.instance.cancelPreview();
                Toast.makeText(this,"请手动打开游戏",Toast.LENGTH_LONG).show();
            }
        },260);
    }
    void diagnostics(){
        SharedPreferences p=Signal.state(this);
        String installed=(target(0)!=null?"官服 ":"")+(target(1)!=null?"B 服":"");
        String current=Signal.instance!=null?p.getString("summary","启动中"):
            p.getBoolean("started",false)?"上次待命已中断，请重新启动":"服务未运行";
        String body="后台限制  "+(getSystemService(ActivityManager.class).isBackgroundRestricted()?"系统报告受限":"系统未报告受限")
            +"\n游戏入口  "+(installed.isEmpty()?"未找到官服或 B 服":installed)
            +"\n使用情况访问  "+(Game.allowed(this)?"允许":"未授权")
            +"\n悬浮窗  "+(Settings.canDrawOverlays(this)?"允许":"未授权")
            +"\n当前  "+current+"\n\n最近状态（仅本机）\n"+p.getString("history","暂无记录")
            +"\n\n「已挂载」表示已添加窗口，目标应用仍可能限制显示。";
        new AlertDialog.Builder(this).setTitle("悬浮窗诊断").setMessage(body).setPositiveButton("关闭",null)
            .setNeutralButton("清除记录",(d,i)->p.edit().remove("history").apply()).show();
    }
    void requestNearby(){
        if(Signal.allowed(this)){details();return;}
        requestPermissions(Signal.REQUIRED,101);
    }
    @Override public void onRequestPermissionsResult(int request,String[] names,int[] results){
        super.onRequestPermissionsResult(request,names,results);
        if(request==102){
            boolean granted=Aware.granted(this);
            Aware.enable(this,granted);
            Toast.makeText(this,granted?"已开启辅助发现":"未获授权，继续使用蓝牙",Toast.LENGTH_SHORT).show();
            update();return;
        }
        if(request==101&&pendingStart){
            pendingStart=false;
            if(Signal.allowed(this)){
                Intent next=pendingGame;pendingGame=null;
                if(next!=null)handler.postDelayed(()->enter(next),350);
                else startSignal();
            }else pendingGame=null;
        }
        if(request==101&&!Signal.allowed(this)){
            hint="尚未允许附近设备";
            if(!shouldShowRequestPermissionRationale(Signal.REQUIRED[0]))details();
        }
    }
    void details(){special(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);}
    void special(String action){
        try{startActivity(new Intent(action,Uri.parse("package:"+getPackageName())));}
        catch(ActivityNotFoundException e){
            try{startActivity(new Intent(action));}
            catch(ActivityNotFoundException ignored){Toast.makeText(this,"请在系统设置中手动授权",Toast.LENGTH_LONG).show();}
        }
    }
    @Override protected void onResume(){
        super.onResume();active=this;hint="";
        if(returningFromGame&&Signal.instance!=null)Signal.instance.cancelPreview();
        returningFromGame=false;
        refresh.run();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==47&&result==RESULT_OK&&data!=null&&data.getData()!=null)Role.importImage(this,data.getData());
    }
    @Override protected void onPause(){if(active==this){active=null;Alerts.dismissCurrent();}handler.removeCallbacks(refresh);super.onPause();}
}
