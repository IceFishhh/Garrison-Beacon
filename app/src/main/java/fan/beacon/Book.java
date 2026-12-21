package fan.beacon;

import android.content.*;
import java.time.LocalDate;
import java.util.*;
import org.json.*;

// Main-thread repository. Pair material never appears in a broadcast or the UI.
final class Book {
    static final int LIMIT=32;
    private static Book instance;
    static Book get(Context c){
        if(instance==null)instance=new Book(c.getApplicationContext());
        return instance;
    }
    final SharedPreferences prefs;
    final ArrayList<Card> cards=new ArrayList<>();
    int revision;
    static final class Card {
        int number;
        byte[] key;
        boolean friend;
        String alias="";
        final ArrayList<String> days=new ArrayList<>();
        String name(){return alias.isEmpty()?String.format(Locale.ROOT,"博士 %03d",number):alias;}
        String role(){return friend?"好友":"交汇对象";}
        String latest(){return days.isEmpty()?"暂无交汇":days.get(0);}
        String slot(){return "contact-"+number;}
    }
    private Book(Context c){
        prefs=c.getSharedPreferences("contacts-v1",Context.MODE_PRIVATE);
        for(String slot:prefs.getAll().keySet())if(slot.startsWith("contact-")){
            try{
                JSONObject obj=new JSONObject(prefs.getString(slot,""));
                Card card=new Card();card.number=obj.getInt("number");
                card.key=Base64.getDecoder().decode(obj.getString("key"));
                if(card.key.length!=32||!card.slot().equals(slot)||cards.size()>=LIMIT)continue;
                card.friend=obj.getBoolean("friend");card.alias=obj.optString("alias");
                JSONArray history=obj.getJSONArray("days");
                for(int i=0;i<history.length()&&i<50;i++)card.days.add(history.getString(i));
                cards.add(card);
            }catch(Exception ignored){}
        }
        cards.sort(Comparator.comparingInt(x->x.number));
    }
    void save(Card card){
        if(!cards.contains(card))return;
        try{
            JSONObject obj=new JSONObject().put("number",card.number).put("friend",card.friend)
                .put("key",Base64.getEncoder().encodeToString(card.key)).put("alias",card.alias)
                .put("days",new JSONArray(card.days));
            prefs.edit().putString(card.slot(),obj.toString()).putInt("sequence",
                Math.max(prefs.getInt("sequence",0),card.number)).apply();
            revision++;
        }catch(JSONException e){throw new IllegalStateException(e);}
    }
    boolean quiet(){return prefs.getBoolean("quiet",false);}
    void setQuiet(boolean enabled){
        if(enabled==quiet())return;
        prefs.edit().putBoolean("quiet",enabled).apply();revision++;
        Courier link=Signal.social();
        if(link!=null)link.policyChanged();
    }
    boolean recording(){return prefs.getBoolean("recording",true);}
    void toggle(){
        prefs.edit().putBoolean("recording",!recording()).apply();revision++;
    }
    Card add(byte[] key,boolean friend,boolean record){
        if(cards.size()>=LIMIT||key.length!=32)return null;
        for(Card c:cards)if(Arrays.equals(key,c.key))return null;
        Card card=new Card();card.key=key.clone();card.friend=friend;
        card.number=prefs.getInt("sequence",0)+1;
        cards.add(card);if(record)meet(card);else save(card);return card;
    }
    void meet(Card card){
        if(!cards.contains(card))return;
        card.days.add(0,LocalDate.now().toString());
        if(card.days.size()>50)card.days.remove(50);
        save(card);
    }
    void forget(Card card){
        if(!cards.remove(card))return;
        prefs.edit().remove(card.slot()).apply();card.days.clear();
        Arrays.fill(card.key,(byte)0);revision++;
        Courier link=Signal.social();
        if(link!=null)for(Courier.Chat chat:link.chats)
            if(chat.bond.card==card){chat.bond.card=null;chat.bond.reset("本机已移除");link.changes++;}
    }
    List<Card> friends(){
        ArrayList<Card> out=new ArrayList<>();
        for(Card c:cards)if(c.friend)out.add(c);
        return out;
    }
}
