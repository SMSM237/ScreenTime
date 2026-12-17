package kr.smsm.sigak;

import android.content.*;
import android.os.*;
import android.view.*;

/** No wake lock, system timeout writes, sensor polling or brightness permission. */
final class DisplayPolicy {
    private final ClockActivity host;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private boolean started,listening;
    boolean plugged;
    private boolean intercept,touching;
    private final BroadcastReceiver power=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent event){
            updatePower(event);
        }
    };
    private final Runnable idle=()->enterIdle();
    DisplayPolicy(ClockActivity a){host=a;}
    void start(){
        started=true;
        reconcile();
    }
    // The default always-on clock does not need battery broadcasts.
    private void watchPower(boolean needed){
        if(needed==listening)return;
        if(needed){
            IntentFilter battery=new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent status;
            if(Build.VERSION.SDK_INT>=33) status=host.registerReceiver(power,battery,Context.RECEIVER_NOT_EXPORTED);
            else status=host.registerReceiver(power,battery);
            listening=true;
            updatePower(status);
        }else{
            host.unregisterReceiver(power);
            listening=false;
            plugged=false;
        }
    }
    void updatePower(Intent status){
        plugged=status!=null && status.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0;
        applyKeep();
    }
    void stop(){
        started=false;
        watchPower(false);
        timer.removeCallbacks(idle);
        intercept=touching=false;
        host.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        host.face.protect(false,false);
    }
    private boolean active(){return started&&host.running&&!host.options;}
    void applyKeep(){
        Window w=host.getWindow();
        boolean keep=active()&&host.prefs.keepOn(plugged);
        int flag=WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if(keep!=((w.getAttributes().flags&flag)!=0)){
            if(keep)w.addFlags(flag);else w.clearFlags(flag);
        }
    }
    void reconcile(){
        watchPower(active()&&host.prefs.keep==Options.PLUGGED);
        applyKeep();arm();
    }
    private void arm(){
        timer.removeCallbacks(idle);
        long delay=host.prefs.delayMillis();
        if(active()&&!touching&&delay>0&&!host.face.protectedNow())timer.postDelayed(idle,delay);
    }
    // Reset only this app's idle timer. Do not wake a locked or sleeping phone.
    void newNotice(){
        if(!active()||host.face.demo>=0||host.prefs.delayMillis()==0)return;
        if(host.face.protectedNow()){
            host.face.revealLatest();
            host.face.protect(false,true);
            host.live.updateSpectrum();
        }
        arm();
    }
    void enterIdle(){
        if(!active()||host.prefs.delayMillis()==0||host.face.protectedNow())return;
        host.face.protect(true,true);
        host.live.updateSpectrum();
    }
    boolean touch(MotionEvent e){
        final int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            touching=true;
            timer.removeCallbacks(idle);
            intercept=active()&&host.face.protectedNow();
            if(intercept){
                host.face.protect(false,true);
                host.live.updateSpectrum();
            }
        }
        boolean consumed=intercept;
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
            intercept=touching=false;arm();
        }
        return consumed;
    }
}
