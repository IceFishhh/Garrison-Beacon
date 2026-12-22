package fan.beacon;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import static fan.beacon.Ui.*;
import fan.beacon.Courier.Chat;
import static fan.beacon.Courier.*;

final class Talk {
    final Terminal t;
    final Home a;
    Talk(Terminal terminal){t=terminal;a=t.a;}
    void batch(LinearLayout p,Courier link,java.util.List<Peers.Seen> peers){
        int n=0;for(Peers.Seen peer:peers)if(link.needsRequest(peer))n++;
        if(n==0)return;
        add(p,t.action("向全部免打扰博士申请通讯  ·  "+n,t.colors.chip,t.colors.accent,v->{
            int sent=0;
            for(Peers.Seen peer:peers)if(link.needsRequest(peer)&&link.ask(peer)!=null)sent++;
            t.toast("已发起 "+sent+" 条申请");t.page(1);
        }),46,10);
    }
    void select(Courier link,Peers.Seen peer){
        Chat chat=link.chat(peer);
        if(chat==null||chat.retryable())chat=link.ask(peer);
        if(chat==null){t.toast("暂时无法连接，请稍后再试");return;}
        room(link,chat);
    }
    void contacts(Terminal.Surface s,LinearLayout p){
        LinearLayout list=stack(a,false);p.addView(list);
        s.bind(()->{
            Courier link=Signal.social();
            String key=link==null?"off":System.identityHashCode(link)+"/"+link.changes;
            key+="/"+t.book.revision;
            if(key.equals(list.getTag()))return;
            list.setTag(key);list.removeAllViews();
            int requests=link==null?0:link.requests();
            t.section(list,"通讯请求",requests);
            if(requests==0)t.note(list,t.book.quiet()?"免打扰已开启，暂无待处理的请求":"允许直接交流和邀请，可在设置中开启免打扰。",14);
            if(link!=null)for(Chat c:link.chats)if(c.request())entry(list,link,c);
            t.section(list,"本次通讯",link==null?0:link.chats.size()-requests);
            if(link==null||link.chats.size()==requests)t.row(list,"去附近选择博士","可直接交流，免打扰时需先申请",v->t.page(0));
            if(link!=null)for(Chat c:link.chats)if(!c.request())entry(list,link,c);
            java.util.List<Book.Card> friends=t.book.friends();
            t.section(list,"我的好友",friends.size());
            if(friends.isEmpty())t.note(list,"在临时通讯中点「添加好友」，对方同意后保存在本机。",12);
            for(Book.Card card:friends)t.row(list,card.name(),card.latest()+"  /  交汇 "+card.days.size()+" 次",v->t.card(card));
            t.row(list,"同盟邀请","导入游戏邀请，核对难度与密钥",v->t.inbox());
            t.note(list,"每段通讯最多保留 50 条消息。停止发现后清除。",16);
        });
    }
    void entry(LinearLayout list,Courier link,Chat c){
        String sub=c.status();
        if(c.open()&&!c.log.isEmpty())sub=c.log.get(c.log.size()-1).text;
        if(c.open()&&c.bond.card!=null&&c.bond.card.friend&&c.log.isEmpty())sub="好友通讯";
        if(c.open()&&c.bond.incoming>0)sub=c.bond.title();
        t.row(list,(c.unread?"◆  ":"")+c.name(),sub,v->room(link,c));
    }
    void recipients(){
        Terminal.Surface page=t.panel("发送给");
        LinearLayout p=page.body;
        page.bind(()->{
            Courier link=Signal.social();
            java.util.List<Peers.Seen> nearby=Signal.nearby();
            StringBuilder key=new StringBuilder().append(System.identityHashCode(link));
            if(link!=null)key.append('/').append(link.changes);
            for(Peers.Seen peer:nearby)key.append('/').append(peer.number).append(peer.quiet).append(peer.route()).append(link.canAsk(peer));
            if(key.toString().equals(p.getTag()))return;
            p.setTag(key.toString());p.removeAllViews();
            if(link!=null){
                for(Chat c:link.chats)if(!c.closed)
                    t.row(p,c.name(),c.open()?"发送同盟邀请":c.status(),v->room(link,c,true));
                for(Peers.Seen peer:nearby)if(link.canAsk(peer))
                    t.row(p,"匿名博士 "+peer.number,(peer.port==0?"Wi-Fi · ":"")+(peer.quiet?"免打扰 · 申请通讯":"发送同盟邀请"),v->{
                        Chat chat=link.ask(peer);
                        if(chat!=null)room(link,chat,true);else t.toast("暂时无法连接");
                    });
            }
            if(p.getChildCount()==0)t.note(p,"暂无可邀请的博士，请确认双方已开启发现。",6);
        });
    }
    void room(Courier link,Chat c){room(link,c,false);}
    void room(Courier link,Chat c,boolean sendInvite){
        Terminal.Surface s=t.panel(c.name());
        Motion.Messages messages=new Motion.Messages();messages.watch(c);
        LinearLayout p=s.body;
        s.bind(()->{
            String key=link.changes+"/"+c.state+"/"+(t.draft==null?0:System.identityHashCode(t.draft));
            if(key.equals(p.getTag()))return;
            if(c.unread){c.unread=false;link.changes++;}
            p.setTag(link.changes+"/"+c.state+"/"+(t.draft==null?0:System.identityHashCode(t.draft)));p.removeAllViews();
            s.caption.setText(c.name());
            t.heading(p,c.open()&&c.bond.card!=null&&c.bond.card.friend?"好友通讯":c.status(),c.viaWifi()?"WI-FI AWARE":"BLUETOOTH");
            if(!c.stats.fallback.isEmpty())t.note(p,c.stats.fallback,10);
            if(c.open())t.note(p,c.stats.summary(),10);
            if(CHECK.equals(c.state)){
                t.note(p,"未收到申请方广播。请当面比对申请页面上的全部字符。无法确认时请拒绝。",16);
                t.heading(p,c.code,"BEACON ID");
                pair(p,"无法核对",v->c.confirm(false),"全部一致",v->c.confirm(true));return;
            }
            if(c.showCode())t.note(p,"供对方当面核对  /  "+c.code,12);
            if(IN.equals(c.state)){
                t.note(p,"附近一位博士希望和你交换快捷短语和同盟邀请。",16);
                pair(p,"拒绝",v->c.respond(false),"同意通讯",v->c.respond(true));return;
            }
            if(c.open()){
                t.note(p,"只能发送预设短语和同盟邀请。分享密钥前请核对接收人。",12);
                pair(p,"同盟邀请",v->invite(c),"快捷交流",v->picker(c));
                Bond b=c.bond;
                t.note(p,(b.card==null?"":b.card.name()+"   /   ")+b.title(),16);
                if(b.waiting()){
                    t.note(p,b.notice(),6);
                    pair(p,"拒绝",v->b.answer(false),b.incoming==Bond.FRIEND?"同意加好友":"同意记录",v->b.answer(true));
                }else if(b.outgoing>0){
                    add(p,t.action("撤回关系申请",t.colors.command,WHITE,v->{b.cancel();t.refresh();}),46,9);
                }else if(b.available()){
                    t.note(p,b.notice(),6);
                    if(b.card==null&&!b.record)add(p,t.action("添加好友",MINT,INK,v->{b.offer(Bond.FRIEND);t.refresh();}),46,10);
                    else if(b.card==null)pair(p,"仅记录交汇",v->b.offer(Bond.RECORD),"添加好友",v->b.offer(Bond.FRIEND));
                    else pair(p,"查看档案",v->t.card(b.card),"添加好友",v->b.offer(Bond.FRIEND));
                }else if(b.card!=null)t.row(p,"查看档案","备注与本机相遇记录",v->t.card(b.card));
                add(p,t.action("结束通讯",t.colors.canvas,t.colors.muted,v->c.leave()),46,4);
            }else if(!c.closed){
                t.note(p,c.awaiting()?"等待对方允许通讯，申请在 90 秒后失效。":"正在建立附近通讯…",15);
                add(p,t.action(c.cancelLabel(),t.colors.command,WHITE,v->c.leave()),46,16);
            }else{
                if(c.interrupted&&c.retryable()){
                    t.note(p,"重连会重新核对信标，未确认的消息不会自动重发。",12);
                    add(p,t.action("重新连接",MINT,INK,v->{
                        Chat next=link.reconnect(c);
                        if(next==null){
                            Signal.rescan();t.toast("未找到原信标，请在附近重新选择");return;
                        }
                        t.pop();room(link,next);
                    }),46,12);
                }else t.note(p,c.rejected?"拒绝后请等待 1 分钟再申请。":"如需再次通讯，请回到附近列表。",12);
                add(p,t.action("返回附近",t.colors.command,WHITE,v->t.page(0)),46,14);
            }
            if(!c.log.isEmpty())t.section(p,"最新消息",c.log.size());
            for(int i=c.log.size()-1;i>=0;i--){
                Item item=c.log.get(i);
                TextView receipt=t.note(p,(item.mine?"我":c.name())+"   /   "+(item.delivered()?"✓  ":"")+item.delivery,14);
                if(item.delivered())receipt.setTextColor(t.colors.accent);
                if(i==c.log.size()-1)messages.show(item,receipt);
                if(item.invite!=null)t.inviteCard(p,item.invite,item.mine?"我发出的":c.name(),v->{item.viewed=true;link.changes++;detail(item.invite,item.mine);});
                else{
                    TextView line=text(a,item.text,16,item.mine?t.colors.accent:t.colors.text,true);pad(line,12,12);
                    line.setBackgroundColor(item.mine?t.colors.chip:t.colors.surface);add(p,line,-2,5);
                }
            }
        });
        if(sendInvite){
            boolean[] opened={false};
            s.bind(()->{
                if(!opened[0]&&c.open()&&t.surfaces.peekLast()==s){
                    opened[0]=true;invite(c);
                }
            });
        }
    }
    void pair(LinearLayout p,String l,View.OnClickListener left,String r,View.OnClickListener right){
        LinearLayout row=stack(a,true);
        stretch(row,t.action(l,t.colors.secondary,t.colors.text,v->{left.onClick(v);t.refresh();}));
        row.addView(new View(a),dp(a,8),1);
        stretch(row,t.action(r,MINT,INK,v->{right.onClick(v);t.refresh();}));
        add(p,row,-2,16);
    }
    void picker(Chat c){
        Terminal.Surface page=t.panel("快捷交流");
        LinearLayout body=page.body;
        t.note(body,"发送给 "+c.name()+"   /   点击短语立即发送",0);
        LinearLayout tabs=stack(a,true),items=stack(a,false);
        add(body,tabs,-2,15);body.addView(items);
        class Selector {
            int active=-1;
            void show(int selected){
                if(selected==active)return;
                int direction=Integer.compare(selected,active);
                if(active>=0)Motion.slide(items,direction*9,0,Motion.QUICK);
                active=selected;
                tabs.removeAllViews();items.removeAllViews();
                String[] names={"常用","组队","等待","难度"};
                for(int i=0;i<names.length;i++){
                    final int index=i;
                    stretch(tabs,t.action(names[i],i==selected?MINT:t.colors.secondary,i==selected?INK:t.colors.text,v->show(index)));
                }
                if(selected<=1){
                    for(int i=selected==0?0:6;i<(selected==0?6:14);i++){
                        int phrase=i;
                        TextView option=t.action(Phrases.line(i),t.colors.surface,t.colors.text,v->send(c,phrase,null));
                        option.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);add(items,option,49,7);
                    }
                }else if(selected==2){
                    t.note(items,"等待时间  /  1 至 99 分钟",18);
                    EditText field=new EditText(a);field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
                    field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2)});
                    field.setText("5");field.setSelectAllOnFocus(true);field.setGravity(Gravity.CENTER);field.setBackgroundColor(t.colors.surface);field.setTextColor(t.colors.text);
                    field.setTextSize(24);add(items,field,68,12);
                    add(items,t.action("发送「等我 … 分钟」",MINT,INK,v->{
                        int n;
                        try{n=Integer.parseInt(field.getText().toString());}catch(NumberFormatException ex){n=0;}
                        if(n<1||n>99){field.setError("请输入 1 至 99");return;}
                        a.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(field.getWindowToken(),0);
                        send(c,100+n,null);
                    }),48,16);
                }else{
                    int[] icons={R.drawable.grade0,R.drawable.grade1,R.drawable.grade2,R.drawable.grade3};
                    for(int i=0;i<4;i++){
                        int id=20+i;
                        TextView option=t.action(Phrases.levels[i],INK,new int[]{0xfff6a329,0xffe85a1a,0xffe73118,0xffff0024}[i],v->send(c,id,null));
                        android.graphics.drawable.Drawable mark=a.getDrawable(icons[i]);
                        mark.setBounds(0,0,dp(a,36),dp(a,36));option.setCompoundDrawables(mark,null,null,null);
                        add(items,option,62,10);
                    }
                }
            }
        }
        new Selector().show(0);
    }
    void send(Chat c,int phrase,Invite x){
        if(c.send(phrase,x))t.pop();
        else t.toast(c.open()?"等待上一条消息的回执":"通讯已结束");
    }
    void invite(Chat c){
        Terminal.Surface page=t.panel("发出同盟邀请");
        LinearLayout p=page.body;
        t.note(p,"接收人   /   "+c.name(),0);
        LinearLayout result=stack(a,false);
        p.addView(result);
        final Invite[] selected={t.draft};
        Runnable draw=()->{
            result.removeAllViews();
            Invite x=selected[0];
            if(x==null){t.note(result,"在游戏房间复制同盟邀请后，点击下方按钮粘贴。",20);return;}
            t.inviteCard(result,x,null);
            t.row(result,"同盟密钥",x.key,null);
            t.row(result,"邀请原文",x.raw,null);
            t.note(result,"完整邀请可能包含游戏昵称。仅发送密钥时，对方将看不到难度。",14);
            add(result,t.action("发送完整邀请",MINT,INK,v->send(c,0,x)),48,18);
            Invite key=Invite.parse(x.key);
            if(key!=null&&!x.raw.equals(x.key))add(result,t.action("仅发送密钥",t.colors.secondary,t.colors.text,v->send(c,0,key)),48,8);
        };
        draw.run();
        add(p,t.action("粘贴游戏邀请",t.colors.command,WHITE,v->{
            selected[0]=t.pasteInvite();draw.run();
            if(selected[0]!=null)t.draft=selected[0];
        }),46,12);
    }
    void detail(Invite x){detail(x,false);}
    void detail(Invite x,boolean mine){
        Terminal.Surface pane=t.panel(mine?"已发同盟邀请":"收到同盟邀请");LinearLayout p=pane.body;
        t.inviteCard(p,x,mine?"我发出的":"收到的",null);t.row(p,"同盟密钥",x.key,null);
        t.row(p,"邀请原文",x.raw,null);
        add(p,t.action("复制完整邀请",MINT,INK,v->t.copy(x.raw)),48,16);
        add(p,t.action("仅复制密钥",t.colors.secondary,t.colors.text,v->t.copy(x.key)),48,8);
        t.note(p,"回到游戏，粘贴至「输入同盟密钥」。房间状态以游戏为准。",14);
    }
}
