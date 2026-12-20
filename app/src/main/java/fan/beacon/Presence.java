package fan.beacon;

import java.util.HashMap;
import java.util.Map;

// Usage events for distinct activities can overlap during rotation and multi-window use.
final class Presence {
    static final int RESUME=1, PAUSE=2, STOP=23;
    private static final class State {
        long at, resumedAt;
        int event;
    }
    private final Map<String,State> states=new HashMap<>();
    void clear(){states.clear();}
    void accept(String activity,int type,long at){
        if(type!=RESUME&&type!=PAUSE&&type!=STOP)return;
        State s=states.computeIfAbsent(activity,k->new State());
        if(at<s.at)return;
        if(type==RESUME)s.resumedAt=at;
        else if(type==STOP)s.resumedAt=0;
        s.at=at;s.event=type;
    }
    boolean visible(long now){
        for(State s:states.values()){
            if(s.event==RESUME)return true;
            if(s.event==PAUSE&&s.resumedAt>0&&now-s.at<2200)return true;
        }
        return false;
    }
}
