package kr.smsm.sigak;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public final class ClockActivity extends Activity {
    FrameLayout root;
    LandscapeFrame landscape;
    DisplayPolicy displayPolicy;
    Face face;
    SettingsPanel panel;
    Options prefs;
    Live live;
    boolean running;
    boolean options;
    private static final int AUDIO=34;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=new Options(this);
        root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);
        face=new Face(this,prefs);face.settings=this::openOptions;
        live=new Live(this,face);
        panel=new SettingsPanel(this,prefs);
        root.addView(face);root.addView(panel);
        landscape=new LandscapeFrame(this,root,prefs);
        displayPolicy=new DisplayPolicy(this);
        setContentView(landscape);
        orient();
        getWindow().setDecorFitsSystemWindows(false);
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        if(state!=null){
            panel.tab=state.getInt("tab",0);panel.example=state.getInt("preview",3);
            if(state.getBoolean("settings"))root.post(this::openOptions);
            else if(state.getInt("demo",-1)>=0)face.showDemo(state.getInt("demo"),false);
        }
    }
    void orient(){
        int direction=LandscapeFrame.request(prefs.orientation);
        if(direction!=getRequestedOrientation())setRequestedOrientation(direction);
        landscape.requestLayout();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        return (displayPolicy!=null&&displayPolicy.touch(e))||super.dispatchTouchEvent(e);
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration c){
        super.onConfigurationChanged(c);landscape.requestLayout();
    }
    void immerse(){
        WindowInsetsController ctl=getWindow().getInsetsController();
        if(ctl!=null){
            ctl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            ctl.hide(WindowInsets.Type.systemBars());
        }
    }
    @Override public void onWindowFocusChanged(boolean yes) {
        super.onWindowFocusChanged(yes);
        if(yes){
            immerse();
            // Restore the window flag without restarting the idle timer.
            if(displayPolicy!=null)displayPolicy.applyKeep();
        }
    }
    @Override public void onResume() {
        super.onResume();running=true;immerse();face.zone();
        if(prefs.react&&!audioAllowed()){prefs.react=false;prefs.save();}
        face.setRunning(true);panel.preview.setRunning(true);
        displayPolicy.start();
        if(options)panel.refresh();
        else if(face.demo<0)live.start();
    }
    @Override public void onPause(){
        running=false;live.stop();
        face.setRunning(false);panel.preview.setRunning(false);
        displayPolicy.stop();
        if(face.demo<0)face.resetLive();
        prefs.save();super.onPause();
    }
    @Override public void onDestroy(){live.dispose();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putBoolean("settings",options);b.putInt("tab",panel.tab);
        b.putInt("demo",face.demo);b.putInt("preview",panel.example);
    }
    void openOptions(){
        if(options)return;
        options=true;
        displayPolicy.reconcile();
        face.protect(false,false);
        int mode=face.demo>=0?face.demo:panel.example;
        live.stop();
        panel.animate().cancel();panel.open(mode);
        panel.setAlpha(0);panel.setTranslationY(root.getHeight()*.024f);
        panel.animate().alpha(1).translationY(0).setDuration(275)
                .setInterpolator(new android.view.animation.PathInterpolator(.20f,.7f,.22f,1))
                .withEndAction(()->{
                    if(options){face.setVisibility(View.INVISIBLE);face.resetLive();}
                }).start();
    }
    void closePanel(int mode){
        live.stop();
        options=false;prefs.save();
        face.protect(mode>=0&&panel.showingSaver(),false);
        face.setVisibility(View.VISIBLE);
        if(mode>=0){live.stop();face.showDemo(mode,false);}
        else {face.resetLive();if(running)live.start();}
        displayPolicy.reconcile();
        panel.animate().cancel();
        panel.animate().alpha(0).translationY(root.getHeight()*.02f).setDuration(235)
              .withEndAction(()->{if(!options)panel.setVisibility(View.GONE);}).start();
    }
    void sample(int example){closePanel(example);}
    void finishOptions(){closePanel(-1);}
    void back(){
        if(options)finishOptions();
        else if(face.demo>=0)openOptions();
        else finish();
    }
    @Override public void onBackPressed(){back();}
    ComponentName listener(){return new ComponentName(this,NoticeService.class);}
    boolean hasAccess(){
        NotificationManager nm=getSystemService(NotificationManager.class);
        return nm!=null && nm.isNotificationListenerAccessGranted(listener());
    }
    void accessSettings(){
        try{
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,listener().flattenToString()));
        }catch(RuntimeException ignored) {
            try{startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}
            catch(RuntimeException missing){toast("휴대폰 설정에서 ScreenTime의 알림 접근을 허용해 주세요.");}
        }
    }
    boolean audioAllowed(){
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
    }
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    void toggleAudio(){
        if(prefs.react){prefs.react=false;prefs.save();panel.refresh();return;}
        if(!audioAllowed()){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},AUDIO);return;}
        prefs.react=true;prefs.save();panel.refresh();
        if(prefs.style==3)toast("재생 막대 패턴을 선택하면 소리에 반응합니다.");
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==AUDIO){
            prefs.react=grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED;
            if(!prefs.react)toast("마이크 권한이 없어 직선 막대로 표시합니다.");
            prefs.save();panel.refresh();
        }
    }
}
