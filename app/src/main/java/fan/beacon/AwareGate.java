package fan.beacon;

// Hints may accelerate BLE scanning. They never add a peer or authorize a connection.
final class AwareGate {
    static final byte VERSION=1;
    private long serial,deadline,retryAt,lastHint=-1;
    private boolean publishing,listening;
    private String pause="等待蓝牙发现";

    static String blocked(boolean enabled,boolean supported,boolean granted,boolean active,
                          boolean awake,boolean saving,boolean available){
        if(!supported)return "设备不支持";
        if(!enabled)return "未开启";
        if(!granted)return "未授权";
        if(!active)return "等待蓝牙发现";
        if(!awake)return "锁屏暂停";
        if(saving)return "节能暂停";
        if(!available)return "系统暂不可用";
        return "";
    }
    boolean running(){return deadline!=0;}
    boolean valid(long id){return running()&&id==serial;}
    boolean ready(){return running()&&publishing&&listening;}
    long begin(long now){
        if(running()||now<retryAt)return 0;
        deadline=now+15000;pause="";
        return ++serial;
    }
    void started(long id,boolean publisher){
        if(valid(id)){
            if(publisher)publishing=true;else listening=true;
        }
    }
    boolean timedOut(long now){return running()&&!ready()&&now>=deadline;}
    void close(String cause){
        deadline=0;publishing=listening=false;pause=cause;
    }
    void failed(long now){
        close("启动中断，稍后重试");
        retryAt=now+60000;
    }
    boolean hint(long id,byte[] data,long now){
        if(!valid(id)||data==null||data.length!=1||data[0]!=VERSION)return false;
        if(lastHint>=0&&now-lastHint<45000)return false;
        lastHint=now;return true;
    }
    String status(long now){
        if(!running())return pause.isEmpty()?"等待重试":pause;
        if(!ready())return "正在启动";
        return lastHint>=0&&now-lastHint<15000?"已收到辅助信号":"辅助发现中";
    }
}
