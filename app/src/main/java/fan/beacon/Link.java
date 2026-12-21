package fan.beacon;

import android.bluetooth.BluetoothSocket;
import java.io.*;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicBoolean;

final class Link implements Closeable {
    private final BluetoothSocket ble;
    private final Socket tcp;
    private final Runnable release;
    private final AtomicBoolean closed=new AtomicBoolean();
    final byte[] wifiPeer;

    Link(BluetoothSocket socket){ble=socket;tcp=null;release=null;wifiPeer=null;}
    Link(Socket socket,byte[] peer,Runnable done){
        ble=null;tcp=socket;wifiPeer=peer.clone();release=done;
    }
    void connect()throws IOException{if(ble!=null)ble.connect();}
    boolean isConnected(){
        return !closed.get()&&(ble!=null?ble.isConnected():tcp.isConnected()&&!tcp.isClosed());
    }
    InputStream getInputStream()throws IOException{return ble!=null?ble.getInputStream():tcp.getInputStream();}
    OutputStream getOutputStream()throws IOException{return ble!=null?ble.getOutputStream():tcp.getOutputStream();}
    @Override public void close()throws IOException{
        if(!closed.compareAndSet(false,true))return;
        try{if(ble!=null)ble.close();else tcp.close();}
        finally{if(release!=null)release.run();}
    }
}
