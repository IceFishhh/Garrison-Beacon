package fan.beacon;

import android.net.*;
import android.net.wifi.aware.*;
import android.os.*;
import java.io.*;
import java.net.*;
import java.security.SecureRandom;
import java.util.*;

// All discovery and connectivity callbacks run on the main thread. Socket I/O never does.
final class WifiLinks implements Courier.Direct {
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Signal service;
    private final ConnectivityManager manager;
    private final Courier courier;
    private final SecureRandom random=new SecureRandom();
    private final List<Path> paths=new ArrayList<>();
    private PublishDiscoverySession publisher;
    private SubscribeDiscoverySession subscriber;
    private int sequence;

    WifiLinks(Signal service,Courier courier){
        this.service=service;
        manager=service.getSystemService(ConnectivityManager.class);
        this.courier=courier;
    }
    @Override public boolean preferred(){return Aware.prefer(service);}
    void start(PublishDiscoverySession pub,SubscribeDiscoverySession sub){
        publisher=pub;subscriber=sub;courier.wifi=this;
    }
    void stop(){
        courier.wifi=null;publisher=null;subscriber=null;
        for(Path p:new ArrayList<>(paths))p.end();
        courier.peers.removeWifi(null);
    }
    private Path find(byte[] token){
        for(Path p:paths)if(Arrays.equals(p.remote,token))return p;
        return null;
    }
    @Override public void dial(Peers.Seen peer,Courier.Chat chat){
        if(paths.size()>=4||subscriber==null||find(peer.token)!=null||
            courier.peers.wifi(peer.token,SystemClock.elapsedRealtime())!=peer){
            if(!courier.tryBluetooth(chat,"Wi-Fi 通道暂不可用"))chat.interrupt("Wi-Fi 通道暂不可用");
            return;
        }
        byte[] nonce=new byte[16];random.nextBytes(nonce);
        Path p=new Path(chat,(PeerHandle)peer.aware,peer.token,nonce);
        chat.cancelDial=p::end;
        p.offer(0);
    }
    void message(boolean published,PeerHandle handle,byte[] data){
        if(publisher==null||subscriber==null||!courier.ready())return;
        AwareFrame msg=AwareFrame.parse(data,courier.identity.id);
        if(msg==null)return;
        Peers.Seen peer=courier.peers.wifi(msg.from,SystemClock.elapsedRealtime());
        if(peer==null)return;
        Path old=find(msg.from);
        if(!published){
            if(msg.type==AwareFrame.READY&&old!=null&&old.chat!=null&&old.handle.equals(handle)
                &&Arrays.equals(old.nonce,msg.nonce)&&!old.requested)old.request();
            return;
        }
        if(msg.type!=AwareFrame.OFFER)return;
        if(old!=null){
            if(old.chat==null){
                if(old.link==null&&old.handle.equals(handle)&&Arrays.equals(old.nonce,msg.nonce))old.reply();
                return;
            }
            // Simultaneous dials keep the connection initiated by the smaller token.
            if(old.link!=null||Arrays.compareUnsigned(courier.identity.id,msg.from)<0)return;
            old.chat.finish("已合并双向连接");old.end();
        }
        Courier.Chat prior=courier.chat(peer);
        if(paths.size()>=4||prior!=null&&!prior.retryable())return;
        Path p=new Path(null,handle,msg.from,msg.nonce);
        p.request();
        if(p.requested&&!p.done)p.reply();
    }
    private final class Path extends ConnectivityManager.NetworkCallback {
        final Courier.Chat chat;
        final PeerHandle handle;
        final byte[] remote,nonce,own;
        final int port;
        boolean requested,working;
        volatile boolean done;
        volatile ServerSocket listener;
        volatile Socket tcp;
        Link link;
        Network net;
        Inet6Address address;
        LinkProperties properties;
        int peerPort;

