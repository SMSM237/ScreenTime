package kr.smsm.sigak;
import android.graphics.*;
import android.content.Context;
import android.app.Activity;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=37, qualifiers="ko-rKR-sw760dp-w1020dp-h770dp-land-xhdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DisplayTest {
    static final long WALL=java.time.ZonedDateTime.of(2026,12,17,9,42,26,410000000,java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
    static void measure(android.view.View v,int w,int h){
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,1073741824),android.view.View.MeasureSpec.makeMeasureSpec(h,1073741824));
        v.layout(0,0,w,h);
    }
    private static boolean kept(ClockActivity a){
        return (a.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)!=0;
    }
    private static void power(ClockActivity a,int plug){
        a.displayPolicy.updatePower(new android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED)
             .putExtra(android.os.BatteryManager.EXTRA_PLUGGED,plug));
    }
    private static void waitFor(long ms){
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms));
    }
    @Test public void landscapeOnly(){
        for(int natural:new int[]{0,1})for(int r=0;r<4;r++){
            boolean tall=(natural^(r&1))==1;
            int normal=LandscapeFrame.turns(Options.NORMAL,r,tall);
            int back=LandscapeFrame.turns(Options.REVERSE,r,tall);
            Assert.assertEquals(2,(back-normal+4)&3);
            Assert.assertEquals(natural,(normal+r)&3);
            Assert.assertEquals(natural+2,(back+r)&3);
            Assert.assertEquals(tall,(normal&1)==1);
        }
        Assert.assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,LandscapeFrame.request(0));
        Assert.assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,LandscapeFrame.request(1));
        Assert.assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,LandscapeFrame.request(2));
    }
    @Test public void tapsFollowRotation() {
        Context c=RuntimeEnvironment.getApplication();
        Options o=new Options(c);o.orientation=Options.REVERSE;
        android.view.View v=new android.view.View(c);
        float[] tapped={-1,-1};
        v.setOnTouchListener((view,e)->{tapped[0]=e.getX();tapped[1]=e.getY();return true;});
        LandscapeFrame frame=new LandscapeFrame(c,v,o);
        for(int width:new int[]{2448,1848,1972,1248}){
            int h=width==2448?1848:width==1848?2448:width==1972?1248:1972;
            measure(frame,width,h);
            Assert.assertEquals(Math.max(width,h),v.getWidth());
            Assert.assertEquals(Math.min(width,h),v.getHeight());
            for(float[] pt:new float[][]{{75,65},{v.getWidth()-75,v.getHeight()-96}}){
                float x=width>=h?width-pt[0]:pt[1];
                float y=width>=h?h-pt[1]:h-pt[0];
                for(int ev:new int[]{0,1}){
                    android.view.MotionEvent touch=android.view.MotionEvent.obtain(0,ev*10L,ev,x,y,0);
                    Assert.assertTrue(frame.dispatchTouchEvent(touch));touch.recycle();
                }
                Assert.assertEquals(pt[0],tapped[0],.02);
                Assert.assertEquals(pt[1],tapped[1],.02);
            }
        }
    }
    @Test public void chargingAndPreferences(){
        try(org.robolectric.android.controller.ActivityController<ClockActivity> ctl=Robolectric.buildActivity(ClockActivity.class).setup()){
            ClockActivity a=ctl.get();measure(a.landscape,2448,1848);
            Assert.assertEquals(Options.ALWAYS,a.prefs.keep);Assert.assertEquals(60000,a.prefs.delayMillis());
            power(a,0);Assert.assertTrue(kept(a));
            a.openOptions();measure(a.landscape,2448,1848);a.panel.tabs[1].performClick();
            a.panel.awake[Options.PLUGGED].performClick();a.finishOptions();
            Assert.assertEquals(Options.PLUGGED,new Options(a).keep);
            power(a,0);Assert.assertFalse(kept(a));
            power(a,1);Assert.assertTrue(kept(a));
            power(a,4);Assert.assertTrue(kept(a));
            power(a,0);Assert.assertFalse(kept(a));
            a.openOptions();measure(a.landscape,2448,1848);a.panel.tabs[1].performClick();
            power(a,2);Assert.assertFalse(kept(a));
            Assert.assertTrue(a.panel.preview.protectedNow());
            a.panel.orientation[2].performClick();a.panel.awake[2].performClick();
            a.panel.delay[2].performClick();
            Options copy=new Options(a);
            Assert.assertEquals(2,copy.orientation);Assert.assertEquals(2,copy.keep);Assert.assertEquals(300000,copy.delayMillis());
            a.panel.done.performClick();power(a,0);Assert.assertTrue(kept(a));
            a.openOptions();measure(a.landscape,2448,1848);a.panel.awake[0].performClick();
            a.panel.delay[4].performClick();Assert.assertFalse(a.panel.preview.protectedNow());
            a.finishOptions();power(a,1);Assert.assertFalse(kept(a));
            a.displayPolicy.enterIdle();Assert.assertFalse(a.face.protectedNow());
            a.prefs.keep=2;a.displayPolicy.reconcile();Assert.assertTrue(kept(a));
            ctl.pause();Assert.assertFalse(kept(a));
        }
    }
    @Test public void oldInstallsGetTheFixOnlyOnce(){
        Context c=RuntimeEnvironment.getApplication();
        android.content.SharedPreferences prefs=c.getSharedPreferences("appearance",Context.MODE_PRIVATE);
        for(int legacy:new int[]{Options.SYSTEM,Options.PLUGGED,Options.ALWAYS}){
            prefs.edit().clear().putInt("awake",legacy).putInt("delaySeconds",30)
                    .putInt("tint",3).putInt("direction",Options.REVERSE).commit();
            Options upgraded=new Options(c);
            Assert.assertEquals(Options.ALWAYS,upgraded.keep);
            Assert.assertEquals(30000L,upgraded.delayMillis());
            Assert.assertEquals(3,upgraded.tint);
            Assert.assertEquals(Options.REVERSE,upgraded.orientation);
            upgraded.save();
            Assert.assertFalse(prefs.contains("awake"));
            for(int mode:new int[]{Options.PLUGGED,Options.SYSTEM,Options.ALWAYS}){
                upgraded.keep=mode;upgraded.save();
                Assert.assertEquals(mode,new Options(c).keep);
            }
        }
    }
    @Test public void batteryAndProtectionSurviveSystemTimeoutAndResume(){
        Context c=RuntimeEnvironment.getApplication();
        android.provider.Settings.System.putInt(c.getContentResolver(),
                android.provider.Settings.System.SCREEN_OFF_TIMEOUT,15000);
        c.getSharedPreferences("appearance",Context.MODE_PRIVATE).edit()
                .putInt("awake",Options.PLUGGED).putInt("delaySeconds",30).commit();
        try(org.robolectric.android.controller.ActivityController<ClockActivity> ctl=Robolectric.buildActivity(ClockActivity.class).setup()){
            ClockActivity a=ctl.get();measure(a.landscape,1224,924);
            power(a,0); Assert.assertTrue(kept(a));
            waitFor(16000); Assert.assertTrue(kept(a));Assert.assertFalse(a.face.protectedNow());
            a.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            a.onWindowFocusChanged(true);Assert.assertTrue(kept(a));
            waitFor(15000); Assert.assertTrue(kept(a));Assert.assertTrue(a.face.protectedNow());
            power(a,2);power(a,0); Assert.assertTrue(kept(a));
            a.displayPolicy.newNotice();Assert.assertFalse(a.face.protectedNow());Assert.assertTrue(kept(a));
            waitFor(31000); Assert.assertTrue(a.face.protectedNow());Assert.assertTrue(kept(a));
            ctl.pause();Assert.assertFalse(kept(a));
            ctl.resume();power(a,0);Assert.assertTrue(kept(a));
            a.openOptions();Assert.assertFalse(kept(a));
            a.finishOptions();Assert.assertTrue(kept(a));
            Assert.assertEquals(15000,android.provider.Settings.System.getInt(c.getContentResolver(),
                    android.provider.Settings.System.SCREEN_OFF_TIMEOUT,-1));
        }
    }
    @Test public void idleAndFirstTap(){
        try(org.robolectric.android.controller.ActivityController<ClockActivity> ctl=Robolectric.buildActivity(ClockActivity.class).setup()){
            ClockActivity a=ctl.get();measure(a.landscape,1224,924);power(a,1);
            a.displayPolicy.reconcile();
            waitFor(59000);Assert.assertFalse(a.face.protectedNow());
            waitFor(1150);Assert.assertTrue(a.face.protectedNow());
            long now=android.os.SystemClock.uptimeMillis();
            for(int action:new int[]{0,1}){
                android.view.MotionEvent ev=android.view.MotionEvent.obtain(now,now+action*10,action,141,241,0);
                Assert.assertTrue(a.dispatchTouchEvent(ev));ev.recycle();
            }
            Assert.assertFalse(a.face.protectedNow());Assert.assertFalse(a.options);
            waitFor(59990);Assert.assertFalse(a.face.protectedNow());
            waitFor(20);Assert.assertTrue(a.face.protectedNow());
            ctl.pause();Assert.assertFalse(a.face.protectedNow());Assert.assertFalse(kept(a));
        }
    }
    @Test public void inkMovesAndUpdatesAreReduced(){
        Context ctx=RuntimeEnvironment.getApplication();Face v=new Face(ctx,new Options(ctx));
        v.showDemo(0,false);
        Bitmap regular=Bitmap.createBitmap(1224,924,Bitmap.Config.ARGB_8888);
        Bitmap light=Bitmap.createBitmap(1224,924,Bitmap.Config.ARGB_8888);
        Bitmap shifted=Bitmap.createBitmap(1224,924,Bitmap.Config.ARGB_8888);
        v.render(new Canvas(regular),1224,924,WALL,4500);
        v.protect(true,false);
        v.render(new Canvas(light),1224,924,WALL,4500);
        v.render(new Canvas(shifted),1224,924,WALL,79600);
        Assert.assertFalse(light.sameAs(shifted));
        int lit=0,dim=0;
        for(Bitmap b:new Bitmap[]{regular,light}){
            int[] px=new int[b.getWidth()*b.getHeight()];b.getPixels(px,0,1224,0,0,1224,924);
            for(int pixel:px)if(pixel!=Color.BLACK){if(b==regular)lit++;else dim++;}
        }
        Assert.assertTrue("regular="+lit+" dim="+dim,dim*2<lit);
        v.showDemo(3,false);
        v.render(new Canvas(light),1224,924,WALL,15000);
        Assert.assertTrue(v.nextTick(WALL)>500);
        Assert.assertTrue(v.rail.resting);Assert.assertFalse(v.rail.moving);
        v.protect(false,false);v.render(new Canvas(regular),1224,924,WALL,15000);
        Assert.assertEquals(0,v.nextTick(WALL));
    }
}
