package fan.beacon;

import java.util.*;

final class Peers {
    static final long TTL=18000,AWARE_TTL=65000;
    static final int NEAR=0, STANDARD=1, WIDE=2;
    static final String[] ranges={"近距","标准","广域"};
    private int range=STANDARD;
    // Filter on signal quality only. Never convert RSSI to a physical distance.
    private boolean accepts(int rssi,boolean present){
        if(rssi==127)return range!=NEAR; // unavailable
        return range==WIDE||rssi>=(range==NEAR?-67:-85)-(present?6:0);
    }
    void setRange(int value){
        if(range==value)return;
        range=value;
        for(Seen p:seen.values())if(p.ble&&!accepts(p.rssi,false))p.dropBle();
        prune();
    }
    static final class Seen {
        int number,port,rssi;
        byte[] token;
        long time;
        boolean playing,quiet;
        String action(){return quiet?"申请通讯":"直接交流";}
        Object source,aware;
        boolean ble,wifiPlaying,wifiQuiet;
        long wifiTime;
        boolean reachable(){return port>0||aware!=null;}
        boolean useWifi(boolean prefer){return aware!=null&&(port==0||prefer);}
        String route(){return aware==null?"蓝牙":port>0?"蓝牙 + Wi-Fi":"Wi-Fi Aware";}
        void dropBle(){
            ble=false;source=null;port=0;time=0;
            playing=wifiPlaying;quiet=wifiQuiet;
        }
    }
    private final Map<String,Seen> seen=new LinkedHashMap<>();
    private int sequence;
    List<Seen> snapshot(){return new ArrayList<>(seen.values());}
    Seen find(byte[] token,long now){
        Seen p=seen.get(Arrays.toString(token));
        return p!=null&&p.port>0&&now-p.time<TTL?p:null;
    }
    Seen wifi(byte[] token,long now){
        Seen p=seen.get(Arrays.toString(token));
        return p!=null&&p.aware!=null&&now-p.wifiTime<AWARE_TTL?p:null;
    }
    boolean receiveWifi(byte[] token,byte[] own,Object handle,long now,boolean playing,boolean quiet){
        if(handle==null||token.length!=8||Arrays.equals(own,token))return false;
        String key=Arrays.toString(token);
        Seen p=seen.get(key);
        boolean arrived=p==null;
        for(Seen old:seen.values())if(old!=p&&handle.equals(old.aware)){
            if(now<old.wifiTime)return false;
            old.aware=null;arrived=false;
        }
        prune();
        if(p==null){
            if(seen.size()>=128)return false;
            p=pending(token);seen.put(key,p);
        }
        if(now<p.wifiTime)return false;
        p.aware=handle;p.wifiTime=now;p.wifiPlaying=playing;p.wifiQuiet=quiet;
        if(!p.ble){p.playing=playing;p.quiet=quiet;}
        return arrived;
    }
    void removeWifi(Object handle){
        for(Seen p:seen.values())if(handle==null||handle.equals(p.aware))p.aware=null;
        prune();
    }
    private void prune(){seen.values().removeIf(p->!p.ble&&p.aware==null);}
    Seen pending(byte[] token){
        Seen p=new Seen();p.number=++sequence;p.token=token.clone();return p;
    }
    static String display(byte[] token){
        StringBuilder out=new StringBuilder();
        for(int i=0;i<token.length;i++){
            if(i>0&&i%2==0)out.append(' ');
            out.append(String.format(Locale.ROOT,"%02X",token[i]&255));
        }
        return out.toString();
    }
    void receive(byte[] data,byte[] own,long now,Object source) {
        receive(data,own,now,source,false);
    }
    void receive(byte[] data,byte[] own,long now,Object source,boolean quiet) {
        receive(data,own,now,source,quiet,0);
    }
    boolean receive(byte[] data,byte[] own,long now,Object source,boolean quiet,int rssi) {
        if(data==null || (data.length!=8&&data.length!=10) || (data[0]&0xfe)!=0x10) return false;
        String id=id(data);
        if(id.equals(id(own))) return false;
        Seen existing=seen.get(id);
        if(!accepts(rssi,existing!=null&&existing.ble))return false;
        boolean arrived=existing==null;
        // Deduplicate a rotating token when the radio source is unchanged.
        // The opaque source is kept only until expiry, never serialized or displayed.
        if(source!=null&&(existing==null||!existing.ble)){
            for(Seen old:seen.values())if(source.equals(old.source)){
                if(now<old.time)return false;
                arrived=false;
            }
            for(Seen old:seen.values())if(source.equals(old.source))old.dropBle();
            prune();
        }
        Seen item=seen.computeIfAbsent(id,key->new Seen());
        if(now<item.time)return false;
        item.ble=true;item.rssi=rssi;
        if(item.number==0)item.number=++sequence;
        item.port=data.length==10?data[1]&255:0;
        item.token=Arrays.copyOfRange(data,data.length==10?2:1,data.length);
        item.source=source;
        item.time=now;
        item.playing=(data[0]&1)==1;
        item.quiet=quiet;
        return arrived;
    }
    private String id(byte[] packet) {return Arrays.toString(Arrays.copyOfRange(packet,packet.length==10?2:1,packet.length));}
    void expire(long now){
        for(Seen p:seen.values()){
            if(p.ble&&now-p.time>=TTL)p.dropBle();
            if(p.aware!=null&&now-p.wifiTime>=AWARE_TTL)p.aware=null;
        }
        prune();
    }
    void clear(){seen.clear();}
    int count(){return seen.size();}
    int playing(){int n=0;for(Seen s:seen.values())if(s.playing)n++;return n;}
}
