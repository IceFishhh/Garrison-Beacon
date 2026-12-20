package fan.beacon;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;

public final class Capture extends Activity {
    private boolean submitted;
    @Override protected void onDestroy(){
        if(isFinishing()&&!submitted&&Role.capturing)Role.abort(this,"已结束授权");
        super.onDestroy();
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(!Role.capturing){finish();return;}
        if(state==null)try{
            startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),81);
        }catch(RuntimeException e){Role.abort(this,"无法授权，请使用截图导入");finish();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result==RESULT_OK&&data!=null&&Role.capturing){
            try{startForegroundService(new Intent(this,FrameService.class).putExtra("grant",data));submitted=true;}
            catch(RuntimeException e){Role.abort(this,"单次识别启动失败");}
        }else Role.abort(this,"已取消识别");
        finish();
    }
}
