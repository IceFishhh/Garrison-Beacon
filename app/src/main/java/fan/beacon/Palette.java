package fan.beacon;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

// One immutable palette per surface. The service and activity can use different themes.
final class Palette {
    static final int NIGHT=0, DAY=1, SYSTEM=2, MATCH_APP=3;
    static final String[] names={"深色","浅色","跟随系统","跟随主界面"};
    private static final Palette LIGHT=new Palette(false), DARK=new Palette(true);
    final boolean dark;
    final int canvas,bar,surface,text,muted,line,section,chip,accent,secondary,link,command;
    private Palette(boolean dark){
        this.dark=dark;
        canvas=dark?0xff10191c:Ui.BG;
        bar=dark?0xff172327:Ui.WHITE;
        surface=dark?0xff1c292e:Ui.WHITE;
        text=dark?0xffeff6f4:Ui.INK;
        muted=dark?0xffa4b9ba:Ui.MID;
        line=dark?0xff38484c:0xffc9d1d1;
        section=dark?0xff203137:0xffe1e7e7;
        chip=dark?0xff193c39:0xffd3e8e2;
        accent=dark?Ui.MINT:0xff136554;
        secondary=dark?0xff27383e:0xffdce1de;
        link=dark?0xff6ed6ff:0xff006997;
        command=dark?0xff293f45:Ui.INK;
    }
    private static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("appearance",Context.MODE_PRIVATE);
    }
    static int choice(Context c,boolean overlay){
        return prefs(c).getInt(overlay?"overlay":"main",overlay?MATCH_APP:SYSTEM);
    }
    static void choose(Context c,boolean overlay,int mode){
        prefs(c).edit().putInt(overlay?"overlay":"main",mode).apply();
    }
    static Palette get(Context c,boolean overlay){
        int main=choice(c,false);
        int mode=overlay?choice(c,true):main;
        if(mode==MATCH_APP)mode=main;
        boolean night=(c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        return mode==NIGHT||(mode==SYSTEM&&night)?DARK:LIGHT;
    }
}
