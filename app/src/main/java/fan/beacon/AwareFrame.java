package fan.beacon;

import java.util.Arrays;

// No personal data or chat payloads on the discovery channel.
final class AwareFrame {
    static final int OFFER=1,READY=2;
    static byte[] beacon(byte[] token,boolean playing,boolean quiet,int tick){
        byte[] b=new byte[11];b[0]=2;
        b[1]=(byte)((playing?1:0)|(quiet?2:0));b[2]=(byte)tick;
        System.arraycopy(token,0,b,3,8);return b;
    }
    static boolean valid(byte[] b){
        return b!=null&&b.length==11&&b[0]==2&&(b[1]&0xfc)==0;
    }
    final int type;
    final byte[] from,nonce;
    private AwareFrame(byte[] b){
        type=b[1];from=Arrays.copyOfRange(b,2,10);nonce=Arrays.copyOfRange(b,18,34);
    }
    static byte[] control(int type,byte[] from,byte[] to,byte[] nonce){
        byte[] b=new byte[34];b[0]=2;b[1]=(byte)type;
        System.arraycopy(from,0,b,2,8);System.arraycopy(to,0,b,10,8);
        System.arraycopy(nonce,0,b,18,16);
        return b;
    }
    static AwareFrame parse(byte[] b,byte[] own){
        if(b==null||b.length!=34||b[0]!=2||(b[1]!=OFFER&&b[1]!=READY))return null;
        if(!Arrays.equals(own,Arrays.copyOfRange(b,10,18)))return null;
        AwareFrame frame=new AwareFrame(b);
        return Arrays.equals(frame.from,own)?null:frame;
    }
}
