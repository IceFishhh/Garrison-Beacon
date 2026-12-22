package fan.beacon;

import android.animation.*;
import android.view.*;
import android.view.animation.PathInterpolator;
import static fan.beacon.Ui.*;

final class Motion {
    private static final PathInterpolator IN=new PathInterpolator(.2f,0f,0f,1f);
    private static final PathInterpolator OUT=new PathInterpolator(.3f,0f,1f,1f);
    static final int QUICK=120, NORMAL=190, EMPHASIS=250;

    static boolean enabled(){return ValueAnimator.areAnimatorsEnabled();}

    static void touch(View v){
        if(!enabled())return;
        StateListAnimator states=new StateListAnimator();
        states.addState(new int[]{android.R.attr.state_pressed},scale(v,.974f,80));
        states.addState(new int[]{},scale(v,1f,QUICK));
        v.setStateListAnimator(states);
    }
    private static Animator scale(View v,float end,int ms){
        ObjectAnimator a=ObjectAnimator.ofPropertyValuesHolder(v,
            PropertyValuesHolder.ofFloat(View.SCALE_X,end),PropertyValuesHolder.ofFloat(View.SCALE_Y,end));
        a.setInterpolator(IN);a.setDuration(ms);return a;
    }
    static void slide(View v,int x,int y,int ms){
        v.animate().cancel();
        boolean animate=enabled();
        v.setAlpha(animate?.56f:1f);
        v.setTranslationX(animate?dp(v.getContext(),x):0);
        v.setTranslationY(animate?dp(v.getContext(),y):0);
        if(animate)v.animate().translationX(0).translationY(0).alpha(1).setDuration(ms).setInterpolator(IN).start();
    }
    static void move(View v,float start,float end,int ms){
        v.animate().cancel();
        if(!enabled()||start==end){v.setTranslationX(end);return;}
        v.setTranslationX(start);
        v.animate().translationX(end).setInterpolator(IN).setDuration(ms).start();
    }
    static void dismiss(View v,Runnable done){
        v.animate().cancel();
        if(!enabled()){done.run();return;}
        v.animate().alpha(0).translationY(-dp(v.getContext(),12)).setDuration(QUICK)
            .setInterpolator(OUT).withEndAction(done).start();
    }
    static void resetPanel(View root){
        root.animate().cancel();
        root.setAlpha(1);root.setScaleX(1);root.setScaleY(1);
    }
    static void panel(View root,float x,float y,Runnable collapse){
        boolean opening=collapse==null;
        if(!enabled()){if(!opening)collapse.run();return;}
        root.animate().cancel();
        root.setPivotX(x);root.setPivotY(y);
        if(opening){
            root.setScaleX(.88f);root.setScaleY(.88f);root.setAlpha(.4f);
            root.animate().scaleX(1).scaleY(1).alpha(1).setDuration(NORMAL).setInterpolator(IN).start();
        }else{
            root.animate().scaleX(.88f).scaleY(.88f).alpha(.16f).setDuration(QUICK)
                .setInterpolator(OUT).withEndAction(collapse).start();
        }
    }
    // Each surface observes the newest message independently, including a fast
    // ACK arriving between two refreshes. Never animate a historical receipt.
    static final class Messages {
        private Courier.Item last;
        private boolean delivered;
        void watch(Courier.Chat chat){
            last=chat.log.isEmpty()?null:chat.log.get(chat.log.size()-1);
            delivered=last!=null&&last.delivered();
        }
        void show(Courier.Item item,View row){
            if(item.delivered()&&(last!=item||!delivered))slide(row,-9,0,EMPHASIS);
            else if(item!=last)slide(row,0,7,NORMAL);
            last=item;delivered=item.delivered();
        }
    }
}
