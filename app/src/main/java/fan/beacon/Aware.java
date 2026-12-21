package fan.beacon;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.wifi.aware.*;
import android.os.*;
import java.util.List;

final class Aware {
    private static final String NAME="fan.beacon.discovery";
    private final Signal service;
    private final ScanPolicy policy;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final AwareGate gate=new AwareGate();
    private WifiAwareSession session;
    private PublishDiscoverySession publisher;
    private SubscribeDiscoverySession subscriber;
    private long checkedAt=-1;
    private boolean available;

    Aware(Signal service,ScanPolicy policy){this.service=service;this.policy=policy;}
    static boolean supported(Context c){
        return Build.VERSION.SDK_INT>=33&&c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE);
    }
    static boolean granted(Context c){
        return Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES)==PackageManager.PERMISSION_GRANTED;
    }
    static boolean enabled(Context c){return Signal.state(c).getBoolean("aware",false);}
    static void enable(Context c,boolean value){
        Signal.state(c).edit().putBoolean("aware",value).apply();
        Signal.refreshPower();
    }
    static boolean available(Context c){
        try{
            WifiAwareManager m=c.getSystemService(WifiAwareManager.class);
            return m!=null&&m.isAvailable();
        }catch(RuntimeException e){return false;}
    }
    static String capability(Context c){
        if(Build.VERSION.SDK_INT<33)return "此功能需 Android 13 及以上";
        if(!supported(c))return "本机未报告支持 Wi-Fi Aware";
        return available(c)?"本机支持，系统当前可用":"本机支持，系统暂不可用";
    }
    String status(){return gate.status(SystemClock.elapsedRealtime());}
    void invalidate(){checkedAt=-1;}
    void update(boolean active,boolean awake,long now){
        if(!enabled(service)){stop("未开启");return;}
        boolean saving=policy.saving(Signal.power(service),Signal.autoSave(service));
        if(active&&awake&&!saving&&(checkedAt<0||now-checkedAt>=5000)){
            available=available(service);checkedAt=now;
        }
        String pause=AwareGate.blocked(true,supported(service),granted(service),active,awake,saving,available);
        if(!pause.isEmpty()){stop(pause);return;}
        if(gate.timedOut(now)){gate.failed(now);release();return;}
        long id=gate.begin(now);
        if(id==0)return;
        try{
            service.getSystemService(WifiAwareManager.class).attach(new AttachCallback(){
                @Override public void onAttached(WifiAwareSession s){
                    if(!gate.valid(id)){close(s);return;}
                    session=s;
                    try{
                        s.publish(new PublishConfig.Builder().setServiceName(NAME)
                            .setServiceSpecificInfo(new byte[]{AwareGate.VERSION})
                            .setPublishType(PublishConfig.PUBLISH_TYPE_UNSOLICITED).build(),new Events(id),main);
                        s.subscribe(new SubscribeConfig.Builder().setServiceName(NAME)
                            .setSubscribeType(SubscribeConfig.SUBSCRIBE_TYPE_PASSIVE).build(),new Events(id),main);
                    }catch(RuntimeException e){fail(id);}
                }
                @Override public void onAttachFailed(){fail(id);}
                @Override public void onAwareSessionTerminated(){fail(id);}
            },main);
        }catch(RuntimeException e){fail(id);}
    }
    private final class Events extends DiscoverySessionCallback {
        final long id;
        Events(long id){this.id=id;}
        @Override public void onPublishStarted(PublishDiscoverySession p){
            if(!gate.valid(id)){close(p);return;}
            publisher=p;gate.started(id,true);
        }
        @Override public void onSubscribeStarted(SubscribeDiscoverySession s){
            if(!gate.valid(id)){close(s);return;}
            subscriber=s;gate.started(id,false);
        }
        @Override public void onSessionConfigFailed(){fail(id);}
        @Override public void onSessionTerminated(){fail(id);}
        @Override public void onServiceDiscovered(PeerHandle peer,byte[] data,List<byte[]> filters){
            long now=SystemClock.elapsedRealtime();
            if(gate.hint(id,data,now))policy.arrived(now);
        }
    }
    private void fail(long id){
        if(!gate.valid(id))return;
        gate.failed(SystemClock.elapsedRealtime());
        release();
    }
    void stop(String cause){
        gate.close(cause);release();
    }
    private static void close(AutoCloseable resource){
        if(resource!=null)try{resource.close();}catch(Exception ignored){}
    }
    private void release(){
        close(subscriber);close(publisher);close(session);
        subscriber=null;publisher=null;session=null;
    }
}
