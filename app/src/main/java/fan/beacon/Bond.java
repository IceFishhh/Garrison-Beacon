package fan.beacon;

import java.util.*;
import java.security.GeneralSecurityException;
import fan.beacon.Courier.Chat;

final class Bond {
    static final int HELLO=8,PROOF=9,OFFER=10,ACCEPT=11,DECLINE=12,CANCEL=13,RECEIPT=14;
    static final int RECORD=1,FRIEND=2;
    private final Chat chat;
    private final Book book;
    private byte[] local,remote,proposal,accepted;
    Book.Card card;
    int incoming,outgoing;
    boolean ready,record;
    String status="";
    Bond(Chat c,Book b){chat=c;book=b;}
    void start(){
        if(!chat.channel.contacts){status="请双方更新至 0.13 或更高版本";return;}
        record=book.recording();local=Recognition.fresh(17);
        local[16]=(byte)(record?1:0);send(HELLO,local);
    }
    void send(int type,byte[] payload){
        byte[] frame=new byte[1+payload.length];frame[0]=(byte)type;
        System.arraycopy(payload,0,frame,1,payload.length);chat.write(frame);
    }
    void reset(String note){
        incoming=outgoing=0;proposal=accepted=null;status=note;
    }
    void update(boolean notify){
        chat.changed(notify);
    }
    boolean waiting(){return incoming>0&&accepted==null;}
    boolean available(){return ready&&chat.open()&&proposal==null&&(card==null||!card.friend);}
    String title(){
        if(!status.isEmpty())return status;
        if(!ready)return "正在核对交汇档案";
        if(incoming>0)return incoming==FRIEND?"对方申请添加好友":"对方申请记录交汇";
        if(outgoing>0)return "等待对方确认";
        if(card!=null)return card.role()+"  /  交汇 "+card.days.size()+" 次"+(record?"":"  ·  已暂停");
        return "陌生人  /  本次临时通讯";
    }
    String notice(){
        return record?"同意后双方在本机保存关系。以后重新同意通讯时识别彼此，双方开启记录时记下日期。":
            "本次暂停记录日期。双方同意后仅保存好友关系，下次通讯时可识别彼此。";
    }
    void offer(int kind){
        if(!available()||(kind==RECORD&&(!record||card!=null)))return;
        if(card==null&&book.cards.size()>=Book.LIMIT){status="档案已满，请先移除旧记录";update(false);return;}
        status="";outgoing=kind;proposal=Recognition.fresh(9);proposal[0]=(byte)kind;
        send(OFFER,proposal);timeout(proposal);update(false);
    }
    void timeout(byte[] request){
        chat.later(()->{
            if(!chat.open()||proposal!=request)return;
            if(accepted==null)send(incoming>0?DECLINE:CANCEL,proposal);
            reset("关系申请已超时");update(false);
        },90000);
    }
    void cancel(){
        if(!chat.open()||outgoing==0)return;
        send(CANCEL,proposal);reset("已撤回关系申请");update(false);
    }
    void answer(boolean yes){
        if(!chat.open()||incoming==0||accepted!=null)return;
        if(!yes||(card==null&&book.cards.size()>=Book.LIMIT)){
            send(DECLINE,proposal);reset(yes?"本机档案已满":"已拒绝，临时通讯仍可用");update(false);return;
        }
        // A new shared record is issued only after the recipient accepts.
        accepted=card==null?Recognition.fresh(32):new byte[0];
        byte[] data=Arrays.copyOf(proposal,proposal.length+accepted.length);
        System.arraycopy(accepted,0,data,proposal.length,accepted.length);
        send(ACCEPT,data);status="等待保存确认";update(false);
    }
    private boolean commit(byte[] key){
        boolean friend=proposal[0]==FRIEND;
        if(card==null){
            if(key.length!=32)return false;
            card=book.add(key,friend,record);
            if(card==null)return false;
        }else{
            if(key.length!=0||!friend)return false;
            card.friend=true;book.save(card);
        }
        reset("");update(true);return true;
    }
    private List<byte[]> keys(){
        List<byte[]> keys=new ArrayList<>();
        for(Book.Card c:book.cards)keys.add(c.key);
        return keys;
    }
    boolean read(byte[] frame){
        if(local==null)return false;
        int type=frame[0]&255;
        byte[] data=Arrays.copyOfRange(frame,1,frame.length);
        try{
            if(type==HELLO&&remote==null&&data.length==17&&(data[16]==0||data[16]==1)&&!Arrays.equals(local,data)){
                record=record&&data[16]==1;remote=data;send(PROOF,Recognition.reply(keys(),local,remote,Book.LIMIT));return true;
            }
            if(type==PROOF&&remote!=null&&!ready&&data.length==32*Book.LIMIT){
                int index=Recognition.match(keys(),local,remote,data);
                if(index>=0){card=book.cards.get(index);if(record)book.meet(card);}
                ready=true;update(false);return true;
            }
        }catch(GeneralSecurityException e){return false;}
        if(!ready)return false;
        if(type==OFFER&&data.length==9&&(data[0]==RECORD||data[0]==FRIEND)){
            if(!available()||(data[0]==RECORD&&(!record||card!=null))||(card==null&&book.cards.size()>=Book.LIMIT)){
                send(DECLINE,data);return true;
            }
            incoming=data[0];proposal=data;status="";timeout(data);update(true);return true;
        }
        if(type<ACCEPT||type>RECEIPT||(data.length!=9&&!(type==ACCEPT&&data.length==41)))return false;
        if(proposal==null||!Arrays.equals(proposal,Arrays.copyOf(data,9)))return true;
        if(type==DECLINE&&outgoing>0){reset("对方未接受，仍可继续通讯");update(true);}
        else if(type==CANCEL&&incoming>0){reset("对方已撤回申请");update(false);}
        else if(type==ACCEPT&&outgoing>0){
            byte[] id=proposal;
            if(commit(Arrays.copyOfRange(data,9,data.length)))send(RECEIPT,id);
            else{send(CANCEL,id);reset("未能保存，请检查档案容量");update(false);}
        }else if(type==RECEIPT&&accepted!=null){
            if(!commit(accepted)){reset("未能保存关系");update(false);}
        }
        return true;
    }
}
