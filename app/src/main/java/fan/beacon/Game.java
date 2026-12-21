package fan.beacon;

import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.os.*;

final class Game {
    static final String[] PACKAGES={"com.hypergryph.arknights","com.hypergryph.arknights.bilibili"};
    static boolean allowed(Context c){
        AppOpsManager op=c.getSystemService(AppOpsManager.class);
        return op.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;
    }
    private final Presence presence=new Presence();
    private long cursor;
    private long lastSuccess;
    private boolean filtered=Build.VERSION.SDK_INT>=35;
    private long lastStopped, lastCheck;
    boolean likely;
    private long likelySince;
    private boolean landscape(Context c){
        android.view.Display display=c.getSystemService(android.hardware.display.DisplayManager.class)
            .getDisplay(android.view.Display.DEFAULT_DISPLAY);
        if(display==null)return false;
        android.graphics.Point size=new android.graphics.Point();
        display.getRealSize(size);
        return size.x>size.y;
    }
    private static boolean target(String pkg){return PACKAGES[0].equals(pkg)||PACKAGES[1].equals(pkg);}
    private void read(UsageEvents events){
        if(events==null)throw new IllegalStateException();
        UsageEvents.Event event=new UsageEvents.Event();
        while(events.hasNextEvent()){
            events.getNextEvent(event);
            String pkg=event.getPackageName();
            if(!target(pkg))continue;
            int kind=event.getEventType();
            if(kind==UsageEvents.Event.ACTIVITY_STOPPED||kind==UsageEvents.Event.ACTIVITY_PAUSED)
                lastStopped=Math.max(lastStopped,event.getTimeStamp());
            presence.accept(pkg+"/"+event.getClassName(),kind,event.getTimeStamp());
        }
    }
    // Last-use data is only a hint for the window, never proof for a BLE game flag.
    private boolean recentGame(UsageStatsManager stats,long now){
        long gameAt=0,otherAt=0;
        for(UsageStats item:stats.queryUsageStats(UsageStatsManager.INTERVAL_DAILY,now-60000,now)){
            if(target(item.getPackageName()))gameAt=Math.max(gameAt,item.getLastTimeUsed());
            else otherAt=Math.max(otherAt,item.getLastTimeUsed());
        }
        return gameAt>otherAt && gameAt>lastStopped+500 && (now-gameAt<30000 || (likelySince>0&&now-likelySince<600000));
    }
    String issue="";
    static boolean unlocked(Context c){
        return c.getSystemService(PowerManager.class).isInteractive()&&!c.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    private UsageEvents query(UsageStatsManager stats,long start,long end){
        if(Build.VERSION.SDK_INT>=35&&filtered){
            try{
                UsageEvents result=stats.queryEvents(new UsageEventsQuery.Builder(start,end)
                    .setPackageNames(PACKAGES)
                    .setEventTypes(UsageEvents.Event.ACTIVITY_RESUMED,UsageEvents.Event.ACTIVITY_PAUSED,
                        UsageEvents.Event.ACTIVITY_STOPPED).build());
                if(result!=null)return result;
            }catch(RuntimeException ignored){}
            filtered=false;
        }
        return stats.queryEvents(start,end);
    }
    boolean current(Context c,boolean canObserve){
        issue="";
        if(!canObserve){cursor=0;presence.clear();likely=false;likelySince=0;return false;}
        long end=System.currentTimeMillis();
        if(cursor>end||cursor==0)presence.clear();
        // Overlap the previous read so delayed events can still arrive.
        long start=cursor>0&&cursor<=end?cursor-10000:end-300000;
        UsageStatsManager stats=c.getSystemService(UsageStatsManager.class);
        try{
            read(query(stats,start,end));
            cursor=end;lastSuccess=SystemClock.elapsedRealtime();
        }catch(RuntimeException e){
            issue="使用事件暂不可用";
        }
        boolean confirmed=presence.visible(end)&&SystemClock.elapsedRealtime()-lastSuccess<=2500;
        if(!confirmed && landscape(c)){
            if(end-lastCheck>=2500||end<lastCheck){
                lastCheck=end;
                // Some systems return a valid but empty package-filtered event stream.
                try{
                    if(filtered){
                        read(stats.queryEvents(end-30000,end));
                        if(presence.visible(end)){
                            filtered=false;confirmed=true;lastSuccess=SystemClock.elapsedRealtime();issue="";
                        }
                    }
                    likely=!confirmed&&recentGame(stats,end);
                }catch(RuntimeException ignored){likely=false;}
            }
        }else likely=false;
        if(!likely)likelySince=0;
        else if(likelySince==0)likelySince=end;
        return confirmed;
    }
}
