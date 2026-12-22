package fan.beacon;

import android.bluetooth.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class Courier {
    static final int ASK=1,YES=2,NO=3,END=4,SAY=5,INVITE=6,ACK=7;
    static final String DIAL="正在连接",OUT="等待对方同意",IN="请求通讯",OPEN="临时通讯";
    static final String CHECK="请核对信标",VERIFY="正在核对";
    private final Runnable rescan;
    static final ExecutorService IO=Executors.newCachedThreadPool();
    final Handler main=new Handler(Looper.getMainLooper());
    final Peers peers;
    final Book book;
    final ArrayList<Chat> chats=new ArrayList<>();
    interface Direct {
        boolean preferred();
        void dial(Peers.Seen peer,Chat chat);
    }
    Direct wifi;
    private final Set<Link> sockets=ConcurrentHashMap.newKeySet();
    Channel.Identity identity;
    private BluetoothServerSocket server;
    private int generation;
    private long issued,retryAfter;
    private final ArrayDeque<String> events=new ArrayDeque<>();
    void event(String text){
        if(events.size()>=5)events.removeLast();
        String at=new java.text.SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new java.util.Date());
        events.addFirst(at+"   "+text);
    }
    String history(){return events.isEmpty()?"尚无通讯记录":String.join("\n",events);}
    void clearHistory(){events.clear();}
    private void unavailable(String reason){
        failed=true;starting=false;retryAfter=SystemClock.elapsedRealtime()+15000;
        issue=reason+"，15 秒后自动重试";event(issue);changes++;
    }
    private boolean starting,failed;
    int changes;
    String issue="";
    private final Runnable onInvite;
    Courier(Peers p,Runnable boost,Book store,Runnable onInvite){this.onInvite=onInvite;book=store;peers=p;rescan=boost;}
    static void close(Closeable item){if(item!=null)try{item.close();}catch(Exception ignored){}}
    boolean ready(){return server!=null&&identity!=null;}
    int port(){return server.getPsm();}
    boolean start(BluetoothAdapter adapter,long now){
        if(ready()&&now-issued>=600000)rotate();
        if(ready())return true;
        if(failed){
            if(now<retryAfter)return true;
            failed=false;issue="正在恢复通讯通道";changes++;
        }
        if(starting)return false;
        int epoch=generation;starting=true;
        IO.execute(()->{
            Channel.Identity own=null;
            BluetoothServerSocket socket=null;
            try{
                own=new Channel.Identity();
                socket=adapter.listenUsingInsecureL2capChannel();
                if(socket.getPsm()<=0||socket.getPsm()>255)throw new IOException();
                final BluetoothServerSocket srv=socket;final Channel.Identity key=own;
                main.post(()->{
                    if(epoch!=generation){close(srv);IO.execute(key::destroy);return;}
                    if(!issue.isEmpty())event("本机通讯通道已恢复");
                    issue="";identity=key;server=srv;starting=false;issued=SystemClock.elapsedRealtime();changes++;
                    IO.execute(()->listen(srv,epoch));
                });
            }catch(Exception ex){
                close(socket);if(own!=null)own.destroy();
                main.post(()->{if(epoch==generation)unavailable("本机通讯通道不可用");});
            }
        });
        return false;
    }
    private void listen(BluetoothServerSocket srv,int epoch){
        try{while(true){
            BluetoothSocket socket=srv.accept();
            main.post(()->{
                if(generation!=epoch||sockets.size()>=12){close(socket);return;}
                connect(new Link(socket),null);
            });
        }}catch(Exception ex){main.post(()->{
            if(generation==epoch){rotate();unavailable("本机通讯通道中断");}
        });}
    }
    private void rotate(){
        generation++;starting=false;
        close(server);server=null;
        if(identity!=null)IO.execute(identity::destroy);
        identity=null;changes++;
    }
    void stop(){
        clearHistory();
        if(!ready()&&!starting&&!failed&&chats.isEmpty()&&sockets.isEmpty())return;
        rotate();failed=false;issue="";
        for(Chat chat:chats){chat.finish("发现已停止");chat.log.clear();}
        chats.clear();clearHistory();
        for(Link socket:sockets)close(socket);
        sockets.clear();
    }
    Chat chat(Peers.Seen p){
        for(Chat c:chats)if(Arrays.equals(p.token,c.peer.token))return c;
        return null;
    }
    int requests(){int n=0;for(Chat c:chats)if(c.request())n++;return n;}
    int unread(){int n=0;for(Chat c:chats)if(c.unread)n++;return n;}
    boolean canAsk(Peers.Seen p){
        Chat existing=chat(p);
        return ready()&&p.reachable()&&peers.snapshot().contains(p)&&(existing==null||existing.retryable());
    }
    boolean needsRequest(Peers.Seen peer){return peer.quiet&&canAsk(peer);}
    void policyChanged(){
        boolean quiet=book.quiet();
        for(Chat c:chats){
            if(c.closed)continue;
            if(quiet&&!c.request()&&!VERIFY.equals(c.state)){
                if(c.open())c.end(END,"已开启免打扰");
                else c.finish("已开启免打扰");
            }
            if(!quiet&&IN.equals(c.state))c.respond(true);
        }
        changes++;
    }
    Chat ask(Peers.Seen p){
        Chat old=chat(p);
        if(!canAsk(p)||sockets.size()>=12)return old;
        if(old!=null)chats.remove(old);
        Chat chat=new Chat(p,DIAL);
        if(old!=null&&old.interrupted)chat.log.addAll(old.log);
        chats.add(0,chat);changes++;
        try{
            chat.code=Peers.display(identity.id);
            if(wifi!=null&&p.useWifi(wifi.preferred()))tryWifi(chat,"");
            else if(!tryBluetooth(chat,""))tryWifi(chat,"蓝牙未就绪");
        }catch(Exception e){chat.finish("无法连接");}
        trim();return chat;
    }
    Chat reconnect(Chat previous){
        if(previous.interrupted&&previous.closed){
            Chat replacement=chat(previous.peer);
            if(replacement!=null&&replacement!=previous&&!replacement.closed)return replacement;
        }
        if(!previous.interrupted||!previous.retryable()||!chats.contains(previous))return null;
        long now=SystemClock.elapsedRealtime();
        Peers.Seen p=peers.find(previous.peer.token,now);
        if(p==null)p=peers.wifi(previous.peer.token,now);
        if(p==null||!canAsk(p))return null;
        Chat next=ask(p);
        return next==previous?null:next;
    }
    private void tryWifi(Chat chat,String reason){
        if(chat.closed||!DIAL.equals(chat.state))return;
        Peers.Seen p=peers.wifi(chat.peer.token,SystemClock.elapsedRealtime());
        if(!ready()||wifi==null||p==null||!chat.stats.attempt(true)){
            chat.interrupt(reason.isEmpty()?"Wi-Fi 信号已失效":reason);return;
        }
        if(!reason.isEmpty())chat.fallback(reason+"，改用 Wi-Fi");
        chat.peer=p;chat.socket=null;
        wifi.dial(p,chat);
    }
    boolean tryBluetooth(Chat chat,String reason){
        Peers.Seen p=chat.peer;
        if(chat.closed||!ready()||!DIAL.equals(chat.state)||p.port<=0
            ||peers.find(p.token,SystemClock.elapsedRealtime())!=p||!chat.stats.attempt(false))return false;
        try{
            Link socket=new Link(((BluetoothDevice)p.source).createInsecureL2capChannel(p.port));
            if(!reason.isEmpty())chat.fallback(reason+"，改用蓝牙");
            chat.cancelDial=null;chat.socket=socket;changes++;connect(socket,chat);
            return true;
        }catch(Exception e){return false;}
    }
    private void trim(){
        for(int i=chats.size()-1;i>=0&&chats.size()>32;i--)if(chats.get(i).closed)chats.remove(i);
    }
    // Only the TLS worker waits. Resolve the presented client certificate against
    // live observations on the main thread, never a stale snapshot from accept().
    private final class Incoming implements Channel.PinCheck {
        final Link socket;
        final Channel.Identity own;
        Peers.Seen observed;
        Chat check;
        Incoming(Link s,Channel.Identity id){socket=s;own=id;}
        public boolean matches(byte[] token)throws Exception{
            if(Arrays.equals(token,own.id))return false;
            long start=SystemClock.elapsedRealtime();
            CompletableFuture<Boolean> result=new CompletableFuture<>();
            main.post(new Runnable(){
                boolean boosted;
                public void run(){
                    if(result.isDone())return;
                    long now=SystemClock.elapsedRealtime();
                    if(identity!=own||!sockets.contains(socket)||!socket.isConnected()||
                        now-start>=55000||(check!=null&&check.closed)){
                        result.complete(false);return;
                    }
                    if(socket.wifiPeer!=null){
                        if(Arrays.equals(socket.wifiPeer,token))observed=peers.wifi(token,now);
                        result.complete(observed!=null);return;
                    }
                    Peers.Seen found=peers.find(token,now);
                    if(found!=null||(check!=null&&check.confirmed)){
                        observed=found!=null?found:check.peer;
                        if(check!=null){check.state=VERIFY;check.unread=false;changes++;}
                        result.complete(true);return;
                    }
                    if(!boosted){boosted=true;rescan.run();}
                    if(check==null&&now-start>=3500){
                        Peers.Seen guest=peers.pending(token);
                        Chat old=chat(guest);
                        if(old!=null&&!old.retryable()){result.complete(false);return;}
                        int waiting=0;
                        for(Chat c:chats)if(CHECK.equals(c.state))waiting++;
                        if(waiting>=3){result.complete(false);return;}
                        if(old!=null)chats.remove(old);
                        check=new Chat(guest,CHECK);check.socket=socket;
                        check.code=Peers.display(token);check.unread=true;
                        chats.add(0,check);trim();changes++;
                    }
                    main.postDelayed(this,200);
                }
            });
            try{return result.get(56,TimeUnit.SECONDS);}
            finally{result.complete(false);}
        }
        void cleanup(){
            if(check!=null&&!check.closed&&(CHECK.equals(check.state)||VERIFY.equals(check.state)))
                check.finish("核对未完成");
        }
    }
    void connectedWifi(Link link,Chat outgoing){
        if(!ready()||sockets.size()>=12||(outgoing!=null&&outgoing.closed)){
            close(link);if(outgoing!=null)outgoing.finish("Wi-Fi 通讯已取消");return;
        }
        if(outgoing!=null){outgoing.cancelDial=null;outgoing.socket=link;}
        connect(link,outgoing);
    }
    private void connect(Link socket,Chat outgoing){
        sockets.add(socket);
        Channel.Identity own=identity;
        long started=SystemClock.elapsedRealtime();
        AtomicBoolean pending=new AtomicBoolean(true);
        AtomicBoolean dialing=new AtomicBoolean(outgoing!=null&&socket.wifiPeer==null);
        if(dialing.get())main.postDelayed(()->{
            if(dialing.compareAndSet(true,false))close(socket);
        },12000);
        main.postDelayed(()->{if(pending.getAndSet(false))close(socket);},65000);
        IO.execute(()->{
            Chat thread=outgoing;
            Incoming incoming=outgoing==null?new Incoming(socket,own):null;
            String stage="连接失败";
            try{
                if(thread!=null){
                    socket.connect();
                    if(socket.wifiPeer==null&&!dialing.compareAndSet(true,false))throw new IOException();
                }
                stage="核对未完成，请重新扫描";
                Channel.PinCheck pin=incoming!=null?incoming:id->java.security.MessageDigest.isEqual(outgoing.peer.token,id);
                Channel tls=new Channel(socket,own,thread!=null,pin);
                if(thread==null){
                    byte[] request=tls.read();
                    if(request.length!=1||request[0]!=ASK)throw new IOException();
                    FutureTask<Chat> receive=new FutureTask<>(()->accept(socket,tls,incoming));
                    main.post(receive);thread=receive.get(4,TimeUnit.SECONDS);
                    if(thread==null)return;
                }else{
                    Chat c=thread;
                    long connectedAt=SystemClock.elapsedRealtime();
                    tls.send(new byte[]{ASK});
                    main.post(()->{if(!c.closed&&c.socket==socket){
                        c.stats.connected(connectedAt);
                        event(c.route()+" · 建连 "+ConnectionStats.duration(c.stats.connectMs));
                        c.channel=tls;c.state=OUT;changes++;c.deadline();
                        c.later(()->{if(OUT.equals(c.state)){c.waiting=true;changes++;}},1600);}});
                }
                if(!pending.getAndSet(false))throw new IOException();
                Chat c=thread;stage="通讯已中断";
                while(true){
                    byte[] data=tls.read();
                    FutureTask<Boolean> apply=new FutureTask<>(()->c.receive(data));
                    main.post(apply);
                    if(!apply.get(5,TimeUnit.SECONDS))break;
                }
            }catch(Exception e){
                final Chat c=thread;final String reason=stage;
                if(c!=null)main.post(()->{
                    if(c.closed||c.socket!=socket)return;
                    if("连接失败".equals(reason)&&socket.wifiPeer==null&&outgoing!=null&&identity==own){
                        tryWifi(c,SystemClock.elapsedRealtime()-started>=12000?"蓝牙连接超时":"蓝牙连接失败");
                    }else c.interrupt(OUT.equals(c.state)?"连接未完成，请重新扫描":reason);
                });
            }finally{
                dialing.set(false);pending.set(false);sockets.remove(socket);close(socket);
                if(incoming!=null)main.post(incoming::cleanup);
            }
        });
    }
    private Chat accept(Link socket,Channel tls,Incoming incoming){
        Channel.Identity own=incoming.own;
        if(identity!=own||!sockets.contains(socket))return null;
        Peers.Seen peer=incoming.observed;
        if(peer!=null&&Arrays.equals(tls.remote,peer.token)){
            if(incoming.check!=null){
                Chat c=incoming.check;
                if(c.closed||!VERIFY.equals(c.state))return null;
                c.peer=peer;return incomingChat(c,tls);
            }
            Chat old=chat(peer);
            if(old!=null){
                if(!old.closed){
                    if(!(DIAL.equals(old.state)||OUT.equals(old.state))||java.nio.ByteBuffer.wrap(own.id).compareTo(java.nio.ByteBuffer.wrap(peer.token))<0)return null;
                    old.finish("已合并双向连接");
                }
                if(old.rejected&&SystemClock.elapsedRealtime()-old.ended<60000)return null;
                chats.remove(old);
            }
            Chat c=new Chat(peer,IN);c.socket=socket;
            if(old!=null&&old.interrupted)c.log.addAll(old.log);
            chats.add(0,c);trim();return incomingChat(c,tls);
        }
        return null;
    }
    // Both discovery paths arrive here after checking the peer identity.
    // Only the local preference may authorize a new incoming conversation.
    private Chat incomingChat(Chat c,Channel tls){
        c.channel=tls;c.state=IN;
        event(c.route()+" · 已核对来访信标");
        if(book.quiet()){c.unread=true;c.deadline();changes++;}
        else c.respond(true);
        return c;
    }
    static final class Item {
        final String text;final Invite invite;final boolean mine;
        String delivery;boolean viewed;
        boolean delivered(){return mine&&"已送达".equals(delivery);}
        Item(String t,Invite x,boolean m){text=t;invite=x;mine=m;delivery=m?"发送中":"已收到";}
    }
    final class Chat {
        Peers.Seen peer;
        final ConnectionStats stats=new ConnectionStats(SystemClock.elapsedRealtime());
        boolean interrupted;
        String route(){return viaWifi()?"Wi-Fi":"蓝牙";}
        void fallback(String why){stats.fallback=why;event(why);changes++;}
        void interrupt(String reason){
            if(closed)return;
            if(request()||VERIFY.equals(state)){finish("申请已中断");return;}
            if(!open()&&!DIAL.equals(state)&&!OUT.equals(state)){finish(state);return;}
            interrupted=true;event(route()+" · "+reason);finish(reason);
        }
        String code="";
        boolean confirmed,waiting;
        boolean awaiting(){return OUT.equals(state)&&(waiting||peer.quiet);}
        String status(){return OUT.equals(state)&&!awaiting()?DIAL:state;}
        String cancelLabel(){return awaiting()?"撤回申请":"取消连接";}
        final Bond bond=new Bond(this,book);
        final List<Item> log=new ArrayList<>();
        String state;
        Link socket;
        Runnable cancelDial;
        boolean viaWifi(){return cancelDial!=null||socket!=null&&socket.wifiPeer!=null;}
        Channel channel;
        boolean closed,unread,rejected;
        long ended;
        Item pending;
        int sequence;
        private final ArrayDeque<byte[]> queue=new ArrayDeque<>();
        private boolean writing;
        Chat(Peers.Seen p,String value){peer=p;state=value;}
        void changed(boolean notify){if(notify)unread=true;changes++;}
        void later(Runnable r,int delay){main.postDelayed(r,delay);}
        String name(){return bond.card!=null?bond.card.name():String.format(Locale.ROOT,"匿名博士 %02d",peer.number);}
        boolean request(){return IN.equals(state)||CHECK.equals(state);}
        boolean showCode(){return !viaWifi()&&(DIAL.equals(state)||OUT.equals(state));}
        void confirm(boolean same){
            if(!CHECK.equals(state)||closed)return;
            if(!same){rejected=true;finish("已拒绝核对");return;}
            confirmed=true;state=VERIFY;unread=false;changes++;
        }
        boolean retryable(){return closed&&(!rejected||SystemClock.elapsedRealtime()-ended>60000);}
        boolean open(){return OPEN.equals(state)&&!closed;}
        void deadline(){main.postDelayed(()->{if(!closed&&!open()){if(awaiting()||request())finish("申请已超时");else interrupt("连接超时");}},90000);}
        void finish(String result){
            if(closed)return;
            bond.reset("");closed=true;state=result;ended=SystemClock.elapsedRealtime();unread=false;changes++;
            if(pending!=null)pending.delivery="未确认送达";
            if(cancelDial!=null){cancelDial.run();cancelDial=null;}
            pending=null;close(socket);queue.clear();
        }
        void respond(boolean yes){
            if(!IN.equals(state)||closed)return;
            unread=false;
            if(yes){state=OPEN;write(new byte[]{YES});bond.start();changes++;}
            else {rejected=true;end(NO,"已拒绝");}
        }
        void end(int code,String result){
            if(closed)return;
            if(channel==null){finish(result);return;}
            state=result;unread=false;changes++;
            write(new byte[]{(byte)code});
            main.postDelayed(()->finish(result),900);
        }
        void leave(){end(END,open()?"已结束":"已撤回");}
        void write(byte[] data){
            if(closed||channel==null)return;
            if(queue.size()>=16){finish("通讯繁忙");return;}
            queue.add(data);pump();
        }
        void pump(){
            if(writing||queue.isEmpty()||closed)return;
            byte[] value=queue.removeFirst();writing=true;
            IO.execute(()->{
                try{
                    channel.send(value);
                    main.post(()->{writing=false;if(value[0]==NO||value[0]==END)finish(state);else pump();});
                }catch(Exception e){main.post(()->interrupt("发送失败"));}
            });
        }
        void append(Item item){
            if(log.size()>=50)log.remove(0);
            log.add(item);changes++;
        }
        boolean send(int phrase,Invite invite){
            if(!open()||pending!=null)return false;
            String text=invite==null?Phrases.line(phrase):"同盟邀请";
            if(text==null)return false;
            byte[] body=invite==null?new byte[]{(byte)phrase}:invite.raw.getBytes(StandardCharsets.UTF_8);
            byte[] data=new byte[2+body.length];data[0]=(byte)(invite==null?SAY:INVITE);
            data[1]=(byte)++sequence;System.arraycopy(body,0,data,2,body.length);
            Item item=new Item(text,invite,true);pending=item;stats.sent(SystemClock.elapsedRealtime());append(item);write(data);
            main.postDelayed(()->{if(pending==item&&!closed)interrupt("对方未确认接收");},12000);
            return true;
        }
        boolean receive(byte[] data){
            if(closed)return false;
            int type=data[0]&255;
            if(type==END&&data.length==1){finish(open()?"对方已结束":"对方已撤回");return false;}
            if(OUT.equals(state)&&data.length==1){
                if(type==NO){rejected=true;finish("对方已拒绝");return false;}
                if(type==YES){unread=awaiting();state=OPEN;bond.start();changes++;return true;}
            }
            if(open()&&type>=Bond.HELLO&&type<=Bond.RECEIPT&&bond.read(data))return true;
            if(open()&&data.length>=2){
                if(type==ACK&&data.length==2&&pending!=null&&data[1]==(byte)sequence){
                    stats.received(SystemClock.elapsedRealtime());
                    pending.delivery="已送达";pending=null;changes++;return true;
                }
                String text=null;Invite invite=null;
                if(type==SAY&&data.length==3)text=Phrases.line(data[2]&255);
                if(type==INVITE&&data.length>2){
                    invite=Invite.parse(new String(data,2,data.length-2,StandardCharsets.UTF_8));
                    if(invite!=null)text="同盟邀请";
                }
                if(text!=null){
                    append(new Item(text,invite,false));unread=true;write(new byte[]{ACK,data[1]});
                    if(invite!=null)onInvite.run();
                    return true;
                }
            }
            finish("无效通讯内容");return false;
        }
    }
}
