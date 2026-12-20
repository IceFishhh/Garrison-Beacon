package fan.beacon;

import android.bluetooth.*;
import android.bluetooth.le.*;
import android.os.*;
import java.security.SecureRandom;
import java.util.*;

final class Radio {
    private static final ParcelUuid UUID=ParcelUuid.fromString("b0d24bff-c1a0-41f6-b9a8-26c56557e691");
    private final BluetoothAdapter adapter;
    final Peers peers=new Peers();
    final Courier courier;
    private BluetoothLeScanner scanner;
    private BluetoothLeAdvertiser advertiser;
    private ScanCallback scan;
    private AdvertiseCallback ad;
    private byte[] packet;
    private long issued;
    private boolean broadcasting;
    private final SecureRandom random=new SecureRandom();
    String error="";
    private long retryAt;
    Radio(BluetoothManager manager,Book book) { courier=new Courier(peers,this::boost,book);adapter=manager==null?null:manager.getAdapter(); }
    private final ArrayDeque<Long> starts=new ArrayDeque<>();
    private long boostUntil,nextScan,startedAt,lastResult;
    private boolean game,wide,fast;
    private String scanError="";
    boolean active(){return broadcasting && scan!=null;}
    boolean enabled(){return packet!=null;}
    String diagnostic(){
        String tx=broadcasting?"广播中":"广播未就绪";
        String rx=scan==null?status():peers.count()>0?"已收到信标":"暂无信标";
        return tx+" / "+rx;
    }
    String status(){
        if(!error.isEmpty())return error;
        if(!scanError.isEmpty())return scanError;
        if(scan==null)return "等待扫描";
        return fast?"快速搜寻":"正在扫描";
    }
    void boost(){
        if(packet==null)return;
        long now=SystemClock.elapsedRealtime();
        if(now>=boostUntil)boostUntil=now+12000;
        updateScan(now);
    }
    private void stopScan(){
        ScanCallback old=scan;scan=null;
        try{if(old!=null)scanner.stopScan(old);}catch(RuntimeException ignored){}
    }
    private void scanFailure(int code){
        stopScan();scanError="扫描失败 "+code+" · 将重试";
        nextScan=SystemClock.elapsedRealtime()+(code==6?32000:12000);
    }
    private void updateScan(long now){
        if(now<nextScan)return;
        boolean burst=now<boostUntil;
        // In game, filter service data locally to avoid relying on controller filtering.
        boolean local=game||burst;
        boolean stalled=game&&now-Math.max(startedAt,lastResult)>60000;
        if(scan!=null&&wide==local&&fast==burst&&!stalled)return;
        while(!starts.isEmpty()&&now-starts.peekFirst()>=31000)starts.removeFirst();
        if(starts.size()>=4){
            if(scan==null)scanError="扫描稍后重试";
            return;
        }
        stopScan();starts.addLast(now);startedAt=now;wide=local;fast=burst;scanError="";
        try{
            scanner=adapter.getBluetoothLeScanner();
            if(scanner==null){scanFailure(0);return;}
            scan=new ScanCallback(){
                @Override public void onScanResult(int type,ScanResult result){consume(result);}
                @Override public void onBatchScanResults(List<ScanResult> batch){
                    if(batch!=null)for(ScanResult result:batch)consume(result);
                }
                void consume(ScanResult result){
                    if(scan!=this||packet==null||result==null)return;
                    ScanRecord record=result.getScanRecord();
                    if(record==null)return;
                    byte[] data=record.getServiceData(UUID);
                    if(data==null)return;
                    long t=SystemClock.elapsedRealtime(),at=result.getTimestampNanos()/1000000;
                    if(at<=0||at>t)at=t;
                    if(t-at>=Peers.TTL)return;
                    peers.receive(data,packet,at,result.getDevice());
                    lastResult=Math.max(lastResult,at);
                }
                @Override public void onScanFailed(int code){if(scan==this)scanFailure(code);}
            };
            ScanFilter filter=new ScanFilter.Builder().setServiceData(UUID,new byte[]{0x10},new byte[]{(byte)0xfe}).build();
            scanner.startScan(local?Collections.emptyList():Collections.singletonList(filter),
                new ScanSettings.Builder().setReportDelay(0).setScanMode(burst?
                    ScanSettings.SCAN_MODE_LOW_LATENCY:ScanSettings.SCAN_MODE_BALANCED).build(),scan);
        }catch(RuntimeException ex){scanFailure(0);}
    }
    void run(boolean on,boolean playing,long now) {
        peers.expire(now);
        if(!on){stop();error="";retryAt=0;return;}
        if(!error.isEmpty()){
            if(now<retryAt)return;
            error="";
        }
        try {
            if(adapter==null || !adapter.isEnabled()){fail("请开启蓝牙后再试");return;}
            if(!courier.start(adapter,now))return;
            if(packet==null||(playing&&!game))boostUntil=now+12000;
            game=playing;
            updateScan(now);
            if(advertiser==null)advertiser=adapter.getBluetoothLeAdvertiser();
            if(advertiser==null){fail("本机无法广播");return;}
            byte flags=(byte)(playing?0x11:0x10);
            if(ad!=null&&packet[0]==flags){
                if(courier.ready()&&packet.length==10&&(packet[1]&255)==courier.port()
                    &&Arrays.equals(Arrays.copyOfRange(packet,2,10),courier.identity.id))return;
                if(!courier.ready()&&packet.length==8&&now-issued<600000)return;
            }
            if(ad!=null){AdvertiseCallback old=ad;ad=null;advertiser.stopAdvertising(old);}
            broadcasting=false;
            if(courier.ready()){
                packet=new byte[10];packet[1]=(byte)courier.port();
                System.arraycopy(courier.identity.id,0,packet,2,8);issued=now;
            }else if(packet==null||packet.length==10||now-issued>=600000){
                packet=new byte[8];random.nextBytes(packet);issued=now;
            }
            packet[0]=flags;
            ad=new AdvertiseCallback(){
                @Override public void onStartSuccess(AdvertiseSettings settings){if(ad==this)broadcasting=true;}
                @Override public void onStartFailure(int code){if(ad==this)fail("广播失败 · "+code);}
            };
            advertiser.startAdvertising(new AdvertiseSettings.Builder()
                .setConnectable(courier.ready()).setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM).build(),
                new AdvertiseData.Builder().addServiceData(UUID,packet.clone()).build(),ad);
        } catch(RuntimeException e){fail("蓝牙不可用，请检查权限并重试");}
    }
    private void fail(String message){error=message;retryAt=SystemClock.elapsedRealtime()+15000;stop();}
    void stop(){
        stopScan();game=false;boostUntil=lastResult=nextScan=0;scanError="";
        AdvertiseCallback a=ad;ad=null;
        try{if(a!=null)advertiser.stopAdvertising(a);}catch(RuntimeException ignored){}
        advertiser=null;
        broadcasting=false;peers.clear();packet=null;courier.stop();
    }
}
