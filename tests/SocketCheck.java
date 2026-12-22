package fan.beacon;

import android.app.Instrumentation;
import android.bluetooth.*;
import android.os.*;
import java.net.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;

// Standalone test APK only. Exercise the same Link, Channel and Courier used after NDP setup.
public final class SocketCheck extends Instrumentation {
    private Courier a,b;
    private Courier.Chat outgoing;
    private int invites;
    private final AtomicInteger released=new AtomicInteger();
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private void await(String name,BooleanSupplier condition)throws Exception{
        AtomicBoolean ok=new AtomicBoolean();
        for(int i=0;i<150;i++){
            runOnMainSync(()->ok.set(condition.getAsBoolean()));
            if(ok.get())return;
            Thread.sleep(75);
        }
        throw new Exception(name);
    }
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{
            BluetoothAdapter adapter=getTargetContext().getSystemService(BluetoothManager.class).getAdapter();
            runOnMainSync(()->{
                Book book=Book.get(getTargetContext());book.setQuiet(true);
                a=new Courier(new Peers(),()->{},book,()->{});
                b=new Courier(new Peers(),()->{},book,()->invites++);
                a.start(adapter,SystemClock.elapsedRealtime());
                b.start(adapter,SystemClock.elapsedRealtime());
            });
            await("identities",()->a.ready()&&b.ready());
            try(ServerSocket listener=new ServerSocket(0,1,InetAddress.getByName("::1"));
                Socket client=new Socket(listener.getInetAddress(),listener.getLocalPort());
                Socket server=listener.accept()){
                runOnMainSync(()->{
                    long now=SystemClock.elapsedRealtime();
                    a.peers.receiveWifi(b.identity.id,a.identity.id,"b",now,false,true);
                    b.peers.receiveWifi(a.identity.id,b.identity.id,"a",now,false,true);
                    outgoing=a.new Chat(a.peers.snapshot().get(0),Courier.DIAL);
                    a.chats.add(outgoing);
                    b.connectedWifi(new Link(server,a.identity.id,released::incrementAndGet),null);
                    a.connectedWifi(new Link(client,b.identity.id,released::incrementAndGet),outgoing);
                });
                await("approval required",()->b.requests()==1&&outgoing.awaiting()&&!outgoing.open());
                runOnMainSync(()->b.chats.get(0).respond(true));
                await("approved TLS session",()->outgoing.stats.connectMs>=0&&outgoing.open()&&outgoing.viaWifi()&&b.chats.get(0).viaWifi());
                runOnMainSync(()->outgoing.send(7,null));
                await("phrase receipt",()->outgoing.stats.ackMs>=0&&outgoing.pending==null&&"已送达".equals(outgoing.log.get(0).delivery)
                    &&"我开房间".equals(b.chats.get(0).log.get(0).text));
                String raw="[abc123456789xy]测试员邀请你加入卫戍协议:规程【终极模拟】";
                runOnMainSync(()->b.chats.get(0).send(0,Invite.parse(raw)));
                await("return invite",()->a.chats.get(0).log.size()==2&&b.chats.get(0).pending==null
                    &&raw.equals(outgoing.log.get(1).invite.raw)&&invites==0);
                runOnMainSync(()->outgoing.send(0,Invite.parse(raw)));
                await("invite receipt",()->invites==1&&outgoing.pending==null&&"已送达".equals(outgoing.log.get(2).delivery));
                // A write after the link has been cut must not be sent when reconnecting.
                runOnMainSync(()->{
                    Courier.close(outgoing.socket);
                    outgoing.send(0,Invite.parse(raw));
                });
                await("close both links",()->released.get()==2&&outgoing.closed&&b.chats.get(0).closed);
            }
            await("interruption recorded",()->outgoing.interrupted&&b.chats.get(0).interrupted
                &&(a.history().contains("通讯已中断")||a.history().contains("发送失败"))&&!a.history().contains("测试员"));
            await("unconfirmed item",()->outgoing.log.size()==4&&"未确认送达".equals(outgoing.log.get(3).delivery));
            Courier.Chat previous=outgoing;
            try(ServerSocket listener=new ServerSocket(0,1,InetAddress.getByName("::1"));
                Socket client=new Socket(listener.getInetAddress(),listener.getLocalPort());
                Socket server=listener.accept()){
                runOnMainSync(()->{
                    // Supply a new local stream in place of the hardware network request.
                    a.wifi=new Courier.Direct(){
                        public boolean preferred(){return true;}
                        public void dial(Peers.Seen peer,Courier.Chat chat){
                            b.connectedWifi(new Link(server,a.identity.id,released::incrementAndGet),null);
                            a.connectedWifi(new Link(client,b.identity.id,released::incrementAndGet),chat);
                        }
                    };
                    outgoing=a.reconnect(previous);
                });
                await("reapproval required",()->outgoing!=null&&outgoing!=previous&&b.requests()==1
                    &&outgoing.awaiting()&&!outgoing.open());
                runOnMainSync(()->b.chats.get(0).respond(true));
                await("reconnected",()->outgoing.open()&&outgoing.stats.connectMs>=0);
                runOnMainSync(()->outgoing.send(2,null));
                await("fresh receipt without replay",()->outgoing.pending==null&&outgoing.log.size()==5
                    &&"已送达".equals(outgoing.log.get(4).delivery)&&invites==1
                    &&b.chats.get(0).log.size()==4&&"感谢！".equals(b.chats.get(0).log.get(3).text));
                runOnMainSync(()->Courier.close(outgoing.socket));
                await("reconnected links freed",()->released.get()==4&&outgoing.interrupted&&b.chats.get(0).closed);
            }
            runOnMainSync(()->{a.peers.clear();a.clearHistory();});
            await("expired token blocked",()->a.reconnect(outgoing)==null&&a.history().equals("尚无通讯记录"));
            result.putString("check","PASS timings / disconnect / reconnect / reapproval / no replay / expired token / IPv6 TCP / TLS / approval / phrase / two-way invitations / receipts / cleanup");code=-1;
        }catch(Throwable e){result.putString("error",android.util.Log.getStackTraceString(e));}
        finally{
            runOnMainSync(()->{if(a!=null)a.stop();if(b!=null)b.stop();});
            finish(code,result);
        }
    }
}
