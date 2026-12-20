package fan.beacon;

import java.util.*;

final class Peers {
    static final long TTL=18000;
    static final class Seen {
        int number,port;
        byte[] token;
        long time;
        boolean playing;
        Object source;
    }
    private final Map<String,Seen> seen=new LinkedHashMap<>();
    private int sequence;
    List<Seen> snapshot(){return new ArrayList<>(seen.values());}
    Seen find(byte[] token,long now){
        Seen p=seen.get(Arrays.toString(token));
        return p!=null&&p.port>0&&now-p.time<TTL?p:null;
    }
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
        if(data==null || (data.length!=8&&data.length!=10) || (data[0]&0xfe)!=0x10) return;
        String id=id(data);
        if(id.equals(id(own))) return;
        // Deduplicate a rotating token when the radio source is unchanged.
        // The opaque source is kept only until expiry, never serialized or displayed.
        if(source!=null&&!seen.containsKey(id)){
            for(Seen old:seen.values())if(source.equals(old.source)&&now<old.time)return;
            seen.values().removeIf(old->source.equals(old.source));
        }
        Seen item=seen.computeIfAbsent(id,key->new Seen());
        if(now<item.time)return;
        if(item.number==0)item.number=++sequence;
        item.port=data.length==10?data[1]&255:0;
        item.token=Arrays.copyOfRange(data,data.length==10?2:1,data.length);
        item.source=source;
        item.time=now;
        item.playing=(data[0]&1)==1;
    }
    private String id(byte[] packet) {return Arrays.toString(Arrays.copyOfRange(packet,packet.length==10?2:1,packet.length));}
    void expire(long now){seen.values().removeIf(item->now-item.time>=TTL);}
    void clear(){seen.clear();}
    int count(){return seen.size();}
    int playing(){int n=0;for(Seen s:seen.values())if(s.playing)n++;return n;}
}
