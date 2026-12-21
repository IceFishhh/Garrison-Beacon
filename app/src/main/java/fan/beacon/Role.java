package fan.beacon;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.widget.*;
import android.view.*;
import java.util.concurrent.*;
import static fan.beacon.Ui.*;

final class Role {
    String name="",uid="",level="",server="未选择",grade="";
    static Role draft;
    static boolean busy,capturing,fromOverlay;
    static int resultId;
    static final Handler main=new Handler(Looper.getMainLooper());
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("role",0);}
    static Role saved(Context context){
        SharedPreferences p=prefs(context);Role r=new Role();
        r.name=p.getString("name","");r.uid=p.getString("uid","");r.level=p.getString("level","");
        r.server=p.getString("server","未选择");r.grade=p.getString("grade","");return r;
    }
    boolean valid(){return !name.isEmpty()&&name.length()<=24&&uid.matches("[0-9]{6,14}")&&level.matches("[1-9][0-9]{0,2}");}
    String summary(){
        if(uid.isEmpty())return "未识别到主页 ID，请使用清晰的横屏游戏主页，或手动填写。";
        return (name.isEmpty()?"昵称待补充":name)+"   /   LV "+(level.isEmpty()?"待补充":level)+"\nUID  "+uid+"   ·   请核对后保存";
    }
    void save(Context c){
        if(!valid())return;
        prefs(c).edit().putString("name",name).putString("uid",uid).putString("level",level)
            .putString("server",server).putString("grade",grade).apply();
        draft=null;
    }
    static void capture(Context c){
        capturing=busy=true;fromOverlay=true;
        draft=null;
        try{c.startActivity(new Intent(c,Capture.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
        catch(RuntimeException e){abort(c,"无法启动授权，请使用截图导入");}
    }
    static void abort(Context c,String reason){
        capturing=busy=false;Toast.makeText(c,reason,Toast.LENGTH_SHORT).show();
    }
    static void importImage(Home a,Uri uri){
        if(busy)return;
        busy=true;fromOverlay=false;draft=null;
        Toast.makeText(a,"正在本机识别…",Toast.LENGTH_SHORT).show();
        read(a,()->ImageDecoder.decodeBitmap(ImageDecoder.createSource(a.getContentResolver(),uri),(decoder,info,src)->{
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            int w=info.getSize().getWidth(),h=info.getSize().getHeight();
            if(Math.max(w,h)>3000)decoder.setTargetSampleSize((Math.max(w,h)+2999)/3000);
        }));
    }
    static void read(Context c,Callable<Bitmap> input){
        worker.execute(()->{
            Bitmap b=null;Role out;
            try{b=input.call();out=new Reader(c.getApplicationContext()).read(b);}
            catch(Exception|LinkageError|OutOfMemoryError e){out=new Role();}
            finally{if(b!=null)b.recycle();}
            Role result=out;
            main.post(()->{
                busy=false;Role old=saved(c);
                if(!result.uid.isEmpty()&&old.uid.equals(result.uid)){result.server=old.server;result.grade=old.grade;}
                draft=result;resultId++;
                if(c instanceof Home&&!((Home)c).isDestroyed()&&!((Home)c).isFinishing())edit(((Home)c).ui,result);
                else Toast.makeText(c,result.valid()?"已识别，请核对资料":"请在「我的 → 游戏角色」补充资料",Toast.LENGTH_SHORT).show();
            });
        });
    }
    static void show(LinearLayout p,Role r){
        if(!r.valid())return;
        Context c=p.getContext();LinearLayout box=stack(c,false);box.setBackgroundColor(INK);pad(box,15,15);
        box.addView(text(c,"博士  /  "+r.name+"     LV "+r.level,18,WHITE,true));
        add(box,text(c,"UID  "+r.uid+"   ·   "+r.server,14,0xffc5d4d4,false),-2,6);
        if(!r.grade.isEmpty()){
            LinearLayout row=stack(c,true);row.setGravity(Gravity.CENTER_VERTICAL);Dock.grade(row,r.grade);
            row.addView(text(c,"  "+r.grade,15,new Invite("","",r.grade).color(),true));add(box,row,-2,12);
        }
        add(p,box,-2,14);
    }
    static void page(Terminal t){
        Terminal.Surface s=t.panel("游戏角色");LinearLayout p=s.body;
        Home a=t.a;Role r=saved(a);
        t.heading(p,r.valid()?"本机已关联":"关联游戏角色","PROFILE");show(p,r);
        t.note(p,"资料由玩家提供，仅保存在本机，不验证账号归属，也不会通过蓝牙发送。",13);
        add(p,t.action("从截图识别",MINT,INK,v->{
            if(busy){t.toast("正在识别，请稍候");return;}
            a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),47);
        }),48,16);
        t.note(p,"选择横屏游戏主页截图。游戏中也可以点悬浮窗标题栏的扫描图标，只识别一次。",9);
        TextView pending=t.action("核对识别结果",t.colors.command,WHITE,v->{if(draft!=null)edit(t,draft);});add(p,pending,46,14);
        s.bind(()->pending.setVisibility(draft==null?View.GONE:View.VISIBLE));
        t.row(p,r.valid()?"编辑角色资料":"手动填写","昵称、UID、等级、区服和偏好难度",v->edit(t,r));
        if(r.valid())t.row(p,"解除关联","清除本机游戏资料，保留好友和交汇",v->{
            Terminal.Surface confirm=t.panel("解除关联");
            t.note(confirm.body,"清除已关联的昵称、UID、等级和偏好难度？",10);
            t.talk.pair(confirm.body,"取消",w->t.pop(),"确认解除",w->{prefs(a).edit().clear().apply();draft=null;t.page(3);});
        });
    }
    static void edit(Terminal t,Role r){
        Terminal.Surface s=t.panel("核对角色资料");Home a=t.a;LinearLayout p=s.body;
        t.note(p,r==draft&&!r.valid()?"识别不完整，请补充或修正资料。":"请核对昵称、UID 和等级，保存后仅本机可见。",4);
        EditText name=t.field(p,"博士昵称",r.name,24),uid=t.field(p,"游戏 UID",r.uid,14),level=t.field(p,"等级",r.level,3);
        uid.setInputType(InputType.TYPE_CLASS_NUMBER);level.setInputType(InputType.TYPE_CLASS_NUMBER);
        String[] server={r.server},grade={r.grade};
        t.note(p,"区服",15);
        LinearLayout line=stack(a,true);add(p,line,44,6);
        for(String value:new String[]{"未选择","官服","B 服"}){
            TextView button=t.action(value,server[0].equals(value)?MINT:t.colors.surface,server[0].equals(value)?INK:t.colors.text,v->{
                server[0]=value;
                for(int i=0;i<line.getChildCount();i++){
                    TextView item=(TextView)line.getChildAt(i);
                    item.setBackgroundColor(item==v?MINT:t.colors.surface);
                    item.setTextColor(item==v?INK:t.colors.text);
                }
            });stretch(line,button);
        }
        t.note(p,"偏好难度  /  再点取消",15);
        LinearLayout levels=stack(a,false);add(p,levels,-2,5);
        for(String diff:Phrases.levels){
            LinearLayout row=stack(a,true);row.setGravity(Gravity.CENTER_VERTICAL);pad(row,13,0);
            row.setBackgroundColor(INK);Dock.grade(row,diff);
            stretch(row,text(a,"  "+diff,15,new Invite("","",diff).color(),true));
            row.addView(text(a,diff.equals(grade[0])?"已选":"",13,MINT,true));
            Art.press(row,v->{
                grade[0]=diff.equals(grade[0])?"":diff;
                for(int i=0;i<4;i++)((TextView)((LinearLayout)levels.getChildAt(i)).getChildAt(2)).setText(Phrases.levels[i].equals(grade[0])?"已选":"");
            });
            add(levels,row,44,2);
        }
        t.talk.pair(p,"取消",v->{if(r==draft)draft=null;t.pop();},"确认关联",v->{
            Role n=new Role();n.name=name.getText().toString().trim();n.uid=uid.getText().toString();n.level=level.getText().toString();
            n.grade=grade[0];n.server=server[0];
            if(!n.valid()){t.toast("请填写昵称、6 至 14 位数字 UID 和 1 至 999 级");return;}
            n.save(a);t.page(3);page(t);
        });
        add(p,new View(a),24,0);
    }
}
