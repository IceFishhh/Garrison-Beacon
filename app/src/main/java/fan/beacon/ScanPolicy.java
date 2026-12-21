package fan.beacon;

// All deadlines use elapsed realtime. No timers wake the phone for a scan.
final class ScanPolicy {
    static final int ECO=0,BALANCED=1,ENHANCED=2;
    static final String[] names={"节能","均衡","增强"};
    static final int LOW=0,NORMAL=1,FAST=2;
    static final String[] labels={"低功耗扫描","常规扫描","快速搜寻"};
    private int previous=-1,selected=-1;
    private boolean wasPlaying,locked,lowBattery;
    private long burstUntil,requestUntil,nextArrival,lastNearby;
    String reason="";

    void battery(int level,int scale,boolean plugged){
        if(plugged)lowBattery=false;
        else if(scale>0&&level>=0&&level<=scale)
            lowBattery=100L*level<(lowBattery?25L:20L)*scale;
    }
    boolean saving(int mode,boolean auto){return mode==ECO||auto&&lowBattery;}
    void reset(){
        previous=selected=-1;wasPlaying=false;locked=false;
        burstUntil=requestUntil=nextArrival=lastNearby=0;
        reason="";
    }
    void request(long now){
        if(!locked&&now>=requestUntil)requestUntil=now+12000;
    }
    void arrived(long now){
        if(!locked&&previous>ECO&&now>=nextArrival){
            if(now>=burstUntil)burstUntil=now+(previous==ENHANCED?15000:8000);
            nextArrival=now+45000;
        }
    }
    int choose(long now,int mode,boolean auto,boolean unlocked,boolean playing,boolean nearby,boolean connected){
        locked=!unlocked;
        boolean saving=auto&&lowBattery;
        int effective=locked||saving?ECO:mode;
        boolean start=selected!=mode||playing&&!wasPlaying;
        selected=mode;
        previous=effective;wasPlaying=playing;
        if(start||nearby)lastNearby=now;
        if(start)burstUntil=now+(effective==ENHANCED?30000:12000);
        if(effective==ECO)burstUntil=0;
        if(locked)requestUntil=0;
        if(now<requestUntil){reason="临时加速";return FAST;}
        if(effective==ECO){
            reason=locked?"锁屏":saving?"低电量":"节能模式";
            return LOW;
        }
        if(connected){
            burstUntil=0;
            reason="通讯中";
            return mode==BALANCED?LOW:NORMAL;
        }
        if(now<burstUntil){reason="搜寻附近博士";return FAST;}
        if(mode==BALANCED&&now-lastNearby>=60000){reason="附近暂无博士";return LOW;}
        reason=names[mode]+"模式";
        return NORMAL;
    }
}
