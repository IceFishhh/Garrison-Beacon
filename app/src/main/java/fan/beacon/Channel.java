package fan.beacon;

import android.bluetooth.BluetoothSocket;
import android.security.keystore.*;
import java.io.*;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.security.*;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.util.*;
import javax.net.ssl.*;
import static javax.net.ssl.SSLEngineResult.HandshakeStatus.*;
import static javax.net.ssl.SSLEngineResult.Status.*;

final class Channel {
    static final class Identity extends X509ExtendedKeyManager {
        final PrivateKey key;
        final X509Certificate cert;
        final byte[] id;
        private static boolean cleaned;
        private static synchronized void clearOrphans() throws Exception {
            if(cleaned)return;
            KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
            for(String alias:Collections.list(store.aliases()))if(alias.matches("beacon-[0-9a-f-]{36}"))store.deleteEntry(alias);
            cleaned=true;
        }
        Identity() throws Exception {
            clearOrphans();
            String alias="beacon-"+UUID.randomUUID();
            KeyPairGenerator gen=KeyPairGenerator.getInstance("EC","AndroidKeyStore");
            gen.initialize(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
                .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
                // Conscrypt signs the TLS transcript digest it already computed.
                .setDigests(KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_NONE).build());
            key=gen.generateKeyPair().getPrivate();
            KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
            cert=(X509Certificate)store.getCertificate(alias);
            id=fingerprint(cert);
            name=alias;
        }
        private final String name;
        void destroy(){
            try{KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);store.deleteEntry(name);}
            catch(Exception ignored){}
        }
        public String[] getServerAliases(String k,Principal[] p){return new String[]{"beacon"};}
        public String[] getClientAliases(String k,Principal[] p){return new String[]{"beacon"};}
        public String chooseServerAlias(String k,Principal[] p,Socket s){return k.startsWith("EC")?"beacon":null;}
        public String chooseEngineServerAlias(String k,Principal[] p,SSLEngine e){return chooseServerAlias(k,p,null);}
        public String chooseClientAlias(String[] k,Principal[] p,Socket s){return "beacon";}
        public String chooseEngineClientAlias(String[] k,Principal[] p,SSLEngine e){return "beacon";}
        public PrivateKey getPrivateKey(String alias){return key;}
        public X509Certificate[] getCertificateChain(String alias){return new X509Certificate[]{cert};}
    }
    static byte[] fingerprint(X509Certificate cert) throws Exception {
        return Arrays.copyOf(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()),8);
    }
    private final SSLEngine engine;
    private final InputStream input;
    private final OutputStream output;
    private final ByteBuffer wire=ByteBuffer.allocate(36864),plain=ByteBuffer.allocate(36864),encoded=ByteBuffer.allocate(36864);
    final byte[] remote;
    final boolean contacts;
    interface PinCheck {boolean matches(byte[] id)throws Exception;}
    Channel(BluetoothSocket socket,Identity identity,boolean client,PinCheck pin) throws Exception {
        input=socket.getInputStream();output=socket.getOutputStream();
        X509TrustManager trust=new X509TrustManager(){
            public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
            private void check(X509Certificate[] chain) throws CertificateException {
                if(chain==null||chain.length!=1)throw new CertificateException();
                try{
                    byte[] id=fingerprint(chain[0]);
                    if(pin.matches(id))return;
                }catch(Exception ex){throw new CertificateException(ex);}
                throw new CertificateException("Unknown beacon");
            }
            public void checkClientTrusted(X509Certificate[] c,String a)throws CertificateException{check(c);}
            public void checkServerTrusted(X509Certificate[] c,String a)throws CertificateException{check(c);}
        };
        SSLContext tls=SSLContext.getInstance("TLS");
        tls.init(new KeyManager[]{identity},new TrustManager[]{trust},null);
        engine=tls.createSSLEngine();engine.setUseClientMode(client);
        engine.setEnabledProtocols(new String[]{"TLSv1.3"});
        if(!client)engine.setNeedClientAuth(true);
        SSLParameters params=engine.getSSLParameters();
        params.setApplicationProtocols(new String[]{"beacon-contacts-1"});
        engine.setSSLParameters(params);
        engine.beginHandshake();
        while(engine.getHandshakeStatus()!=NOT_HANDSHAKING){
            switch(engine.getHandshakeStatus()){
                case NEED_WRAP:wrap(ByteBuffer.allocate(0));break;
                case NEED_UNWRAP:unwrap();break;
                case NEED_TASK:Runnable r;while((r=engine.getDelegatedTask())!=null)r.run();break;
                default:throw new IOException("Handshake");
            }
        }
        contacts="beacon-contacts-1".equals(engine.getApplicationProtocol());
        remote=fingerprint((X509Certificate)engine.getSession().getPeerCertificates()[0]);
    }
    private synchronized void wrap(ByteBuffer buffer)throws IOException{
        encoded.clear();
        SSLEngineResult result=engine.wrap(buffer,encoded);
        if(result.getStatus()!=OK)throw new IOException("TLS write");
        int size=encoded.position();
        if(size==0)return;
        byte[] message=new byte[size+2];
        message[0]=(byte)(size>>8);message[1]=(byte)size;
        System.arraycopy(encoded.array(),0,message,2,size);
        output.write(message);output.flush();
    }
    private void unwrap()throws IOException{
        while(true){
            if(wire.position()==0)pull();
            wire.flip();
            SSLEngineResult result=engine.unwrap(wire,plain);
            wire.compact();
            if(result.getStatus()==OK)return;
            if(result.getStatus()!=BUFFER_UNDERFLOW||!wire.hasRemaining())throw new IOException("TLS read");
            pull();
        }
    }
    private void pull()throws IOException{
        DataInputStream in=new DataInputStream(input);
        int length=in.readUnsignedShort();
        if(length<1||length>wire.remaining())throw new IOException("Transport frame");
        in.readFully(wire.array(),wire.position(),length);
        wire.position(wire.position()+length);
    }
    void send(byte[] data)throws IOException{
        ByteBuffer packet=ByteBuffer.allocate(data.length+2);
        packet.putShort((short)data.length).put(data);packet.flip();
        while(packet.hasRemaining())wrap(packet);
    }
    byte[] read()throws IOException{
        while(plain.position()<2)unwrap();
        int n=plain.getShort(0)&65535;
        if(n<1||n>1100)throw new IOException("Length");
        while(plain.position()<n+2)unwrap();
        byte[] data=new byte[n];plain.flip();plain.getShort();plain.get(data);plain.compact();return data;
    }
}
