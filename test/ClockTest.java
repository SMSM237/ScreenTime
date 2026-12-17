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
public class ClockTest {
    static final long WALL=java.time.ZonedDateTime.of(2026,12,17,9,42,26,410000000,java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
    static void measure(android.view.View v,int w,int h){
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,1073741824),android.view.View.MeasureSpec.makeMeasureSpec(h,1073741824));
        v.layout(0,0,w,h);
    }
    static long now(){return android.os.SystemClock.elapsedRealtime();}
    static void touch(Face v,int type,float x,float y,long start,long time){
        android.view.MotionEvent e=android.view.MotionEvent.obtain(start,time,type,x,y,0);
        v.onTouchEvent(e);e.recycle();
    }
    static void tap(Face v,float x,float y){
        long t=now();touch(v,0,x,y,t,t);touch(v,1,x,y,t,t+20);
    }
    @Test public void displayAndGesture() {
        Context ctx=RuntimeEnvironment.getApplication();
        Face v=new Face(ctx,new Options(ctx));
        measure(v,1224,924);v.showDemo(3,false);
        Bitmap first=Bitmap.createBitmap(1224,924,Bitmap.Config.ARGB_8888);
        Bitmap last=Bitmap.createBitmap(1224,924,Bitmap.Config.ARGB_8888);
        long time=now()+1200;
        v.render(new Canvas(first),1224,924,WALL,time);
        Assert.assertTrue(v.limit>300);
        long t=now();
        touch(v,0,989,608,t,t);
        touch(v,2,988,320,t,t+40);
        touch(v,2,988,35,t,t+95);
        touch(v,1,988,35,t,t+145);
        Assert.assertTrue(v.scroll>200);
        v.scroll=v.limit;
        v.render(new Canvas(last),1224,924,WALL,time);
        Assert.assertTrue(Bitmap.createBitmap(first,0,680,1224,244).sameAs(Bitmap.createBitmap(last,0,680,1224,244)));
        Assert.assertTrue(Bitmap.createBitmap(first,0,0,763,924).sameAs(Bitmap.createBitmap(last,0,0,763,924)));
        Assert.assertFalse(Bitmap.createBitmap(first,791,0,395,630).sameAs(Bitmap.createBitmap(last,791,0,395,630)));
        v.setList(Notice.samples().subList(1,6),time,true);
        Assert.assertTrue(v.scroll>0);
        v.render(new Canvas(last),1224,924,WALL,time+600);
        tap(v,1108,864);Assert.assertEquals(1,v.trackIndex);
        tap(v,875,865);Assert.assertEquals(0,v.trackIndex);
        tap(v,1050,782);Assert.assertTrue(v.song.position>=105000);
        tap(v,985,864);Assert.assertEquals(1,v.music.destination,0);
        Assert.assertTrue(v.song.paused());
        long paused=v.song.pausedSince,position=v.song.position;
        Assert.assertEquals(position,v.song.playhead(paused+40000));
        v.render(new Canvas(last),1224,924,WALL,paused+29999);
        Assert.assertEquals(0,v.rail.folded,0);
        float priorLimit=v.limit;
        v.render(new Canvas(last),1224,924,WALL,paused+30180);
        Assert.assertEquals(.5f,v.rail.folded,.01f);
        v.render(new Canvas(last),1224,924,WALL,paused+30400);
        Assert.assertEquals(1,v.rail.folded,0);
        Assert.assertEquals(priorLimit-Rail.RECLAIM,v.limit,1);
        tap(v,1145,872);Assert.assertFalse(v.song.paused());
        Assert.assertEquals(position,v.song.position);
        v.render(new Canvas(last),1224,924,WALL,time+600);
        Assert.assertEquals(0,v.rail.folded,0);
        v.setSong(null,time+700,true);
        v.render(new Canvas(last),1224,924,WALL,time+1400);
        Assert.assertNull(v.song);
        v.setList(java.util.Collections.emptyList(),time+1500,true);
        v.render(new Canvas(last),1224,924,WALL,time+2000);
        Assert.assertEquals(0,v.notices.get(time+2000),0);
        Assert.assertEquals(0,v.rail.rows.size());
        Assert.assertEquals(Rail.WHITE,last.getPixel(1111,0));
    }
    @Test public void boundaries(){
        Context ctx=RuntimeEnvironment.getApplication();
        Face v=new Face(ctx,new Options(ctx));v.showDemo(0,false);
        for(int w:new int[]{1224,986}){
            int h=w==1224?924:624; Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            int[] row=new int[w];
            for(int weight:new int[]{0,60,100})for(int tint:new int[]{0,2,5}) {
                v.options.weight=weight;v.options.tint=tint;
                for(int digit=0;digit<10;digit++){
                    v.render(new Canvas(b),w,h,WALL+(digit-6)*1000L,now());
                    for(int y:new int[]{0,h-1}){
                        b.getPixels(row,0,w,0,y,w,1);
                        boolean hour=false,min=false,sec=false;
                        for(int i=0;i<row.length;i++){
                            if(i<w*.28f&&row[i]==Options.COLORS[tint])hour=true;
                            if(i>w*.36f&&i<w*.62f&&row[i]==Rail.WHITE)min=true;
                            if(i>w*.86f&&row[i]==Rail.WHITE)sec=true;
                        }
                        Assert.assertTrue("bounds "+w+" "+digit+" "+y,hour&&min&&sec);
                    }
                }
            }
        }
    }
    @Test public void spectrumAndOff() {
        byte[] fft=new byte[1024];float[] env=new float[24];
        Assert.assertFalse(Spectrum.measure(fft,env));fft[20]=99;
        Assert.assertTrue(Spectrum.measure(fft,env));
        double max=0;
        for(float x:env){Assert.assertTrue(x<=1&&x>=0);max=Math.max(x,max);}
        Assert.assertTrue(max>.42);
        Rhythm r=new Rhythm();
        for(int j=0;j<4;j++){
            Bitmap a=Bitmap.createBitmap(400,70,Bitmap.Config.ARGB_8888);
            Bitmap b=Bitmap.createBitmap(400,70,Bitmap.Config.ARGB_8888);
            r.draw(new Canvas(a),18,35,360,48,j,.45f,0xff99ffdd,4.6,42,null,false);
            r.draw(new Canvas(b),18,35,360,48,j,.45f,0xff99ffdd,5.4,42,null,false);
            Assert.assertEquals(j==3,a.sameAs(b));
        }
    }
    @Test public void settingAndSource() {
        try(org.robolectric.android.controller.ActivityController<ClockActivity> ctrl=Robolectric.buildActivity(ClockActivity.class).setup()){
            ClockActivity a=ctrl.get();
            measure(a.root,2448,1848);a.face.performClick();measure(a.root,2448,1848);
            Assert.assertTrue(a.options);
            SettingsPanel p=a.panel;
            Assert.assertEquals(3,p.preview.demo);
            p.chips[2].performClick();p.bar.setProgress(82);p.styles[3].performClick();
            Options check=new Options(a);
            Assert.assertEquals(82,check.weight);Assert.assertEquals(2,check.tint);Assert.assertEquals(3,check.style);
            for(int z=0;z<4;z++){p.modes[z].performClick();Assert.assertEquals(z,p.preview.demo);}
            p.expand.performClick();Assert.assertEquals(3,a.face.demo);
            a.back();p.done.performClick();
            Assert.assertFalse(a.options);Assert.assertEquals(-1,a.face.demo);
            Assert.assertFalse(a.live.started);
            android.app.Notification item=new android.app.Notification();
            item.extras.putCharSequence(android.app.Notification.EXTRA_TEXT,"테스트 본문");
            item.extras.putCharSequence(android.app.Notification.EXTRA_TITLE,"보낸 사람");
            android.service.notification.StatusBarNotification sbn=new android.service.notification.StatusBarNotification(
                a.getPackageName(),a.getPackageName(),3,null,42,42,0,item,android.os.Process.myUserHandle(),System.currentTimeMillis());
            Notice n=a.live.extract(sbn);
            Assert.assertEquals("보낸 사람\n테스트 본문",n.message);
            item.flags|=android.app.Notification.FLAG_ONGOING_EVENT;
            Assert.assertNull(a.live.extract(sbn));
            item.flags=android.app.Notification.FLAG_GROUP_SUMMARY;
            Assert.assertNull(a.live.extract(sbn));
            item.flags=0;item.extras.putString(android.app.Notification.EXTRA_MEDIA_SESSION,"token");
            Assert.assertNull(a.live.extract(sbn));
        }
    }
}
