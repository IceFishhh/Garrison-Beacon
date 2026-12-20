package fan.beacon;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.view.WindowManager;
import java.nio.ByteBuffer;

public final class FrameService extends Service {
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private boolean done;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final MediaProjection.Callback callback=new MediaProjection.Callback(){
        @Override public void onStop(){stop(null);}
    };
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        if(projection!=null||done)return START_NOT_STICKY;
        try{
            getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("frame","单次主页识别",NotificationManager.IMPORTANCE_LOW));
            startForeground(82,new Notification.Builder(this,"frame").setSmallIcon(R.drawable.signal_mono)
                .setContentTitle("卫戍信标 · 仅识别一次").setContentText("获取一帧后立即停止").build(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            Intent grant=i.getParcelableExtra("grant");
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,grant);
            projection.registerCallback(callback,handler);
            handler.postDelayed(this::take,650);
            handler.postDelayed(()->stop(null),5500);
        }catch(RuntimeException e){stop(null);}
        return START_NOT_STICKY;
    }
    private void take(){
        try{
            Rect rect=getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
            float scale=Math.min(1f,2560f/Math.max(rect.width(),rect.height()));
            int w=Math.round(rect.width()*scale),h=Math.round(rect.height()*scale);
            reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2);
            reader.setOnImageAvailableListener(source->{
                if(done)return;
                Bitmap frame=null;
                try(Image img=source.acquireLatestImage()){
                    if(img==null)return;
                    Image.Plane plane=img.getPlanes()[0];
                    int stride=plane.getRowStride();
                    ByteBuffer raw=plane.getBuffer();
                    if(plane.getPixelStride()!=4)throw new IllegalStateException();
                    if(stride!=w*4){
                        ByteBuffer packed=ByteBuffer.allocateDirect(w*h*4);
                        for(int y=0;y<h;y++){
                            raw.limit(y*stride+w*4);raw.position(y*stride);packed.put(raw);
                        }
                        packed.flip();raw=packed;
                    }
                    Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                    b.copyPixelsFromBuffer(raw);frame=b;
                }catch(RuntimeException|OutOfMemoryError ignored){}
                stop(frame);
            },handler);
            display=projection.createVirtualDisplay("BeaconSingleFrame",w,h,getResources().getDisplayMetrics().densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,handler);
        }catch(RuntimeException e){stop(null);}
    }
    private void stop(Bitmap image){
        if(done)return;
        done=true;handler.removeCallbacksAndMessages(null);
        if(display!=null)display.release();
        if(reader!=null)reader.close();
        if(projection!=null){projection.unregisterCallback(callback);projection.stop();}
        Role.capturing=false;
        if(image==null)Role.abort(this,"未获取到画面，可改用截图导入");
        else Role.read(getApplicationContext(),()->image);
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    @Override public void onDestroy(){if(!done)stop(null);super.onDestroy();}
}
