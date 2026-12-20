package fan.beacon;

import java.security.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

// Reconnect only after an approved TLS session. Each side sends a fresh
// challenge. Use the platform MAC and fixed-size, shuffled, padded replies.
final class Recognition {
    private static final SecureRandom random=new SecureRandom();
    static byte[] fresh(int n){byte[] out=new byte[n];random.nextBytes(out);return out;}
    private static byte[] tag(byte[] key,byte[] sender,byte[] receiver)throws GeneralSecurityException{
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key,"HmacSHA256"));mac.update(sender);
        return mac.doFinal(receiver);
    }
    static byte[] reply(List<byte[]> keys,byte[] local,byte[] remote,int limit)throws GeneralSecurityException{
        ArrayList<byte[]> shuffled=new ArrayList<>(keys);Collections.shuffle(shuffled,random);
        byte[] result=fresh(32*limit);
        for(int i=0;i<shuffled.size();i++)
            System.arraycopy(tag(shuffled.get(i),local,remote),0,result,32*i,32);
        return result;
    }
    static int match(List<byte[]> keys,byte[] local,byte[] remote,byte[] reply)throws GeneralSecurityException{
        byte[] block=new byte[32];
        for(int i=0;i<keys.size();i++){
            byte[] wanted=tag(keys.get(i),remote,local);
            for(int offset=0;offset+32<=reply.length;offset+=32){
                System.arraycopy(reply,offset,block,0,32);
                if(MessageDigest.isEqual(wanted,block))return i;
            }
        }
        return -1;
    }
}
