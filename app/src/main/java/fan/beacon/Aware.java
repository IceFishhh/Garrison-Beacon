package fan.beacon;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.wifi.aware.*;
import android.os.*;
import java.util.List;
import java.util.Arrays;

final class Aware {
    private static final String NAME="fan.beacon.discovery";
    private final Signal service;
    private final ScanPolicy policy;
    private final Courier courier;
    private final WifiLinks links;
    private boolean twoWay,playing;
    private byte[] lastData;
    private long lastPublish;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final AwareGate gate=new AwareGate();
    private WifiAwareSession session;
    private PublishDiscoverySession publisher;
    private SubscribeDiscoverySession subscriber;
    private long checkedAt=-1;
    private boolean available;

    Aware(Signal service,Radio radio){
        this.service=service;policy=radio.policy;courier=radio.courier;
        links=new WifiLinks(service,courier);
    }
    static boolean direct(Context c){return enabled(c)&&Signal.state(c).getBoolean("awareDirect",false);}
    static boolean prefer(Context c){return direct(c)&&Signal.state(c).getBoolean("preferAware",false);}
    static void toggleDirect(Context c){
        Signal.state(c).edit().putBoolean("awareDirect",!direct(c)).apply();
        Signal.refreshPower();
    }
    static boolean supported(Context c){
        return Build.VERSION.SDK_INT>=33&&c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE);
    }
    static boolean granted(Context c){
        return Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(Manifest.permission.NEARBY_WIFI_DEVICES)==PackageManager.PERMISSION_GRANTED;
    }
    static boolean enabled(Context c){return Signal.state(c).getBoolean("aware",false);}
    static void enable(Context c,boolean value){
        android.content.SharedPreferences.Editor changes=Signal.state(c).edit().putBoolean("aware",value);
        if(!value)changes.putBoolean("awareDirect",false).putBoolean("preferAware",false);
        changes.apply();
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
        if(available(c))return "本机支持，系统当前可用";
        try{
            android.net.wifi.WifiManager wifi=c.getApplicationContext().getSystemService(android.net.wifi.WifiManager.class);
            if(wifi!=null&&!wifi.isWifiEnabled())return "请先打开 WLAN，无需连接热点";
            if(!c.getSystemService(android.location.LocationManager.class).isLocationEnabled())
                return "系统暂不可用，请检查定位开关";
        }catch(RuntimeException ignored){}
        return "系统暂不可用，请检查热点或投屏占用";
    }
    String status(){
        if(gate.ready()&&twoWay){
            if(!courier.ready())return "等待通讯通道就绪";
            int count=0;
            for(Peers.Seen p:courier.peers.snapshot())if(p.aware!=null)count++;
            return "直连发现中 · "+count+" 位支持直连";
        }
        return gate.status(SystemClock.elapsedRealtime());
    }
    private PublishConfig config(){
        long now=SystemClock.elapsedRealtime();
        lastData=twoWay&&courier.ready()?AwareFrame.beacon(courier.identity.id,playing,courier.book.quiet(),(int)(now/20000)):
            new byte[]{AwareGate.VERSION};
        lastPublish=now;
        return new PublishConfig.Builder().setServiceName(NAME).setServiceSpecificInfo(lastData)
            .setPublishType(PublishConfig.PUBLISH_TYPE_UNSOLICITED).build();
    }
    void invalidate(){checkedAt=-1;}
    void update(boolean active,boolean awake,boolean game,long now){
        playing=game;
        if(!enabled(service)){stop("未开启");return;}
        boolean saving=policy.saving(Signal.power(service),Signal.autoSave(service));
        if(active&&awake&&!saving&&(checkedAt<0||now-checkedAt>=5000)){
            available=available(service);checkedAt=now;
        }
        String pause=AwareGate.blocked(true,supported(service),granted(service),active,awake,saving,available);
        if(!pause.isEmpty()){stop(pause);return;}
        boolean desired=direct(service);
        if(twoWay!=desired){stop("切换中");twoWay=desired;}
        if(twoWay&&publisher!=null&&courier.ready()){
            byte[] next=AwareFrame.beacon(courier.identity.id,game,courier.book.quiet(),(int)(lastPublish/20000));
            if(now-lastPublish>=20000||!Arrays.equals(lastData,next)){
                try{publisher.updatePublish(config());}
                catch(RuntimeException e){gate.failed(now);release();return;}
            }
        }
        if(gate.timedOut(now)){gate.failed(now);release();return;}
        long id=gate.begin(now);
        if(id==0)return;
        try{
            service.getSystemService(WifiAwareManager.class).attach(new AttachCallback(){
                @Override public void onAttached(WifiAwareSession s){
                    if(!gate.valid(id)){close(s);return;}
                    session=s;
                    try{
                        s.publish(config(),new Events(id,true),main);
                        s.subscribe(new SubscribeConfig.Builder().setServiceName(NAME)
                            .setSubscribeType(SubscribeConfig.SUBSCRIBE_TYPE_PASSIVE).build(),new Events(id,false),main);
                    }catch(RuntimeException e){fail(id);}
                }
                @Override public void onAttachFailed(){fail(id);}
                @Override public void onAwareSessionTerminated(){fail(id);}
            },main);
        }catch(RuntimeException e){fail(id);}
    }
    private final class Events extends DiscoverySessionCallback {
        final long id;
        final boolean published;
        Events(long id,boolean published){this.id=id;this.published=published;}
        void ready(){if(twoWay&&gate.ready())links.start(publisher,subscriber);}
        @Override public void onPublishStarted(PublishDiscoverySession p){
            if(!gate.valid(id)){close(p);return;}
            publisher=p;gate.started(id,true);ready();
        }
        @Override public void onSubscribeStarted(SubscribeDiscoverySession s){
            if(!gate.valid(id)){close(s);return;}
            subscriber=s;gate.started(id,false);ready();
        }
        @Override public void onSessionConfigFailed(){fail(id);}
        @Override public void onSessionTerminated(){fail(id);}
        @Override public void onServiceDiscovered(PeerHandle peer,byte[] data,List<byte[]> filters){
            long now=SystemClock.elapsedRealtime();
            if(!gate.valid(id))return;
            if(!AwareFrame.valid(data)){
                if(gate.hint(id,data,now))policy.arrived(now);
                return;
            }
            if(!twoWay||!courier.ready()){
                if(gate.hint(id,new byte[]{AwareGate.VERSION},now))policy.arrived(now);
                return;
            }
            byte[] token=Arrays.copyOfRange(data,3,11);
            if(courier.peers.receiveWifi(token,courier.identity.id,peer,now,(data[1]&1)!=0,(data[1]&2)!=0)){
                policy.arrived(now);service.alerts.discovered();
            }
        }
        @Override public void onServiceLost(PeerHandle peer,int reason){
            if(!published&&gate.valid(id))courier.peers.removeWifi(peer);
        }
        @Override public void onMessageReceived(PeerHandle peer,byte[] data){
            if(gate.valid(id)&&twoWay&&gate.ready())links.message(published,peer,data);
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
        if(courier.wifi!=null||twoWay)links.stop();
        close(subscriber);close(publisher);close(session);
        subscriber=null;publisher=null;session=null;
    }
}
