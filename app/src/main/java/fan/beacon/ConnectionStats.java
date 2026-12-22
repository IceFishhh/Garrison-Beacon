package fan.beacon;

// One set of measurements per conversation. Never store message text or peer identifiers.
final class ConnectionStats {
    private final long start;
    private boolean ble,wifi,sealed;
    long connectMs=-1,ackMs=-1;
    private long sentAt=-1;
    String fallback="";
    ConnectionStats(long now){start=now;}
    boolean attempt(boolean useWifi){
        if(sealed||(useWifi?wifi:ble))return false;
        if(useWifi)wifi=true;else ble=true;
        return true;
    }
    void connected(long now){
        if(!sealed)connectMs=Math.max(0,now-start);
        sealed=true;
    }
    void sent(long now){sentAt=now;}
    void received(long now){
        if(sentAt<0)return;
        ackMs=Math.max(0,now-sentAt);sentAt=-1;
    }
    static String duration(long ms){
        if(ms<0)return "—";
        if(ms==0)return "< 1 ms";
        if(ms<1000)return ms+" ms";
        return String.format(java.util.Locale.ROOT,"%.2f 秒",ms/1000.0);
    }
    String summary(){
        return (connectMs>=0?"建连 "+duration(connectMs):"对方发起")+
            (ackMs>=0?"  ·  回执 "+duration(ackMs):"");
    }
}
