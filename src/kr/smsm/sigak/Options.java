package kr.smsm.sigak;

import android.content.Context;
import android.content.SharedPreferences;

final class Options {
    static final int[] COLORS={0xff9fe9d1,0xff81bcff,0xffc0a4ff,0xffff97b3,0xffffa672,0xffffdf72,0xfff3f5f6};
    static final String[] NAMES={"민트","하늘","라벤더","로즈","살구","레몬","흰색"};
    static final String[] STYLES={"막대","물결","점","끄기"};
    final SharedPreferences prefs;
    int weight,tint,style;
    static final int AUTO=0, NORMAL=1, REVERSE=2;
    static final int SYSTEM=0, PLUGGED=1, ALWAYS=2;
    static final int[] DELAY_SECONDS={30,60,300,900,0};
    int orientation,keep,delay;
    boolean react;
    long delayMillis() { return 1000L*DELAY_SECONDS[delay]; }
    private int readDelay() {
        // Version 0.2.0 stored the option index. Save seconds instead so
        // adding or reordering controls never changes an existing timeout.
        int legacy=prefs.getInt("delay",0);
        int previous=legacy==1?300:legacy==2?900:legacy==3?0:60;
        int seconds=prefs.getInt("delaySeconds",previous);
        for(int i=0;i<DELAY_SECONDS.length;i++)if(DELAY_SECONDS[i]==seconds)return i;
        return 1;
    }
    boolean keepOn(boolean powerConnected){
        return keep==ALWAYS || (keep==PLUGGED && powerConnected);
    }
    Options(Context c) {
        prefs=c.getSharedPreferences("appearance",Context.MODE_PRIVATE);
        orientation=prefs.getInt("direction",AUTO);
        // 0.2.0–0.2.1 wrote "awake" on every pause, even without a choice.
        // Start all installs in clock mode once, then respect every new choice.
        keep=prefs.getInt("screenOnMode",ALWAYS);
        delay=readDelay();
        weight=prefs.getInt("weight",60);
        tint=prefs.getInt("tint",0);
        style=prefs.getInt("style",0);
        react=prefs.getBoolean("react",false);
    }
    int accent(){return COLORS[tint];}
    void save(){
        prefs.edit().putInt("weight",weight).putInt("tint",tint)
                .putInt("direction",orientation).putInt("screenOnMode",keep).remove("awake")
                .putInt("delaySeconds",DELAY_SECONDS[delay]).remove("delay")
                .putInt("style",style).putBoolean("react",react).apply();
    }
}
