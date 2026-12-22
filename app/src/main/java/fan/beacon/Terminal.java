package fan.beacon;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import java.util.*;
import static fan.beacon.Ui.*;
import static fan.beacon.Art.*;

final class Terminal {
    final Home a;
    final Palette colors;
    final Book book;
    final SharedPreferences prefs;
    final int gutter;
    final String local;
    final FrameLayout base;
    final ArrayDeque<Surface> surfaces=new ArrayDeque<>();
    int step,tab,choice;
    Invite draft;
    final Talk talk;
    private final String[] subtitles={"切换后暂停，在首页点击「开启发现」","游戏进入前台时自动发现","保持附近可见，可手动暂停"};
    class Surface {
        TextView caption;
        View indicator;
        float tabWidth(){return (base.getWidth()-base.getPaddingLeft()-base.getPaddingRight())/4f;}
        final LinearLayout root=stack(a,false),body=stack(a,false);
        final ScrollView scroll=new ScrollView(a);
        final ArrayList<Runnable> bindings=new ArrayList<>();
        Surface(){
            root.setBackgroundColor(colors.canvas);
            scroll.setVerticalScrollBarEnabled(false);scroll.addView(body);
        }
        void content(){root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));}
        void bind(Runnable r){bindings.add(r);r.run();}
        void refresh(){for(Runnable r:bindings)r.run();}
    }
    Terminal(Home activity){
        a=activity;colors=Palette.get(a,false);
        book=Book.get(a);talk=new Talk(this);prefs=a.getPreferences(0);
        gutter=a.getResources().getConfiguration().screenWidthDp<=360?14:20;
        local=prefs.getString("local",String.format(Locale.ROOT,"%06d",new java.security.SecureRandom().nextInt(1000000)));
        prefs.edit().putString("local",local).apply();
        base=new FrameLayout(a);insets(a,base,colors.dark,colors.bar);
        a.setContentView(base);
    }
    void start(Bundle state){
        int intro=state==null?(prefs.getBoolean("joined",false)?0:1):state.getInt("step");
        choice=state==null?a.mode:state.getInt("choice",a.mode);
        if(intro>0)intro(intro);
        else page(state==null?0:state.getInt("tab"));
    }
    void save(Bundle out){out.putInt("step",step);out.putInt("tab",tab);out.putInt("choice",choice);}
    void refresh(){if(!surfaces.isEmpty())surfaces.getLast().refresh();}
    boolean back(){
        if(surfaces.size()>1){pop();return true;}
        if(step==2){intro(1);return true;}
        if(step==0&&tab!=0){page(0);return true;}
        return false;
    }
    void clear(){base.removeAllViews();surfaces.clear();}
    void mount(Surface s){surfaces.addLast(s);base.addView(s.root,-1,-1);}
    void pop(){pop(true);}
    private void pop(boolean animate){
        if(surfaces.size()<2)return;
        base.removeView(surfaces.removeLast().root);
        Surface prev=surfaces.getLast();prev.root.setVisibility(View.VISIBLE);prev.refresh();
        if(animate)Motion.slide(prev.body,-10,0,Motion.QUICK);
    }
    void close(){while(surfaces.size()>1)pop(surfaces.size()==2);}
    Surface panel(String name){
        Surface p=new Surface();
        LinearLayout bar=stack(a,true);bar.setBackgroundColor(colors.dark?colors.bar:INK);pad(bar,6,0);
        if(surfaces.size()>1){
            ImageView back=iconButton(R.drawable.i_next,WHITE,"返回上一级",v->pop());back.setRotation(180);
            bar.addView(back,dp(a,44),dp(a,48));
        }
        TextView title=text(a,name,16,WHITE,true);p.caption=title;pad(title,10,0);stretch(bar,title);
        bar.addView(iconButton(R.drawable.i_close,WHITE,"关闭",v->close()),dp(a,46),dp(a,50));
        add(p.root,bar,52,0);p.content();pad(p.body,gutter,18);
        surfaces.getLast().root.setVisibility(View.GONE);mount(p);enter(p.body,surfaces.size()==2,1);
        return p;
    }
    ImageView icon(int id,int color){
        ImageView image=new ImageView(a);image.setImageResource(id);image.setColorFilter(color);return image;
    }
    ImageView iconButton(int id,int color,String desc,View.OnClickListener tap){
        ImageView image=icon(id,color);image.setContentDescription(desc);pad(image,11,11);press(image,tap);return image;
    }
    TextView label(String en,int color){
        TextView v=text(a,en,12,color,false);v.setLetterSpacing(.1f);
        v.setTypeface(a.getResources().getFont(R.font.bender));return v;
    }
    TextView title(String value,int color){
        TextView h=text(a,value,22,color,true);h.setTypeface(Typeface.SERIF,Typeface.BOLD);h.setLetterSpacing(-.035f);h.setAccessibilityHeading(true);return h;
    }
    TextView note(LinearLayout p,String message,int gap){
        TextView t=text(a,message,13,colors.muted,false);t.setLineSpacing(dp(a,3),1);add(p,t,-2,gap);return t;
    }
    TextView action(String value,int bg,int fg,View.OnClickListener tap){
        TextView b=button(a,value,bg,fg,tap);press(b,tap);return b;
    }
    void strip(LinearLayout p,int color,int thickness,int top){
        View rule=new View(a);rule.setBackgroundColor(color);add(p,rule,thickness,top);
    }
    LinearLayout group(LinearLayout parent){
        LinearLayout p=stack(a,false);pad(p,gutter,0);add(parent,p,-2,0);return p;
    }
    void header(Surface p,boolean intro){
        LinearLayout h=stack(a,true);h.setBackgroundColor(colors.bar);h.setPadding(dp(a,gutter),0,dp(a,10),0);
        h.addView(icon(R.drawable.signal_mono,colors.text),dp(a,34),dp(a,36));
        LinearLayout mark=stack(a,false);mark.setPadding(dp(a,9),0,0,0);
        mark.addView(title("卫戍信标",colors.text));mark.addView(label("GARRISON BEACON",colors.muted));stretch(h,mark);
        if(!intro){
            h.addView(iconButton(R.drawable.i_bell,colors.text,"邀请收件箱",v->inbox()),dp(a,44),dp(a,44));
            h.addView(iconButton(R.drawable.i_set,colors.text,"终端设置",v->settings()),dp(a,44),dp(a,44));
        }
        add(p.root,h,68,0);strip(p.root,colors.line,1,0);
    }
    void nav(Surface s,float from){
        strip(s.root,colors.line,1,0);
        LinearLayout bar=stack(a,true);bar.setBackgroundColor(colors.bar);
        String[] names={"附近","通讯","交汇","我的"};
        int[] icons={R.drawable.nav_near,R.drawable.nav_talk,R.drawable.nav_cross,R.drawable.nav_id};
        for(int i=0;i<4;i++){
            int index=i;boolean on=tab==i;
            int color=on?colors.accent:colors.muted;
            FrameLayout target=new FrameLayout(a);
            if(on){
                target.setClipChildren(false);
                View marker=new View(a);marker.setBackgroundResource(R.drawable.nav_selected);
                marker.setBackgroundTintList(android.content.res.ColorStateList.valueOf(colors.accent));
                s.indicator=marker;
                if(from!=index)Motion.move(marker,(from-index)*s.tabWidth(),0,Motion.EMPHASIS);
                target.addView(marker,new FrameLayout.LayoutParams(dp(a,52),dp(a,3),Gravity.TOP|Gravity.CENTER_HORIZONTAL));
            }
            LinearLayout group=stack(a,false);group.setGravity(Gravity.CENTER);
            ImageView glyph=icon(icons[i],color);group.addView(glyph,dp(a,25),dp(a,25));
            TextView t=text(a,names[i],13,color,on);t.setGravity(Gravity.CENTER);t.setLetterSpacing(.09f);
            add(group,t,-2,2);target.addView(group,-1,-1);
            if(i==1){
                TextView badge=text(a,"",11,WHITE,true);badge.setGravity(Gravity.CENTER);
                badge.setBackgroundColor(0xffbf411c);badge.setMinWidth(dp(a,17));pad(badge,3,0);
                FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(-2,dp(a,17),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
                pos.topMargin=dp(a,5);badge.setTranslationX(dp(a,16));target.addView(badge,pos);
                s.bind(()->{
                    Courier link=Signal.social();int n=link==null?0:link.unread();
                    badge.setVisibility(n==0?View.GONE:View.VISIBLE);badge.setText(n>99?"99+":Integer.toString(n));
                    target.setContentDescription(n==0?"通讯":"通讯，"+n+" 条未读");
                });
            }else target.setContentDescription(names[i]);
            target.setSelected(on);press(target,v->{
                if(tab!=index)page(index);else s.scroll.smoothScrollTo(0,0);
            });
            bar.addView(target,new LinearLayout.LayoutParams(0,-1,1));
        }
        add(s.root,bar,66,0);
    }
    void heading(LinearLayout p,String name,String en){
        LinearLayout h=stack(a,true);h.setBaselineAligned(false);
        stretch(h,title(name,colors.text));h.addView(label(en,colors.muted));
        add(p,h,-2,18);
        LinearLayout rule=stack(a,true);
        View accent=new View(a);accent.setBackgroundColor(colors.accent);rule.addView(accent,dp(a,32),-1);
        View rest=new View(a);rest.setBackgroundColor(colors.line);rule.addView(rest,new LinearLayout.LayoutParams(0,dp(a,1),1));
        add(p,rule,2,10);
    }
    void section(LinearLayout p,String name,int n){
        LinearLayout h=stack(a,true);h.setBackgroundColor(colors.section);
        View line=new View(a);line.setBackgroundColor(colors.accent);h.addView(line,dp(a,3),-1);
        TextView t=text(a,name,16,colors.text,true);pad(t,10,0);stretch(h,t);
        TextView amount=text(a,String.format(Locale.ROOT,"%02d",n),16,colors.muted,true);amount.setTypeface(a.getResources().getFont(R.font.bender));pad(amount,10,0);h.addView(amount);
        h.setMinimumHeight(dp(a,36));add(p,h,-2,17);
    }
    TextView row(LinearLayout p,String name,String subtitle,View.OnClickListener tap){
        LinearLayout box=stack(a,true);box.setMinimumHeight(dp(a,72));pad(box,0,12);
        LinearLayout description=stack(a,false);description.addView(text(a,name,16,colors.text,true));
        TextView desc=note(description,subtitle,3);stretch(box,description);
        if(tap!=null){
            box.addView(icon(R.drawable.i_next,colors.muted),dp(a,19),dp(a,19));press(box,tap);
        }
        add(p,box,-2,0);strip(p,colors.line,1,0);return desc;
    }
    void page(int pos){
        int from=tab;
        Surface old=surfaces.peekFirst();
        float origin=old==null||old.indicator==null||old.tabWidth()<=0?pos:
            tab+old.indicator.getTranslationX()/old.tabWidth();
        tab=pos;step=0;clear();
        Surface p=new Surface();header(p,false);p.content();nav(p,origin);
        if(pos==0)cover(p);
        LinearLayout body=group(p.body);
        body.setPadding(dp(a,gutter),0,dp(a,gutter),dp(a,26));
        if(pos<=1){
            LinearLayout slot=stack(a,false);body.addView(slot);
            p.bind(()->{
                if(slot.getTag()==draft)return;
                slot.setTag(draft);slot.removeAllViews();
                if(draft!=null)inviteCard(slot,draft,v->inbox());
            });
        }
        heading(body,new String[]{"附近博士","通讯录","交汇档案","个人终端"}[tab],
            new String[]{"NEARBY","CONTACTS","ENCOUNTERS","SETTINGS"}[tab]);
        if(pos==0)nearby(p,body);
        if(pos==1)talk.contacts(p,body);
        if(pos==2){
            LinearLayout records=stack(a,false);body.addView(records);
            p.bind(()->{
                if(Integer.valueOf(book.revision).equals(records.getTag()))return;
                records.setTag(book.revision);records.removeAllViews();archive(records);
            });
        }
        if(pos==3)personal(p,body);
        mount(p);if(from!=pos)enter(p.body,false,Integer.compare(pos,from));
    }
    void cover(Surface s){
        Art.BeaconArt art=new Art.BeaconArt(a,colors.dark);
        int height=Math.max(207,Math.min(272,(int)(a.getResources().getConfiguration().screenHeightDp*.29f)));
        add(s.body,art,height,0);
        LinearLayout fg=stack(a,false);pad(fg,gutter,18);art.addView(fg,-1,-1);
        LinearLayout headline=stack(a,true);
        View light=new View(a);headline.addView(light,dp(a,8),dp(a,8));
        TextView state=text(a,"",16,WHITE,true);pad(state,8,0);state.setMaxLines(2);
        state.setEllipsize(TextUtils.TruncateAt.END);stretch(headline,state);fg.addView(headline);
        add(fg,label("LOCAL SIGNAL",0xffc4d9d7),-2,4);
        LinearLayout count=stack(a,true);count.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout digits=stack(a,true);int[] shapes={R.drawable.n0,R.drawable.n1,R.drawable.n2,R.drawable.n3,R.drawable.n4,R.drawable.n5,R.drawable.n6,R.drawable.n7,R.drawable.n8,R.drawable.n9};
        count.addView(digits);TextView unit=text(a,"位博士",16,WHITE,true);pad(unit,9,0);count.addView(unit);
        fg.addView(count,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout buttons=stack(a,true);
        TextView mode=action("",0xff142426,MINT,v->modes());
        mode.setBackground(ripple(outline(0xff142426,0xff809995,dp(a,1))));
        Drawable arrow=a.getDrawable(R.drawable.i_next);arrow.setTint(MINT);arrow.setBounds(0,0,dp(a,16),dp(a,16));
        mode.setCompoundDrawables(null,null,arrow,null);mode.setCompoundDrawablePadding(dp(a,7));
        buttons.addView(mode);stretch(buttons,new View(a));
        TextView run=action("",MINT,INK,v->a.toggle());run.setMinWidth(dp(a,105));buttons.addView(run);
        add(fg,buttons,46,0);
        s.bind(()->{
            boolean started=Signal.instance!=null,active=Signal.live();
            art.live(active);
            String status=started||a.hint.isEmpty()?Signal.last:a.hint;
            if(!status.contentEquals(state.getText())||light.isSelected()!=active){
                state.setText(status);light.setSelected(active);
                light.setBackground(active?new ColorDrawable(MINT):outline(Color.TRANSPARENT,WHITE,dp(a,1)));
            }
            String countText=String.format(Locale.ROOT,"%02d",Signal.count());
            if(!countText.equals(digits.getTag())){
                digits.setTag(countText);digits.setContentDescription(String.valueOf(Signal.count()));digits.removeAllViews();
                int h=height<222?49:62;
                for(int i=0;i<countText.length();i++)
                    digits.addView(icon(shapes[countText.charAt(i)-'0'],WHITE),dp(a,h*79/100),dp(a,h));
                if(digits.isLaidOut())Motion.slide(digits,0,6,Motion.NORMAL);
            }
            mode.setText(Signal.modes[a.mode]);
            String title=started?(a.mode==1?"结束待命":"停止发现"):a.mode==1?"启动待命":"开启发现";
            run.setContentDescription(title);run.setText((started?"■  ":"▶  ")+title);
            if(run.isSelected()!=started){
                run.setSelected(started);run.setTextColor(started?WHITE:INK);
                run.setBackground(ripple(outline(started?0xff142426:MINT,started?0xff99b9b2:MINT,dp(a,1))));
            }
        });
    }
    void nearby(Surface p,LinearLayout pane){
        TextView launch=action("打开明日方舟",colors.command,WHITE,v->a.openGame());
        add(pane,launch,46,12);
        LinearLayout list=stack(a,false);add(pane,list,-2,0);
        final String[] prev={""};
        Set<Integer> visible=new HashSet<>();
        p.bind(()->{
            launch.setVisibility(a.mode==1?View.VISIBLE:View.GONE);
            launch.setText(Signal.instance==null?"启动待命并打开明日方舟":"打开明日方舟");
            StringBuilder key=new StringBuilder(Signal.last).append(a.mode).append(Signal.live());
            Courier link=Signal.social();
            if(link!=null){
                key.append(':').append(link.changes);
                for(Courier.Chat chat:link.chats)if(chat.rejected)key.append(chat.retryable());
            }
            java.util.List<Peers.Seen> peers=Signal.nearby();
            for(Peers.Seen item:peers)key.append('/').append(item.number).append(item.playing).append(item.quiet).append(item.port).append(item.route());
            if(prev[0].contentEquals(key))return;
            prev[0]=key.toString();list.removeAllViews();
            if(link!=null&&link.unread()>0){
                add(list,action("通讯动态  "+link.unread()+"   ·   查看",MINT,INK,v->page(1)),46,10);
            }
            if(link!=null&&!link.issue.isEmpty())note(list,link.issue,10);
            if(peers.isEmpty()){
                visible.clear();
                boolean running=Signal.instance!=null;
                String status=Signal.live()?"暂未发现附近的博士":!running?"附近发现已暂停":
                    a.mode==1?"等待明日方舟进入前台":"正在连接附近设备";
                if(running&&!Signal.live()&&Signal.last.contains("蓝牙"))status=Signal.last;
                ImageView radar=icon(R.drawable.i_radar,Signal.live()?colors.accent:colors.muted);
                radar.setScaleType(ImageView.ScaleType.FIT_CENTER);
                add(list,radar,36,26);
                TextView line=text(a,status,16,colors.text,true);line.setGravity(Gravity.CENTER);add(list,line,-2,12);
                TextView t=note(list,Signal.live()?"两台设备都开启发现后，信标会显示在这里。":
                    a.mode==1?"也可以从上方直接进入游戏。":"开启发现后，附近的博士也能发现你。",7);
                t.setGravity(Gravity.CENTER);
                LinearLayout actions=stack(a,true);actions.setGravity(Gravity.CENTER);
                if(Signal.discovering()){
                    actions.addView(action("重新扫描",MINT,INK,v->{Signal.rescan();toast(Signal.scanning());}));
                    actions.addView(new View(a),dp(a,8),1);
                }
                TextView setup=action(running?"通讯诊断":"终端设置",colors.surface,colors.text,v->{
                    if(running)diagnostics();else settings();
                });
                setup.setBackground(ripple(outline(colors.surface,colors.line,dp(a,1))));
                setup.setMinWidth(dp(a,108));actions.addView(setup);add(list,actions,46,18);
                return;
            }
            note(list,"游戏中 "+Signal.players()+" 位   ·   编号仅限本次发现",10);
            if(link!=null)talk.batch(list,link,peers);
            Set<Integer> next=new HashSet<>();
            for(Peers.Seen item:peers){
                next.add(item.number);
                LinearLayout r=stack(a,true);pad(r,12,12);r.setBackgroundColor(colors.surface);
                r.addView(new Art.Crest(a,item.number%4),dp(a,44),dp(a,44));
                LinearLayout info=stack(a,false);pad(info,11,0);
                Courier.Chat current=link==null?null:link.chat(item);
                info.addView(text(a,current!=null&&current.open()?current.name():"匿名博士 "+String.format(Locale.ROOT,"%02d",item.number),16,colors.text,true));
                note(info,(item.playing?"游戏中":"附近可见")+(item.aware!=null?" · "+item.route():"")+(item.quiet?"  ·  免打扰":""),4);stretch(r,info);
                String label=!item.reachable()?"仅发现":current==null||current.retryable()?item.action():current.status();
                TextView tag=text(a,label,12,colors.accent,true);
                if(item.reachable()&&link!=null)press(r,v->talk.select(link,item));
                tag.setBackgroundColor(item.reachable()?colors.chip:colors.section);
                if(!item.reachable())tag.setTextColor(colors.muted);
                tag.setMaxWidth(dp(a,102));pad(tag,8,5);r.addView(tag);add(list,r,-2,8);
                if(list.isShown()&&list.isLaidOut()&&!visible.contains(item.number))Motion.slide(r,0,9,Motion.EMPHASIS);
            }
            visible.clear();visible.addAll(next);
        });
    }
    void card(Book.Card card){
        if(card==null||!book.cards.contains(card))return;
        Surface s=panel("交汇详情");
        LinearLayout p=s.body;
        s.bind(()->{
            if(Integer.valueOf(book.revision).equals(p.getTag()))return;
            p.removeAllViews();p.setTag(book.revision);
            if(!book.cards.contains(card)){note(p,"已移除本机档案",12);return;}
            heading(p,card.name(),card.friend?"FRIEND":"CONTACT");
            note(p,card.role()+"   /   本机编号 "+card.number,12);
            row(p,"修改备注","仅自己可见",v->{
                Surface edit=panel("修改备注");
                EditText field=field(edit.body,"本机备注",card.alias,10);
                add(edit.body,action("保存备注",MINT,INK,w->{
                    card.alias=field.getText().toString().trim();book.save(card);
                    Courier link=Signal.social();if(link!=null)link.changes++;
                    a.getSystemService(android.view.inputmethod.InputMethodManager.class)
                        .hideSoftInputFromWindow(field.getWindowToken(),0);
                    pop();
                }),48,16);
            });
            Courier link=Signal.social();
            if(link!=null)for(Courier.Chat chat:link.chats)if(chat.open()&&chat.bond.card==card){
                row(p,"继续通讯","已连接 · 快捷短语与同盟邀请",v->talk.room(link,chat));break;
            }
            note(p,"再次建立附近通讯后可识别彼此。删除档案会停止识别。",12);
            row(p,"清除交汇日期","保留关系与备注",v->confirm(card,false));
            row(p,"移除本机档案","清除本机关系、备注及日期",v->confirm(card,true));
            section(p,"最近交汇",card.days.size());
            if(card.days.isEmpty())note(p,"暂无交汇日期",14);
            java.util.LinkedHashMap<String,Integer> days=new java.util.LinkedHashMap<>();
            for(String day:card.days)days.put(day,days.getOrDefault(day,0)+1);
            for(String day:days.keySet())row(p,day,"交汇 "+days.get(day)+" 次",null);
        });
    }
    void confirm(Book.Card card,boolean forget){
        Surface s=panel(forget?"移除本机档案":"清除交汇日期");
        note(s.body,forget?"移除后本机将无法识别这位博士，对方设备上的记录不受影响。":
            "仅清空本机已有日期。下次双方都开启记录并建立通讯时会重新记录。",12);
        talk.pair(s.body,"取消",v->pop(),forget?"确认移除":"确认清除",v->{
            if(forget){book.forget(card);pop();}
            else{card.days.clear();book.save(card);}
            pop();
        });
    }
    void archive(LinearLayout p){
        int total=0,again=0;
        for(Book.Card card:book.cards){total+=card.days.size();if(card.days.size()>1)again++;}
        LinearLayout panel=stack(a,true);panel.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff121d1e,0xff20403d}));
        for(int i=0;i<2;i++){
            if(i==1){View mid=new View(a);mid.setBackgroundColor(0xff678880);panel.addView(mid,1,dp(a,60));}
            LinearLayout stat=stack(a,false);pad(stat,18,0);stat.addView(text(a,i==0?"累计交汇":"再次相遇",12,WHITE,true));
            LinearLayout metric=stack(a,true);
            TextView value=text(a,Integer.toString(i==0?total:again),30,MINT,true);
            value.setTypeface(a.getResources().getFont(R.font.bender));metric.addView(value);
            metric.addView(text(a,i==0?"  次":"  位",14,WHITE,false));
            add(stat,metric,-2,5);stretch(panel,stat);
        }
        add(p,panel,99,15);
        note(p,"双方同意后记录。每次重新建立通讯计一次，仅在本机保留每位最近 50 次的日期。",12);
        TextView control=action(book.recording()?"暂停记录":"恢复记录",book.recording()?colors.command:MINT,book.recording()?WHITE:INK,v->{book.toggle();refresh();});
        LinearLayout toggles=stack(a,true);
        TextView setting=text(a,book.recording()?"已开启交汇记录":"已暂停交汇记录",16,colors.text,true);
        stretch(toggles,setting);toggles.addView(control);add(p,toggles,46,14);
        note(p,"下次建立通讯时生效。任一方暂停，双方都不新增日期，已有好友仍可识别。",9);
        section(p,"本机档案",book.cards.size());
        if(book.cards.isEmpty()){
            note(p,"暂无交汇记录。在临时通讯中选择「仅记录交汇」或「添加好友」。",18);
            add(p,action("去附近选择博士",MINT,INK,v->page(0)),48,18);
        }
        java.util.List<Book.Card> ordered=new ArrayList<>(book.cards);
        ordered.sort((x,y)->(y.days.isEmpty()?"":y.latest()).compareTo(x.days.isEmpty()?"":x.latest()));
        for(Book.Card card:ordered)
            row(p,card.name()+"   /   "+card.role(),card.latest()+"   ·   "+card.days.size()+" 次",v->card(card));
    }
    void profile(LinearLayout p,boolean interactive){
        FrameLayout f=new FrameLayout(a);f.addView(new Art.Pattern(a,0),-1,-1);
        LinearLayout wrap=stack(a,true);pad(wrap,16,0);f.addView(wrap,-1,-1);
        wrap.addView(icon(R.drawable.signal_mono,MINT),dp(a,52),dp(a,52));
        LinearLayout info=stack(a,false);pad(info,12,0);info.addView(label("BEACON / "+local,MINT));
        add(info,title(prefs.getString("name","匿名博士"),WHITE),-2,6);
        add(info,text(a,prefs.getString("bio","随时欢迎组队"),12,0xffd3e0dd,false),-2,5);stretch(wrap,info);
        if(interactive){wrap.addView(icon(R.drawable.i_next,WHITE),dp(a,20),dp(a,20));press(f,v->edit());}
        add(p,f,-2,15);f.setMinimumHeight(dp(a,132));
    }
    void edit(){
        Surface s=panel("编辑名片");
        note(s.body,"资料仅保存在本机，不会随蓝牙广播。",0);
        EditText name=field(s.body,"博士代号",prefs.getString("name","匿名博士"),12);
        EditText bio=field(s.body,"个人简介",prefs.getString("bio","随时欢迎组队"),28);
        add(s.body,action("保存名片",MINT,INK,v->{
            String n=name.getText().toString().trim();
            if(n.isEmpty()){name.setError("请输入代号");return;}
            prefs.edit().putString("name",n).putString("bio",bio.getText().toString().trim()).apply();
            a.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(),0);
            page(3);
        }),48,20);
    }
    EditText field(LinearLayout p,String label,String value,int limit){
        note(p,label,18);EditText e=new EditText(a);e.setSingleLine();e.setHint(label);
        e.setTextSize(16);e.setBackgroundColor(colors.surface);e.setTextColor(colors.text);e.setHintTextColor(colors.muted);pad(e,12,0);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});e.setText(value);add(p,e,50,7);return e;
    }
    void personal(Surface s,LinearLayout p){
        profile(p,true);
        row(p,"查看名片","预览本机资料",v->{Surface card=panel("名片预览");profile(card.body,false);Role.show(card.body,Role.saved(a));note(card.body,"本地编号仅用于本机展示。",14);});
        Role r=Role.saved(a);
        row(p,"游戏角色",r.valid()?r.name+"  /  LV "+r.level:"未关联 · 可从游戏主页截图识别",v->Role.page(this));
        section(p,"运行与隐私",10);common(s,p);
        row(p,"终端设置","通知、悬浮窗与诊断",v->settings());
    }
    void common(Surface s,LinearLayout p){
        toggleRow(s,p,"附近发现",()->Signal.instance!=null,()->Signal.instance!=null?Signal.last:"已停止广播与搜寻",a::toggle);
        toggleRow(s,p,"免打扰",book::quiet,()->book.quiet()?"收到申请后，同意才可交流或接收邀请":"允许直接交流和邀请。开启会结束当前通讯",()->{
            book.setQuiet(!book.quiet());refresh();
            toast(book.quiet()?"已开启免打扰，新通讯需先申请":"已允许直接交流和邀请");
        });
        TextView radius=row(p,"发现范围","",v->rangeSettings());
        TextView power=row(p,"功耗模式","",v->powerSettings());
        TextView aware=row(p,"Wi-Fi Aware 发现与通讯","",v->awareSettings());
        TextView health=row(p,"通讯诊断","",v->diagnostics());
        TextView alerts=row(p,"弹窗提醒","",v->alertSettings());
        s.bind(()->{
            radius.setText(Peers.ranges[Signal.range(a)]+"  ·  蓝牙信号筛选");
            aware.setText(Signal.awareStatus(a));
            health.setText(Signal.live()?"附近 "+Signal.count()+" 位  ·  查看通道与回执":"查看发现、连接与游戏识别");
            power.setText(ScanPolicy.names[Signal.power(a)]+"  ·  "+Signal.scanning());
            boolean found=Alerts.enabled(a,Alerts.FOUND),invite=Alerts.enabled(a,Alerts.INVITE);
            alerts.setText(found?(invite?"发现博士、收到邀请":"仅发现博士"):(invite?"仅收到邀请":"已全部关闭"));
        });
        row(p,"外观主题",Palette.names[Palette.choice(a,false)]+"  ·  悬浮窗"+Palette.names[Palette.choice(a,true)],v->appearance());
        TextView mode=row(p,"运行模式","",v->modes());
        row(p,"权限配置","附近设备、使用情况访问、悬浮窗",v->permissions());
        s.bind(()->mode.setText(Signal.modes[a.mode]));
    }
    void toggleRow(Surface s,LinearLayout p,String title,java.util.function.BooleanSupplier enabled,
                   java.util.function.Supplier<String> summary,Runnable tap){
        LinearLayout line=stack(a,true);line.setMinimumHeight(dp(a,72));pad(line,0,8);
        LinearLayout info=stack(a,false);info.addView(text(a,title,16,colors.text,true));
        TextView desc=note(info,"",3);stretch(line,info);
        FrameLayout track=new FrameLayout(a);View block=new View(a);
        track.addView(block,new FrameLayout.LayoutParams(dp(a,18),dp(a,18),Gravity.CENTER_VERTICAL));
        line.addView(track,dp(a,44),dp(a,24));press(line,v->tap.run());p.addView(line);strip(p,colors.line,1,0);
        s.bind(()->{
            boolean on=enabled.getAsBoolean();
            desc.setText(summary.get());
            line.setSelected(on);line.setContentDescription(title+(on?"已开启":"已关闭")+"，"+desc.getText());
            if(Boolean.valueOf(on).equals(track.getTag()))return;
            track.setTag(on);
            track.setBackgroundColor(on?BLUE:0xff6e7574);block.setBackgroundColor(on?INK:WHITE);
            int x=dp(a,on?23:3);
            Motion.move(block,block.isLaidOut()?block.getTranslationX():x,x,Motion.QUICK);
        });
    }
    void settings(){
        Surface s=panel("终端设置");LinearLayout p=s.body;common(s,p);
        section(p,"游戏悬浮窗",2);
        TextView pin=row(p,"临时显示 10 分钟","",v->{
            if(!Settings.canDrawOverlays(a)){a.special(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);return;}
            if(Signal.instance==null){toast("请先开启附近发现或启动待命");return;}
            Signal.instance.togglePin();refresh();
        });
        s.bind(()->pin.setText(Signal.instance!=null&&Signal.instance.pinned()?"正在跨应用显示 · 点击取消":"服务运行时可用，锁屏后取消"));
        row(p,"邀请收件箱","查看收到的邀请或粘贴游戏邀请",v->inbox());
        section(p,"测试与诊断",2);
        row(p,"悬浮窗诊断","查看游戏识别和窗口挂载情况",v->a.diagnostics());
        row(p,"横屏悬浮窗测试","使用示例验证同盟密钥解析",v->{
            if(!Settings.canDrawOverlays(a)){a.special(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);return;}
            if(Signal.instance!=null&&Signal.instance.pinned())Signal.instance.togglePin();
            a.startActivity(new Intent(a,Range.class));
        });
        note(p,"卫戍信标  /  0.24    ·    非官方同人应用",21);
    }
    void permissions(){
        Surface s=panel("权限配置");note(s.body,"点击对应项目配置系统权限，可随时撤回。",0);grants(s,s.body,true);
    }
    void grants(Surface s,LinearLayout p,boolean all){
        grant(s,p,"附近设备","通过蓝牙发现附近的博士",v->a.requestNearby(),()->Signal.allowed(a));
        if(all||choice==1)grant(s,p,"使用情况访问","识别游戏前台，允许后可广播游戏状态",v->a.special(Settings.ACTION_USAGE_ACCESS_SETTINGS),()->Game.allowed(a));
        grant(s,p,"游戏悬浮窗","在游戏上方查看信标、解析邀请",v->a.special(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),()->Settings.canDrawOverlays(a));
        if(Build.VERSION.SDK_INT>=33)grant(s,p,"运行通知","在通知栏停止发现或临时显示",v->{
            if(a.granted(Manifest.permission.POST_NOTIFICATIONS))a.details();
            else a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},102);
        },()->a.granted(Manifest.permission.POST_NOTIFICATIONS));
    }
    void grant(Surface s,LinearLayout p,String title,String sub,View.OnClickListener tap,java.util.function.BooleanSupplier allowed){
        LinearLayout r=stack(a,true);r.setMinimumHeight(dp(a,70));pad(r,0,10);LinearLayout info=stack(a,false);info.addView(text(a,title,16,colors.text,true));note(info,sub,3);stretch(r,info);
        TextView state=text(a,"",12,colors.muted,true);state.setPadding(dp(a,10),0,0,0);r.addView(state);
        s.bind(()->{boolean ok=allowed.getAsBoolean();state.setText(ok?"已允许":"去授权  ›");state.setTextColor(ok?colors.accent:colors.link);});
        press(r,tap);p.addView(r);strip(p,colors.line,1,0);
    }
    void alertSettings(){
        Surface s=panel("弹窗提醒");
        toggleRow(s,s.body,"发现博士",()->Alerts.enabled(a,Alerts.FOUND),
            ()->"发现新博士时提醒，短时间内合并显示",()->{Alerts.toggle(a,Alerts.FOUND);refresh();});
        toggleRow(s,s.body,"收到邀请",()->Alerts.enabled(a,Alerts.INVITE),
            ()->"收到同盟邀请时提醒，不显示密钥",()->{Alerts.toggle(a,Alerts.INVITE);refresh();});
        note(s.body,"轻点弹窗查看详情，点 × 可提前关闭。后台通知受系统通知权限和设置影响。关闭弹窗不影响发现、收件箱和未读标记。",16);
        note(s.body,"免打扰单独控制通讯申请，不会更改这两个开关。",12);
    }
    void diagnostics(){
        Surface s=panel("通讯诊断");
        LinearLayout p=s.body;
        heading(p,"附近发现","DISCOVERY");
        TextView overview=text(a,"",16,colors.link,true);add(p,overview,-2,12);
        TextView ble=row(p,"蓝牙","",null);
        TextView aware=row(p,"Wi-Fi Aware","",v->awareSettings());
        TextView game=row(p,"游戏与悬浮窗","",v->a.diagnostics());
        TextView hint=note(p,"",12);
        TextView scan=action("",MINT,INK,v->{
            Signal active=Signal.instance;
            if(active==null){a.toggle();return;}
            if(active.canOverride()){active.toggleTemporary();refresh();return;}
            if(!Signal.discovering()){toast(Signal.last);return;}
            Signal.rescan();toast(Signal.scanning());
        });
        add(p,scan,46,12);
        heading(p,"当前通讯","LINKS");
        TextView links=note(p,"",12);
        links.setTextColor(colors.text);links.setTextSize(14);
        TextView timing=note(p,"建连统计至身份核对完成。回执是最近一条消息从发送到对方确认的往返耗时。",8);
        heading(p,"最近事件","LOCAL");
        TextView history=note(p,"",12);history.setTextColor(colors.text);
        add(p,action("清除事件",colors.surface,colors.text,v->{
            Courier link=Signal.social();if(link!=null)link.clearHistory();refresh();
        }),44,12);
        note(p,"只在本机保留本次发现最近 5 条连接事件，不含通讯内容、玩家标识和房间码。",10);
        s.bind(()->{
            Signal active=Signal.instance;
            Courier link=Signal.social();
            int both=0,wifi=0,bluetooth=0;
            for(Peers.Seen peer:Signal.nearby()){
                if(peer.ble)bluetooth++;
                if(peer.aware!=null){wifi++;if(peer.ble)both++;}
            }
            overview.setText("附近 "+Signal.count()+" 位  ·  蓝牙 "+bluetooth+"  /  Wi-Fi "+wifi+"  /  双通道 "+both);
            String radio=Signal.bluetooth(a);
            ble.setText(radio+(Signal.discovering()?"\n"+Signal.powerDetail():""));
            aware.setText(Signal.awareStatus(a));
            game.setText(Signal.gameStatus()+"  ·  "+(Settings.canDrawOverlays(a)?"悬浮窗已授权":"未授权悬浮窗"));
            boolean manual=active!=null&&active.canOverride();
            scan.setText(active==null?(a.mode==1?"启动待命":"开启发现"):manual?
                active.temporary()?"结束临时发现":"临时发现 10 分钟":"重新扫描");
            scan.setVisibility(active==null||manual||Signal.discovering()?View.VISIBLE:View.GONE);
            String tip=active==null?"开启后可查看实时连接状态。":manual?
                active.temporary()?"当前可被附近玩家发现。锁屏或到期后恢复待命。":"游戏空间未识别时，可手动开启附近发现和悬浮窗。锁屏即结束，不广播游戏中状态。":
                !Signal.live()?Signal.last:Signal.count()==0?"请确认对方也已开启附近发现。":"双通道的博士只计入附近人数一次。";
            if(link!=null&&!link.issue.isEmpty())tip=link.issue;
            hint.setText(tip);
            StringBuilder list=new StringBuilder();
            if(link!=null)for(Courier.Chat c:link.chats)if(!c.closed){
                if(list.length()>0)list.append("\n");
                list.append(c.route()).append("  ·  ").append(c.open()?c.stats.summary():c.status());
            }
            timing.setVisibility(list.length()>0?View.VISIBLE:View.GONE);
            links.setText(list.length()>0?list.toString():"暂无进行中的通讯");
            history.setText(link==null?"尚无通讯记录":link.history());
        });
    }
    void awareSettings(){
        Surface s=panel("Wi-Fi Aware 发现与通讯");
        LinearLayout p=s.body;
        heading(p,"设备检测","WI-FI AWARE");
        TextView device=text(a,"",16,colors.link,true);add(p,device,-2,12);
        TextView status=note(p,"",6);
        s.bind(()->{
            device.setText(Aware.capability(a));
            status.setText(Aware.supported(a)?Signal.awareStatus(a):"继续使用蓝牙，邀请和快捷交流仍可用。");
        });
        if(Aware.supported(a)){
            toggleRow(s,p,"辅助发现",()->Aware.enabled(a),
                ()->"需要附近 Wi-Fi 设备权限，开启可能增加耗电",()->{
                    if(Aware.enabled(a))Aware.enable(a,false);
                    else if(Aware.granted(a))Aware.enable(a,true);
                    else a.requestPermissions(new String[]{android.Manifest.permission.NEARBY_WIFI_DEVICES},102);
                    refresh();
                });
            toggleRow(s,p,"Wi-Fi 直连通讯",()->Aware.direct(a),
                ()->!Aware.enabled(a)?"请先开启辅助发现":Aware.direct(a)?"已允许在蓝牙范围外显示并联系博士":"双方开启后可在蓝牙范围外通讯",()->{
                    if(!Aware.enabled(a)){toast("请先开启辅助发现");return;}
                    Aware.toggleDirect(a);refresh();
                });
            toggleRow(s,p,"优先使用 Wi-Fi",()->Aware.prefer(a),
                ()->!Aware.direct(a)?"需先开启直连通讯":Aware.prefer(a)?"新会话优先直连，建链失败时尝试蓝牙":"双通道可用时优先蓝牙",()->{
                    if(!Aware.direct(a)){toast("请先开启 Wi-Fi 直连通讯");return;}
                    Signal.state(a).edit().putBoolean("preferAware",!Aware.prefer(a)).apply();refresh();
                });
            TextView permission=row(p,"附近 Wi-Fi 设备","",null);
            s.bind(()->permission.setText(Aware.granted(a)?"已允许":"未授权 · 开启辅助发现时申请"));
        }
        heading(p,"发现方式","DISCOVERY");
        row(p,"辅助搜寻","双方开启后，收到辅助信号可短时加快蓝牙扫描。无需连接同一个热点。",null);
        row(p,"直连通讯","双方开启直连时，同一位博士只显示一次。默认优先蓝牙。通讯页标有 WI-FI AWARE 时，表示正在使用直连。",null);
        row(p,"自动暂停","锁屏、节能、关闭直连或系统不可用时会断开 Wi-Fi 会话。蓝牙按原运行模式工作。",null);
        note(p,"仅支持 Android 13 及以上的兼容设备。直连会广播临时标识、游戏和免打扰状态，不广播昵称、UID 或房间码。无需连接同一热点。",16);
    }
    void powerSettings(){
        Surface s=panel("功耗模式");
        heading(s.body,"当前扫描状态","BLE");
        TextView state=text(a,"",16,colors.link,true);
        add(s.body,state,-2,12);
        s.bind(()->state.setText(Signal.powerDetail()));
        String[] hints={"低功耗扫描，适合全天发现，可能稍晚发现队友",
            "开始时快速搜寻 12 秒，无人满 1 分钟后节能",
            "开始时快速搜寻 30 秒，无人时仍常规扫描"};
        options(s.body,Signal.power(a),ScanPolicy.names,hints,i->{
            Signal.state(a).edit().putInt("power",i).apply();
            Signal.refreshPower();pop();toast("已选择"+ScanPolicy.names[i]+"模式");
        });
        heading(s.body,"自动调节","AUTO");
        toggleRow(s,s.body,"低电量自动节能",()->Signal.autoSave(a),
            ()->"电量低于 20% 时启用，接入电源或回升至 25% 时恢复",()->{
                Signal.state(a).edit().putBoolean("autoSave",!Signal.autoSave(a)).apply();
                Signal.refreshPower();refresh();
            });
        note(s.body,"锁屏时降为低功耗扫描。「仅游戏期间」会停止发现。解锁后，重新扫描或核对信标可短暂加速。",16);
        note(s.body,"切换功耗模式不会改变发现范围，也不会中断已有通讯。",10);
    }
    void rangeSettings(){
        Surface s=panel("发现范围");
        note(s.body,"仅调节蓝牙广播和信号筛选。Wi-Fi 直连不受此范围限制。",0);
        String[] hints={"降低广播功率，仅显示信号较强的博士","中等广播功率，过滤很弱的信号","提高广播功率，显示所有收到的有效信标"};
        options(s.body,Signal.range(a),Peers.ranges,hints,i->{
            Signal.state(a).edit().putInt("range",i).apply();pop();toast("发现范围已切换至"+Peers.ranges[i]);
        });
        note(s.body,"距离受手机、遮挡和干扰影响。双方用相同档位更容易相互发现。广域可能增加耗电。",15);
    }
    void appearance(){
        boolean fromSettings=surfaces.size()>1;
        Surface s=panel("外观主题");
        themeOptions(s.body,false,fromSettings);
        themeOptions(s.body,true,fromSettings);
        note(s.body,"拖动信标可自由放置。拖到左右边缘松手才会缩小，拖离边缘恢复。橙色表示有未读通讯。",16);
    }
    void themeOptions(LinearLayout p,boolean overlay,boolean fromSettings){
        heading(p,overlay?"游戏悬浮窗":"主界面",overlay?"OVERLAY":"TERMINAL");
        int selected=Palette.choice(a,overlay);
        for(int i=0;i<(overlay?4:3);i++){
            int mode=i;
            boolean on=selected==mode;
            LinearLayout line=stack(a,true);line.setMinimumHeight(dp(a,54));pad(line,8,0);
            stretch(line,text(a,Palette.names[i],16,on?colors.accent:colors.text,true));
            if(on){TextView mark=text(a,"已选",12,colors.accent,true);pad(mark,12,0);line.addView(mark);}
            FrameLayout square=new FrameLayout(a);
            square.setBackground(outline(colors.canvas,on?colors.accent:colors.muted,dp(a,2)));
            if(on){View fill=new View(a);fill.setBackgroundColor(colors.accent);square.addView(fill,new FrameLayout.LayoutParams(dp(a,10),dp(a,10),Gravity.CENTER));}
            line.addView(square,dp(a,20),dp(a,20));line.setSelected(on);
            press(line,v->{
                if(on)return;
                Palette.choose(a,overlay,mode);
                int scrollY=surfaces.getLast().scroll.getScrollY();
                a.applyAppearance();
                Terminal next=new Terminal(a);next.draft=draft;a.ui=next;
                next.page(tab);
                if(fromSettings)next.settings();
                next.appearance();
                ScrollView view=next.surfaces.getLast().scroll;
                view.post(()->view.scrollTo(0,scrollY));
            });
            add(p,line,-2,0);strip(p,colors.line,1,0);
        }
    }
    void modes(){
        Surface s=panel("运行模式");note(s.body,"选择后立即生效。停止期间切换模式不会自动启动。",0);
        options(s.body,a.mode,i->{a.change(i);pop();});
    }
    void options(LinearLayout dest,int selected,java.util.function.IntConsumer callback){
        options(dest,selected,Signal.modes,subtitles,callback);
    }
    void options(LinearLayout dest,int selected,String[] labels,String[] hints,java.util.function.IntConsumer callback){
        LinearLayout list=stack(a,false);add(dest,list,-2,6);
        for(int i=0;i<3;i++){
            final int index=i;boolean on=i==selected;
            LinearLayout r=stack(a,true);r.setMinimumHeight(dp(a,76));
            if(on){View line=new View(a);line.setBackgroundColor(BLUE);r.addView(line,dp(a,4),-1);}
            LinearLayout info=stack(a,false);info.setPadding(on?dp(a,10):0,dp(a,12),dp(a,6),dp(a,12));
            info.addView(text(a,labels[i],16,colors.text,true));note(info,hints[i],3);stretch(r,info);
            if(on){TextView label=text(a,"已选",12,colors.link,true);pad(label,10,0);r.addView(label);}
            FrameLayout square=new FrameLayout(a);
            square.setBackground(outline(colors.canvas,on?colors.link:0xff728281,dp(a,2)));
            if(on){View fill=new View(a);fill.setBackgroundColor(BLUE);square.addView(fill,new FrameLayout.LayoutParams(dp(a,10),dp(a,10),Gravity.CENTER));}
            r.addView(square,dp(a,22),dp(a,22));r.setSelected(on);r.setContentDescription(labels[i]+(on?"，已选":""));
            press(r,v->callback.accept(index));add(list,r,-2,0);strip(list,colors.line,1,0);
        }
    }
    void intro(int stage){
        step=stage;clear();boolean first=step==1;
        Surface p=new Surface();header(p,true);p.content();
        Art.BeaconArt art=new Art.BeaconArt(a,colors.dark);art.live(true);
        int height=a.getResources().getConfiguration().screenHeightDp;
        add(p.body,art,height<700?125:Math.min(205,height/4),0);
        LinearLayout top=stack(a,false);pad(top,gutter,16);art.addView(top,-1,-1);
        top.addView(text(a,"◆  匿名博士",16,WHITE,true));top.addView(new View(a),new LinearLayout.LayoutParams(-1,0,1));
        top.addView(label("BEACON / "+local,MINT));add(top,title("欢迎接入，博士",WHITE),-2,5);
        LinearLayout body=group(p.body),head=stack(a,true);
        stretch(head,title(first?"选择运行模式":"权限配置",colors.text));
        TextView pos=text(a,first?"01  /  02":"02  /  02",16,colors.muted,true);pos.setTypeface(a.getResources().getFont(R.font.bender));head.addView(pos);add(body,head,-2,18);
        LinearLayout track=stack(a,true);
        for(int i=0;i<2;i++){
            if(i>0)track.addView(new View(a),dp(a,4),1);
            View line=new View(a);line.setBackgroundColor(i<step?BLUE:colors.line);track.addView(line,new LinearLayout.LayoutParams(0,-1,1));
        }
        add(body,track,3,13);
        if(first){
            note(body,"无需注册，使用匿名身份即可开始。之后可在「我的」中修改名片与运行模式。",14);
            LinearLayout picks=stack(a,false);body.addView(picks);
            TextView hint=note(body,"",11);
            class Select implements java.util.function.IntConsumer {
                public void accept(int index){
                    choice=index;picks.removeAllViews();options(picks,index,this);
                    hint.setText(new String[]{"由你决定何时开启和停止附近发现。","需要使用情况访问权限，进入游戏时自动发现。","离开游戏后仍对附近玩家可见，可随时停止。"}[index]);
                }
            }
            new Select().accept(choice);
        }else{
            note(body,"当前为「"+Signal.modes[choice]+"」。点击下方项目按需授权，之后也能在设置中修改。",12);
            grants(p,body,false);
            TextView status=note(body,"",10);
            p.bind(()->status.setText(!Signal.allowed(a)?"未允许附近设备，进入首页后发现保持关闭。":choice==1&&!Game.allowed(a)?"需要使用情况访问才能启动待命。":choice==0?"进入首页后，点「开启发现」开始搜寻。":choice==1?"进入首页后开始待命。":"进入首页后自动开启发现。"));
        }
        add(body,new View(a),12,0);
        LinearLayout foot=stack(a,true);pad(foot,gutter,14);
        foot.addView(action(first?"跳过":"上一步",colors.secondary,colors.text,v->{if(first)finishIntro(true);else intro(1);}),dp(a,94),dp(a,48));
        foot.addView(new View(a),dp(a,10),1);stretch(foot,action(first?"下一步":"进入首页",MINT,INK,v->{if(first)intro(2);else finishIntro(false);}));
        add(p.root,foot,-2,0);mount(p);enter(body,false,first?-1:1);
    }
    void finishIntro(boolean skip){
        if(skip)choice=0;
        prefs.edit().putBoolean("joined",true).apply();a.change(choice);
        page(0);
        if(!skip&&choice!=0&&Signal.allowed(a)&&(choice!=1||Game.allowed(a))&&Signal.instance==null)a.startSignal();
    }
    void toast(String s){Toast.makeText(a,s,Toast.LENGTH_SHORT).show();}
    void inviteCard(LinearLayout p,Invite x,View.OnClickListener tap){
        inviteCard(p,x,"本机导入",tap);
    }
    void inviteCard(LinearLayout p,Invite x,String origin,View.OnClickListener tap){
        FrameLayout f=new FrameLayout(a);f.addView(new Art.Pattern(a,1),-1,-1);
        LinearLayout row=stack(a,true);f.addView(row,-1,-1);
        View line=new View(a);line.setBackgroundColor(x.color());row.addView(line,dp(a,3),-1);
        int mark=x.difficulty.equals("标准模拟")?R.drawable.grade0:x.difficulty.equals("险境模拟")?R.drawable.grade1:x.difficulty.equals("绝境模拟")?R.drawable.grade2:x.difficulty.equals("终极模拟")?R.drawable.grade3:R.drawable.i_copy;
        ImageView badge=new ImageView(a);badge.setImageResource(mark);if(mark==R.drawable.i_copy)badge.setColorFilter(WHITE);
        pad(badge,11,11);row.addView(badge,dp(a,66),dp(a,66));
        LinearLayout info=stack(a,false);TextView title=text(a,x.difficulty,16,x.color(),true);
        title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);info.addView(title);add(info,text(a,origin+" · 同盟邀请",12,WHITE,false),-2,5);stretch(row,info);
        if(tap!=null){row.addView(icon(R.drawable.i_next,WHITE),dp(a,24),dp(a,24));press(f,tap);}
        row.setPadding(0,0,dp(a,14),0);add(p,f,80,16);
    }
    Invite pasteInvite(){
            ClipData clip;
            try{clip=a.getSystemService(ClipboardManager.class).getPrimaryClip();}
            catch(SecurityException ex){toast("系统未允许读取剪贴板");return null;}
            CharSequence text=clip!=null&&clip.getItemCount()==1?clip.getItemAt(0).getText():null;
            Invite parsed=text==null||text.length()>320?null:Invite.parse(text.toString());
            if(parsed==null){toast("请复制一条有效的同盟邀请或密钥");return null;}
            return parsed;
    }
    void inbox(){
        Surface s=panel("邀请收件箱");LinearLayout body=s.body;
        LinearLayout received=stack(a,false);body.addView(received);
        s.bind(()->{
            Courier link=Signal.social();
            String key=link==null?"off":System.identityHashCode(link)+"/"+link.changes;
            if(key.equals(received.getTag()))return;
            received.setTag(key);received.removeAllViews();
            if(link!=null)for(Courier.Chat chat:link.chats)for(int i=chat.log.size()-1;i>=0;i--){
                Courier.Item message=chat.log.get(i);
                if(!message.mine&&message.invite!=null)
                    inviteCard(received,message.invite,chat.name(),v->{message.viewed=true;link.changes++;talk.detail(message.invite);});
            }
        });
        note(body,"粘贴游戏内复制的同盟邀请，核对难度和密钥。仅在你点击粘贴时读取剪贴板。",12);
        LinearLayout result=stack(a,false);body.addView(result);
        Runnable draw=()->{
            result.removeAllViews();
            if(draft==null){
                TextView empty=text(a,"暂无本机导入",16,colors.muted,true);empty.setGravity(Gravity.CENTER);add(result,empty,86,4);
            }else{
                inviteCard(result,draft,null);
                add(result,action("选择博士发送",MINT,INK,v->talk.recipients()),48,12);
                row(result,"同盟密钥",draft.key,null);
                row(result,"邀请原文",draft.raw,null);
                add(result,action("复制完整邀请",MINT,INK,v->copy(draft.raw)),48,16);
                add(result,action("仅复制密钥",colors.secondary,colors.text,v->copy(draft.key)),48,8);
            }
        };
        draw.run();
        add(body,action("粘贴并解析邀请",colors.command,WHITE,v->{
            Invite parsed=pasteInvite();
            if(parsed==null)return;
            draft=parsed;draw.run();refresh();enter(result,true,1);
        }),48,10);
        TextView clear=action("清除本次邀请",colors.canvas,colors.muted,v->{draft=null;draw.run();refresh();});add(body,clear,46,6);s.bind(()->clear.setVisibility(draft==null?View.GONE:View.VISIBLE));
        note(body,"邀请仅在本机临时保留。对方开启免打扰时需先申请。",8);
    }
    void copy(String value){
        a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("同盟邀请",value));
        toast("已复制");
    }
}
