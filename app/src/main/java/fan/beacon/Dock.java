package fan.beacon;

import android.content.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import fan.beacon.Courier.Chat;
import fan.beacon.Courier.Item;
import static fan.beacon.Ui.*;

final class Dock {
    static final int HEADER=44, CONTENT=214;
    private static final int TAB_HEIGHT=44, ROW_HEIGHT=44, ROW_GAP=3;
    // Reserve the same four rows across phrase tabs so the tabs never jump.
    int preferredHeight=CONTENT;
    Palette colors;
    final Panel owner;
    final Context c;
    final LinearLayout root;
    final ScrollView scroll;
    final LinearLayout body;
    final TextView caption;
    final ImageView mark,scan;
    static ImageView icon(Context c,int id,int color){
        ImageView v=new ImageView(c);v.setImageResource(id);v.setColorFilter(color);return v;
    }
    final ArrayDeque<Runnable> history=new ArrayDeque<>();
    Runnable screen;
    Chat current;
    final Motion.Messages messages=new Motion.Messages();
    String last;
    boolean dynamic;
    int minutes=5,category;

    Dock(Panel host,Context context,LinearLayout parent){
        owner=host;c=context;root=parent;colors=Palette.get(c,true);
        LinearLayout head=owner.new Handle();
        head.setGravity(Gravity.CENTER_VERTICAL);
        mark=icon(c,R.drawable.signal_mono,MINT);pad(mark,9,0);
        head.addView(mark,dp(c,44),dp(c,HEADER));
        caption=text(c,"",15,WHITE,true);caption.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        caption.setSingleLine();caption.setEllipsize(android.text.TextUtils.TruncateAt.END);
        caption.setMinHeight(dp(c,HEADER));stretch(head,caption);
        Art.press(mark,v->{
            if(history.isEmpty())owner.fold();
            else{screen=history.pop();render(false,-1);}
        });
        Art.press(caption,v->owner.fold());
        Art.press(head,v->owner.fold());
        scan=icon(c,R.drawable.i_scan,MINT);pad(scan,11,10);
        scan.setContentDescription("单次识别游戏主页");Art.press(scan,v->open(this::identify));
        head.addView(scan,dp(c,44),dp(c,HEADER));
        ImageView mini=icon(c,R.drawable.i_minus,WHITE);pad(mini,10,9);mini.setContentDescription("收起信标");
        Art.press(mini,v->owner.fold());head.addView(mini,dp(c,44),dp(c,HEADER));
        add(root,head,HEADER,0);
        scroll=new ScrollView(c);body=stack(c,false);scroll.addView(body);
        scroll.setBackgroundColor(colors.canvas);scroll.setVerticalScrollBarEnabled(false);
        add(root,scroll,CONTENT,0);
        screen=this::home;render(false,0);
    }
    void title(String s){boolean home=history.isEmpty();
        caption.setText(s);mark.setImageResource(home?R.drawable.signal_mono:R.drawable.i_next);
        mark.setRotation(home?0:180);mark.setContentDescription(home?"收起信标，可拖动":"返回上一级");
        caption.setContentDescription((home?"卫戍信标":s)+"，轻点收起，拖动移动");
        scan.setVisibility(home?View.VISIBLE:View.GONE);}
    void open(Runnable child){history.push(screen);screen=child;render(false,1);}
    String key(){
        Courier link=Signal.social();
        StringBuilder available=new StringBuilder();
        if(link!=null)for(Peers.Seen peer:Signal.nearby())available.append('/').append(peer.number).append(peer.quiet).append(peer.route()).append(link.canAsk(peer));
        return (link==null?"-":System.identityHashCode(link)+"/"+link.changes)+available+"/"+Signal.count()+"/"+Signal.players()+"/"+Signal.scanning()+Signal.discovering();
    }
    void refresh(){
        Palette next=Palette.get(c,true);
        if(next!=colors){
            colors=next;scroll.setBackgroundColor(colors.canvas);
            root.setBackgroundColor(colors.dark?colors.bar:INK);
            render(true,0);
        }else if(dynamic&&!key().equals(last))render(true,0);
    }
    void paint(){render(false,0);}
    void render(boolean refresh,int direction){
        // Refresh link state in place. Only navigate to the top on a screen change.
        Runnable before=screen;
        dynamic=false;body.removeAllViews();pad(body,history.isEmpty()?0:10,0);
        int oldHeight=preferredHeight;preferredHeight=CONTENT;
        screen.run();last=key();
        if(preferredHeight!=oldHeight)owner.layout();
        if(!refresh||before!=screen){
            scroll.scrollTo(0,0);
            if(direction!=0||before!=screen)Art.enter(body,false,direction<0?-1:1);
        }
    }
    TextView option(String label,Runnable run){
        TextView b=button(c,label,colors.surface,colors.text,v->run.run());
        b.setTextSize(15);pad(b,10,6);add(body,b,-2,4);return b;
    }
    void primary(String label,Runnable go){
        TextView button=option(label,go);
        button.setBackground(Art.ripple(new android.graphics.drawable.ColorDrawable(MINT)));button.setTextColor(INK);
    }
    void pair(String l,Runnable left,String r,Runnable right){
        LinearLayout line=stack(c,true);
        stretch(line,button(c,l,colors.surface,colors.text,v->left.run()));
        line.addView(new View(c),dp(c,5),1);stretch(line,button(c,r,MINT,INK,v->right.run()));
        add(body,line,44,4);
    }
    TextView info(String msg){TextView t=text(c,msg,12,colors.muted,false);pad(t,6,7);add(body,t,-2,3);return t;}
    void warn(String value){Toast.makeText(c,value,Toast.LENGTH_SHORT).show();}
    void home(){
        dynamic=true;current=null;
        Courier link=Signal.social();
        android.text.SpannableString title=new android.text.SpannableString("卫戍信标  GARRISON BEACON");
        title.setSpan(new android.text.style.RelativeSizeSpan(.68f),6,title.length(),0);
        title.setSpan(new android.text.style.TypefaceSpan(c.getResources().getFont(R.font.bender)),6,title.length(),0);
        title("");caption.setText(title);
        Art.BeaconArt tower=new Art.BeaconArt(c,colors.dark);tower.live(Signal.discovering());add(body,tower,76,0);
        LinearLayout line=stack(c,true);pad(line,16,0);line.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout readings=stack(c,false);readings.addView(text(c,"附近博士",15,WHITE,true));
        boolean live=Signal.discovering();
        TextView mode=text(c,live?"游戏中 "+Signal.players()+" 位":Signal.instance==null?"发现已关闭":"发现待命",12,live?MINT:0xffd0dedd,false);
        add(readings,mode,-2,3);line.addView(readings);
        line.addView(new View(c),dp(c,16),1);
        int[] digits={R.drawable.n0,R.drawable.n1,R.drawable.n2,R.drawable.n3,R.drawable.n4,R.drawable.n5,R.drawable.n6,R.drawable.n7,R.drawable.n8,R.drawable.n9};
        for(char n:String.format(Locale.ROOT,"%02d",Signal.count()).toCharArray())
            line.addView(icon(c,digits[n-'0'],WHITE),dp(c,27),dp(c,35));
        line.addView(text(c,"  位",15,WHITE,true));tower.addView(line,-1,-1);
        tower.setContentDescription("附近 "+Signal.count()+" 位，"+mode.getText()+"，选择博士");
        Art.press(tower,v->open(this::people));
        Invite latest=null;int total=0;
        if(link!=null)for(Chat chat:link.chats)for(int i=chat.log.size()-1;i>=0;i--){
            Item m=chat.log.get(i);if(!m.mine&&m.invite!=null){if(!m.viewed)total++;if(latest==null||(!m.viewed&&total==1))latest=m.invite;}
        }
        row(R.drawable.i_recv,"收到邀请",total,latest==null?"暂无邀请":latest.difficulty,latest,this::received);
        row(R.drawable.i_send,"发出邀请",0,"选择博士",null,this::recipients);
        row(R.drawable.i_chat,"快捷交流",link==null?0:link.unread(),
            !live?"":Signal.count()==0?Signal.scanning():"",null,this::people);
    }
    void row(int glyph,String name,int number,String right,Invite invite,Runnable go){
        LinearLayout row=stack(c,true);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(colors.surface);
        pad(row,14,0);row.addView(icon(c,glyph,colors.accent),dp(c,21),dp(c,21));
        TextView label=text(c,name,15,colors.text,true);pad(label,9,0);row.addView(label);
        if(number>0){
            TextView badge=text(c,number>99?"99+":String.valueOf(number),12,WHITE,true);
            badge.setGravity(Gravity.CENTER);badge.setBackgroundColor(0xffcf3b1c);
            row.addView(badge,dp(c,number>9?25:17),dp(c,17));
        }
        LinearLayout details=stack(c,true);details.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        stretch(row,details);
        if(invite!=null)grade(details,invite.difficulty);
        if(glyph==R.drawable.i_chat){
            int i=0;for(Peers.Seen p:Signal.nearby()){
                if(i++==3)break;
                details.addView(new View(c),dp(c,3),1);
                details.addView(new Art.Crest(c,p.number%4),dp(c,22),dp(c,22));
            }
        }
        TextView hint=text(c,right,12,colors.muted,false);hint.setSingleLine();hint.setMaxWidth(dp(c,112));
        hint.setEllipsize(android.text.TextUtils.TruncateAt.END);pad(hint,5,0);details.addView(hint);
        row.addView(icon(c,R.drawable.i_next,colors.muted),dp(c,16),dp(c,16));
        Art.press(row,v->open(go));add(body,row,45,0);
        if(glyph!=R.drawable.i_chat){
            View rule=new View(c);rule.setBackgroundColor(colors.line);add(body,rule,1,0);
        }
    }
    static void grade(LinearLayout row,String difficulty){
        int[] icons={R.drawable.grade0,R.drawable.grade1,R.drawable.grade2,R.drawable.grade3};
        for(int i=0;i<4;i++)if(Phrases.levels[i].equals(difficulty)){
            ImageView image=new ImageView(row.getContext());image.setImageResource(icons[i]);
            row.addView(image,dp(row.getContext(),23),dp(row.getContext(),23));
        }
    }
    void identify(){
        title("游戏主页识别");
        info("请停留在游戏主页。授权后只取一帧，在本机识别昵称、UID 和等级，不保存截图。");
        primary("识别一次",owner::identify);
        if(Role.draft!=null)option("查看上次识别结果",()->open(this::review));
    }
    void review(){
        title("识别结果");
        Role r=Role.draft;
        if(r==null){info("结果已清除");return;}
        info(r.summary());
        if(r.valid())primary("确认并关联到本机",()->{r.save(c);warn("已关联本机名片");owner.build(false);});
        pair("丢弃",()->{Role.draft=null;owner.build(false);},"前往校正",()->{
            owner.build(false);c.startActivity(new Intent(c,Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("review",true));
        });
    }
    void connect(Courier link,Peers.Seen peer,boolean invite){
        Chat chat=link.ask(peer);
        if(chat==null){warn("暂时无法连接");return;}
        pending(chat,invite);
    }
    void pending(Chat chat,boolean invite){
        open(()->{
            if(!chat.open()){room(chat);return;}
            current=chat;messages.watch(chat);
            screen=()->room(chat);
            history.push(screen);
            screen=invite?()->compose(chat):this::phrases;
            dynamic=false;screen.run();
        });
    }
    void people(){
        dynamic=true;title("选择博士");
        Courier link=Signal.social();
        Signal active=Signal.instance;
        if(link==null||!Signal.discovering()){
            if(active!=null&&active.canOverride()&&!active.temporary()){
                info("游戏尚未识别。开启后会向附近广播，锁屏或到期即停止临时发现。");
                primary("临时发现 10 分钟",()->{active.toggleTemporary();paint();});
            }else info(active==null?"附近发现未启动。":Signal.last);
            return;
        }
        for(Chat chat:link.chats)if(!chat.closed||!chat.log.isEmpty()){
            option((chat.unread?"◆  ":"")+chat.name()+"  ·  "+(chat.open()&&chat.bond.waiting()?"关系申请":chat.open()&&chat.bond.card!=null&&chat.bond.card.friend?"好友通讯":chat.status()),()->open(()->room(chat)));
        }
        List<Peers.Seen> nearby=Signal.nearby();
        int n=0;
        for(Peers.Seen item:nearby)if(link.canAsk(item)){
            if(item.quiet)n++;
            option((item.port==0?"Wi-Fi · ":"")+(item.quiet?"免打扰 · 申请通讯":"快捷交流")+"  /  匿名博士 "+item.number,()->connect(link,item,false));
        }
        if(n>0)option("向全部 "+n+" 位免打扰博士申请",()->{for(Peers.Seen item:nearby)if(link.needsRequest(item))link.ask(item);paint();});
        if(body.getChildCount()==0)info("暂未发现可通讯的博士，请确认对方已开启发现。");
        if(active!=null&&active.temporary())option("结束临时发现",active::toggleTemporary);
        option(Signal.scanning()+"  /  重新扫描",()->{Signal.rescan();paint();warn(Signal.scanning());});
    }
    void room(Chat chat){
        if(current!=chat)messages.watch(chat);
        dynamic=true;current=chat;
        if(chat.unread){chat.unread=false;Courier link=Signal.social();if(link!=null)link.changes++;}
        title(chat.name()+" · "+(chat.open()&&chat.bond.card!=null&&chat.bond.card.friend?"好友通讯":chat.status()));
        if(Courier.CHECK.equals(chat.state)){
            info("未收到广播。请当面核对申请方屏幕上的全部字符。");
            info(chat.code);
            pair("无法核对",()->{chat.confirm(false);paint();},"全部一致",()->{chat.confirm(true);paint();});return;
        }
        if(chat.open())info(chat.route()+"  /  "+chat.stats.summary());
        else if(chat.viaWifi()&&!chat.closed)info("Wi-Fi Aware 直连");
        if(chat.interrupted&&chat.retryable())primary("重新连接",()->{
            Courier link=Signal.social();
            Chat next=link==null?null:link.reconnect(chat);
            if(next==null){Signal.rescan();warn("未找到原信标，请重新选择");return;}
            screen=()->room(next);paint();
        });
        if(chat.showCode())info("供对方当面核对  /  "+chat.code);
        if(Courier.IN.equals(chat.state)){
            info("对方希望与你交换快捷短语和邀请。");
            pair("拒绝",()->{chat.respond(false);paint();},"同意通讯",()->{chat.respond(true);paint();});return;
        }
        if(chat.open())pair("发邀请",()->open(()->compose(chat)),"快捷短语",()->open(this::phrases));
        else if(!chat.closed)option(chat.cancelLabel(),()->{chat.leave();paint();});
        if(chat.open()){
            Bond b=chat.bond;
            if(b.waiting()){
                info(b.title()+"。"+b.notice());
                pair("拒绝",()->{b.answer(false);paint();},b.incoming==Bond.FRIEND?"同意加好友":"同意记录",()->{b.answer(true);paint();});
            }else if(b.outgoing>0)option("等待确认  /  撤回关系申请",()->{b.cancel();paint();});
            else if(b.available())option(!b.record?"添加好友":b.card==null?"添加好友  /  记录交汇":"添加好友  /  已记录交汇",()->open(()->relation(chat)));
            else info(b.title());
        }else if(chat.closed&&chat.log.isEmpty())info(chat.status());
        for(int i=chat.log.size()-1;i>=0;i--){
            Item m=chat.log.get(i);
            String who=m.mine?"我 · "+(m.delivered()?"✓ ":"")+m.delivery:"对方";
            TextView receipt=m.invite==null?info(who+"   /   "+m.text):invitation(who,m);
            if(m.delivered()&&m.invite==null)receipt.setTextColor(colors.accent);
            if(i==chat.log.size()-1)messages.show(m,receipt);
        }
        if(chat.open())option("结束通讯",()->{chat.leave();paint();});
    }
    void relation(Chat chat){
        dynamic=true;title("关系申请");
        Bond b=chat.bond;
        if(!b.available()){info(chat.open()?b.title():chat.state);return;}
        info(b.notice());
        if(b.card==null&&b.record)option("仅记录交汇",()->{b.offer(Bond.RECORD);screen=history.pop();paint();});
        option("添加好友",()->{b.offer(Bond.FRIEND);screen=history.pop();paint();});
    }
    TextView invitation(String from,Item item){
        Invite x=item.invite;
        TextView t=option(from+"  /  "+x.difficulty,()->{item.viewed=true;open(()->detail(x));});
        t.setBackgroundColor(0xff101619);t.setTextColor(x.color());return t;
    }
    void received(){
        dynamic=true;title("收到邀请");
        Courier link=Signal.social();
        if(link!=null)for(Chat chat:link.chats)
            for(int i=chat.log.size()-1;i>=0;i--){
                Item m=chat.log.get(i);
                if(!m.mine&&m.invite!=null){
                    TextView card=option((m.viewed?"":"◆  ")+chat.name()+"  /  "+m.invite.difficulty,()->{
                        m.viewed=true;link.changes++;open(()->detail(m.invite));
                    });
                    card.setBackgroundColor(INK);card.setTextColor(m.invite.color());
                }
            }
        if(body.getChildCount()==0)info("还没有收到同盟邀请。");
    }
    void detail(Invite x){
        title("同盟邀请");
        info(x.raw);
        pair("复制原文",()->owner.copyValue(x.raw),"仅复制密钥",()->owner.copyValue(x.key));
    }
    void recipients(){
        dynamic=true;title("发送给");
        option("粘贴与解析密钥",()->open(()->compose(null)));
        Courier link=Signal.social();
        if(link!=null){
            for(Chat chat:link.chats)if(!chat.closed)
                option(chat.name()+"  /  "+(chat.open()?"发出邀请":chat.status()),()->pending(chat,true));
            for(Peers.Seen peer:Signal.nearby())if(link.canAsk(peer))
                option((peer.port==0?"Wi-Fi · ":"")+"匿名博士 "+peer.number+"  /  "+(peer.quiet?"免打扰 · 申请通讯":"发出邀请"),()->connect(link,peer,true));
        }
        if(body.getChildCount()==1)info("暂无可邀请的博士，请确认双方已开启发现。");
    }
    void compose(Chat chat){
        title(chat==null?"解析密钥":"发送给 "+chat.name());
        option("粘贴并解析邀请",()->{
            info("正在读取本次邀请…");
            Runnable here=screen;
            owner.paste(x->{
                if(screen!=here)return;
                paint();
                if(x==null){info("请先复制一条有效的游戏邀请。");return;}
                TextView line=text(c,x.difficulty+"  /  "+x.key,16,x.color(),true);
                line.setBackgroundColor(INK);pad(line,9,8);add(body,line,-2,4);
                if(chat==null)pair("复制原文",()->owner.copyValue(x.raw),"仅复制密钥",()->owner.copyValue(x.key));
                else{
                    info("原文含游戏昵称，发送前请核对接收人。");
                    pair("仅发送密钥",()->deliver(chat,-1,Invite.parse(x.key)),"发送原文",()->deliver(chat,0,x));
                }
            });
        });
    }
    void deliver(Chat chat,int phrase,Invite x){
        if(x==null&&phrase<0){warn("密钥格式无法单独发送");return;}
        if(!chat.send(phrase,x)){warn(chat.open()?"请等待上一条回执":"通讯已结束");return;}
        if(current==chat&&!history.isEmpty())history.pop();
        screen=()->room(chat);paint();
    }
    void phrases(){
        title(current.name()+" · 快捷交流");
        LinearLayout tabs=stack(c,true);
        String[] labels={"常用","组队","等几分钟","选择难度"};
        for(int i=0;i<4;i++){
            int index=i;boolean active=category==i;
            TextView tab=button(c,labels[i],active?MINT:INK,active?INK:WHITE,v->{
                if(category==index)return;
                int direction=Integer.compare(index,category);
                category=index;paint();
                for(int j=1;j<body.getChildCount();j++)Motion.slide(body.getChildAt(j),direction*9,0,Motion.QUICK);
            });
            tab.setSelected(active);tab.setTextSize(13);pad(tab,0,0);stretch(tabs,tab);
        }
        preferredHeight=TAB_HEIGHT+4+4*(ROW_HEIGHT+ROW_GAP);
        add(body,tabs,TAB_HEIGHT,4);
        if(category==2){waitTime();return;}
        if(category==3){
            LinearLayout cards=stack(c,true);
            int[] colors={0xfff6a329,0xffe85a1a,0xffe73118,0xffff0024};
            int[] icons={R.drawable.grade0,R.drawable.grade1,R.drawable.grade2,R.drawable.grade3};
            for(int i=0;i<4;i++){
                int index=i;
                LinearLayout card=stack(c,false);card.setGravity(Gravity.CENTER);
                card.setBackgroundColor(INK);pad(card,0,12);
                ImageView logo=new ImageView(c);logo.setImageResource(icons[i]);
                card.addView(logo,dp(c,40),dp(c,40));
                card.addView(text(c,Phrases.levels[i],13,colors[i],true));
                Art.press(card,v->deliver(current,20+index,null));
                if(i>0)cards.addView(new View(c),dp(c,4),1);
                stretch(cards,card);
            }
            add(body,cards,-2,8);info("点击图标发送想玩的难度");return;
        }
        for(int i=category==0?0:6;i<(category==0?6:14);i+=2){
            LinearLayout row=stack(c,true);
            for(int j=i;j<i+2;j++){
                int index=j;
                TextView item=button(c,Phrases.line(j),colors.surface,colors.text,v->deliver(current,index,null));
                item.setTextSize(14);item.setMinHeight(dp(c,ROW_HEIGHT));pad(item,2,0);
                item.setBackground(Art.ripple(Art.outline(colors.surface,colors.line,1)));
                if(j>i)row.addView(new View(c),dp(c,5),1);
                stretch(row,item);
            }
            add(body,row,-2,ROW_GAP);
        }
    }
    void waitTime(){

        pair("− 1",()->{minutes=Math.max(1,minutes-1);paint();},"＋ 1",()->{minutes=Math.min(99,minutes+1);paint();});
        pair("− 5",()->{minutes=Math.max(1,minutes-5);paint();},"＋ 5",()->{minutes=Math.min(99,minutes+5);paint();});
        primary("发送「等我 "+minutes+" 分钟」",()->deliver(current,100+minutes,null));
    }
}
