package fan.beacon;

import android.app.Activity;
import android.content.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import static fan.beacon.Ui.*;

public final class Range extends Activity {
    private Panel panel;
    private TextView status;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);panel=new Panel(this);
        FrameLayout root=new FrameLayout(this);insets(root);root.setBackgroundColor(0xff0e1b1d);
        LinearLayout pane=stack(this,false);pad(pane,16,8);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(this,310),-2,Gravity.END|Gravity.CENTER_VERTICAL);
        root.addView(pane,lp);
        pane.addView(text(this,"横屏验证区",24,WHITE,true));
        status=text(this,"先复制示例，再点左侧信标解析",12,MINT,false);add(pane,status,-2,9);
        add(pane,button(this,"复制示例邀请",MINT,INK,v->{
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("示例","[demo06kh82g1gm]匿名博士邀请你加入卫戍协议:规程【终极模拟】"));
            status.setText("已复制示例，请展开信标");
        }),46,16);
        EditText input=new EditText(this);input.setSingleLine();input.setHint("长按粘贴，核对原文或密钥");
        input.setTextColor(INK);input.setHintTextColor(MID);input.setBackgroundColor(BG);pad(input,10,0);input.setTextSize(16);
        input.setSaveEnabled(false);add(pane,input,48,10);
        add(pane,button(this,"返回终端",0xff253739,WHITE,v->finish()),46,12);
        setContentView(root);
    }
    @Override protected void onStart(){super.onStart();if(!panel.show())status.setText("无法显示，请检查悬浮窗权限");}
    @Override protected void onStop(){panel.hide();super.onStop();}
}