        Path(Courier.Chat chat,PeerHandle handle,byte[] remote,byte[] nonce){
            this.chat=chat;this.handle=handle;this.remote=remote.clone();this.nonce=nonce;
            own=courier.identity.id.clone();port=49152+random.nextInt(16384);
            paths.add(this);
            main.postDelayed(()->{if(link==null)failed("Wi-Fi 建连超时");},30000);
        }
        void offer(int attempt){
            if(done||requested)return;
            send(subscriber,AwareFrame.OFFER);
            if(attempt<3)main.postDelayed(()->offer(attempt+1),2000);
            else main.postDelayed(()->{if(!requested)failed("Wi-Fi 未收到对方响应");},3000);
        }
        void reply(){send(publisher,AwareFrame.READY);}
        void send(DiscoverySession s,int type){
            try{s.sendMessage(handle,++sequence,AwareFrame.control(type,own,remote,nonce));}
            catch(RuntimeException e){failed("Wi-Fi 协商消息发送失败");}
        }
        void request(){
            try{
                // The rendezvous nonce is public. Authentication and payload privacy rely on TLS.
                WifiAwareNetworkSpecifier.Builder spec=new WifiAwareNetworkSpecifier.Builder(
                    chat==null?publisher:subscriber,handle)
                    .setPskPassphrase(Base64.getEncoder().encodeToString(nonce));
                if(chat==null)spec.setPort(port).setTransportProtocol(6);
                NetworkRequest request=new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI_AWARE)
                    .setNetworkSpecifier(spec.build()).build();
                manager.requestNetwork(request,this,main);
                requested=true;
            }catch(RuntimeException e){failed("系统未接受 Wi-Fi 连接请求");}
        }
        @Override public void onUnavailable(){failed("Wi-Fi 数据通道不可用");}
        @Override public void onLost(Network network){if(net==null||network.equals(net))failed("Wi-Fi 网络已断开");}
        @Override public void onLinkPropertiesChanged(Network network,LinkProperties props){
            if(done||working||net!=null&&!net.equals(network))return;
            net=network;properties=props;trySocket();
        }
        @Override public void onCapabilitiesChanged(Network network,NetworkCapabilities caps){
            if(done||working||net!=null&&!net.equals(network))return;
            if(!(caps.getTransportInfo() instanceof WifiAwareNetworkInfo))return;
            WifiAwareNetworkInfo info=(WifiAwareNetworkInfo)caps.getTransportInfo();
            net=network;address=info.getPeerIpv6Addr();peerPort=info.getPort();trySocket();
        }
        void trySocket(){
            if(address==null||!address.isLinkLocalAddress()||properties==null)return;
            if(chat!=null&&(peerPort<49152||peerPort>65535))return;
            working=true;
            Courier.IO.execute(()->{
                try{
                    NetworkInterface iface=NetworkInterface.getByName(properties.getInterfaceName());
                    if(iface==null)throw new IOException();
                    Inet6Address target=Inet6Address.getByAddress(null,address.getAddress(),iface);
                    if(chat==null)accept(iface,target);else dial(target);
                    tcp.setTcpNoDelay(true);
                    main.post(this::connected);
                }catch(Exception e){Courier.close(tcp);main.post(()->failed("Wi-Fi 本地连接失败"));}
                finally{Courier.close(listener);}
            });
        }
        void accept(NetworkInterface iface,Inet6Address target)throws IOException{
            for(LinkAddress local:properties.getLinkAddresses()){
                InetAddress ip=local.getAddress();
                if(!(ip instanceof Inet6Address)||!ip.isLinkLocalAddress())continue;
                InetAddress scoped=Inet6Address.getByAddress(null,ip.getAddress(),iface);
                listener=new ServerSocket();
                if(done)throw new IOException();
                // Listen only on this Aware interface, never on LAN or cellular addresses.
                listener.bind(new InetSocketAddress(scoped,port),1);
                listener.setSoTimeout(17000);
                tcp=listener.accept();
                if(done||!target.equals(tcp.getInetAddress()))throw new IOException();
                return;
            }
            throw new IOException();
        }
        void dial(Inet6Address target)throws Exception{
            for(int n=0;n<8&&!done;n++){
                tcp=net.getSocketFactory().createSocket();
                if(done)throw new IOException();
                try{tcp.connect(new InetSocketAddress(target,peerPort),2000);return;}
                catch(IOException e){Courier.close(tcp);Thread.sleep(350);}
            }
            throw new IOException();
        }
        void connected(){
            if(done){Courier.close(tcp);return;}
            if(!courier.ready()||!Arrays.equals(own,courier.identity.id)){end();return;}
            link=new Link(tcp,remote,()->main.post(this::end));
            courier.connectedWifi(link,chat);
        }
        void end(){failed("Wi-Fi 直连已停止");}
        void failed(String reason){
            if(done)return;
            if(chat==null&&link==null&&courier.ready())courier.event(reason);
            done=true;paths.remove(this);
            if(requested)try{manager.unregisterNetworkCallback(this);}catch(RuntimeException ignored){}
            Courier.close(listener);Courier.close(tcp);
            if(chat!=null&&link==null&&!chat.closed&&!courier.tryBluetooth(chat,reason))
                chat.interrupt(reason);
        }
    }
}
