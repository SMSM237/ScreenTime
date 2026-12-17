package kr.smsm.sigak;

import android.app.*;
import android.content.*;
import android.os.*;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.service.notification.StatusBarNotification;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.*;
import org.robolectric.annotation.*;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=37, qualifiers="ko-rKR-sw760dp-w1020dp-h770dp-land-xhdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ArrivalTest {
    ActivityController<ClockActivity> controller;
    ServiceController<NoticeService> listener;
    NoticeService service;
    ClockActivity a;
    void waitFor(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    long flush() throws Exception {
        waitFor(65);
        a.live.worker.submit(()->{}).get(5,TimeUnit.SECONDS);
        // idle() may advance through the entire entry animation, so timestamp
        // the delivery of the pending list before draining the looper.
        long received=SystemClock.elapsedRealtime();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        return received;
    }
    @Before public void init() throws Exception{
        controller=Robolectric.buildActivity(ClockActivity.class).setup();
        a=controller.get();
        a.prefs.delay=0;
        a.displayPolicy.reconcile();
        Shadows.shadowOf(a.getSystemService(NotificationManager.class)).setNotificationListenerAccessGranted(a.listener(),true);
        listener=Robolectric.buildService(NoticeService.class).create();
        service=listener.get();service.onListenerConnected();
        a.live.start();assertTrue(a.live.started);
        flush();
    }
    @After public void finish(){
        if(controller!=null)controller.close();
        if(listener!=null)listener.destroy();
    }
    StatusBarNotification add(int id,String body,int flags,String category){
        Notification n=new Notification();
        n.extras.putCharSequence(Notification.EXTRA_TITLE,"대화");
        n.extras.putCharSequence(Notification.EXTRA_TEXT,body);
        n.flags=flags;n.category=category;
        StatusBarNotification row=new StatusBarNotification(a.getPackageName(),a.getPackageName(),id,null,42,42,
             0,n,android.os.Process.myUserHandle(),System.currentTimeMillis());
        Shadows.shadowOf(service).addActiveNotification(row);
        return row;
    }
    @Test public void wakeRequestsAnAnimationFrameEvenAtTimeZero()throws Exception{
        a.face.protect(true,false);
        StatusBarNotification incoming=add(101,"읽을 메시지",0,Notification.CATEGORY_MESSAGE);
        service.onNotificationPosted(incoming);flush();
        Face v=a.face;
        android.graphics.Bitmap bm=android.graphics.Bitmap.createBitmap(1224,924,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c=new android.graphics.Canvas(bm);
        long t=v.sleeper.began;
        v.render(c,1224,924,100500,t);
        assertEquals(0,v.nextTick(100500));
        v.render(c,1224,924,101000,t+500);
        assertEquals(0,v.digits.outline,0);
        assertEquals(1,v.notices.get(t+500),0);
        assertEquals(1,v.rail.rows.size());
        bm.recycle();
    }
    @Test public void incomingAndRepeated()throws Exception{
        waitFor(32100);assertTrue(a.face.protectedNow());
        StatusBarNotification first=add(1,"도착했어요",0,Notification.CATEGORY_MESSAGE);
        service.onNotificationPosted(first);flush();
        assertEquals(1,a.face.rail.rows.size());assertFalse(a.face.protectedNow());
        waitFor(28000);assertFalse(a.face.protectedNow());
        StatusBarNotification second=add(2,"2층에 있어요",0,Notification.CATEGORY_MESSAGE);
        service.onNotificationPosted(second);long received=flush();
        waitFor(4000);assertFalse(a.face.protectedNow());
        service.onNotificationPosted(second);flush();
        waitFor(received+27000-SystemClock.elapsedRealtime());assertFalse(a.face.protectedNow());
        waitFor(received+30500-SystemClock.elapsedRealtime());assertTrue(a.face.protectedNow());
        // Compare the fade's actual start, not the time after Android renders it.
        assertEquals(30000L,a.face.sleeper.began-received);
        service.onNotificationPosted(second);flush();
        assertTrue(a.face.protectedNow());
        second.getNotification().extras.putCharSequence(Notification.EXTRA_TEXT,"창가 자리예요");
        service.onNotificationPosted(second);flush();
        assertFalse(a.face.protectedNow());
        waitFor(30100);assertTrue(a.face.protectedNow());
        a.live.scheduleList();flush();assertTrue(a.face.protectedNow());
    }
    @Test public void quietUpdatesAndRemoval()throws Exception{
        waitFor(32000);assertTrue(a.face.protectedNow());
        StatusBarNotification old=add(3,"기존 알림",0,null);
        service.onListenerConnected();flush();
        assertEquals(1,a.face.rail.rows.size());assertTrue(a.face.protectedNow());
        service.onNotificationPosted(add(7,"재생 상태",0,Notification.CATEGORY_TRANSPORT));
        service.onNotificationPosted(add(8,"백그라운드 동작",Notification.FLAG_ONGOING_EVENT,null));
        service.onNotificationPosted(add(9,"묶음 요약",Notification.FLAG_GROUP_SUMMARY,null));
        flush();assertTrue(a.face.protectedNow());
        assertEquals(1,a.face.rail.rows.size());
        service.cancelNotification(old.getKey());service.onNotificationRemoved(old);flush();
        assertTrue(a.face.protectedNow());
        assertEquals(0,a.face.rail.rows.size());
        StatusBarNotification repost=add(3,"기존 알림",0,null);
        service.onNotificationPosted(repost);flush();assertFalse(a.face.protectedNow());
        waitFor(33000);assertTrue(a.face.protectedNow());
        StatusBarNotification gone=add(12,"짧은 알림",0,null);
        service.onNotificationPosted(gone);
        service.cancelNotification(gone.getKey());service.onNotificationRemoved(gone);flush();
        assertTrue(a.face.protectedNow());
        waitFor(61100);flush();assertTrue(a.face.protectedNow());
    }
    @Test public void identicalReplyAndScroll()throws Exception{
        StatusBarNotification row=add(1,"네",0,Notification.CATEGORY_MESSAGE);
        Bundle msg=new Bundle();msg.putString("text","네");msg.putLong("time",1000L);
        row.getNotification().extras.putParcelableArray(Notification.EXTRA_MESSAGES,new Parcelable[]{msg});
        service.onNotificationPosted(row);flush();waitFor(32100);
        assertTrue(a.face.protectedNow());
        a.face.scroll=94;
        service.onNotificationPosted(row);flush();assertTrue(a.face.protectedNow());
        msg.putLong("time",2000L);service.onNotificationPosted(row);flush();
        assertFalse(a.face.protectedNow());assertEquals(0,a.face.scroll,0);
    }
    @Test public void delayMigrationAndOff()throws Exception{
        Options o=a.prefs;
        int[] times={60000,300000,900000,0};
        for(int i=0;i<4;i++){
            o.prefs.edit().clear().putInt("delay",i).commit();
            Options prior=new Options(a);assertEquals(times[i],prior.delayMillis());prior.save();
            assertEquals(times[i],new Options(a).delayMillis());
        }
        o.delay=0;o.save();assertEquals(30000,new Options(a).delayMillis());
        o.delay=4;a.displayPolicy.reconcile();
        service.onNotificationPosted(add(10,"일정 알림",0,null));flush();waitFor(36000);
        assertFalse(a.face.protectedNow());
    }
    @Test public void systemPlayerNeverOccupiesSecondsOrWakesSaver()throws Exception{
        a.face.setRunning(false); // Keep the test clock independent of continuous player frames.
        waitFor(32000);assertTrue(a.face.protectedNow());
        Song track=new Song("City Nights",181000,6200,SystemClock.elapsedRealtime(),1,0,
                "Sample Artist","Album","001","demo.player");
        a.live.applyTrack(track,SystemClock.elapsedRealtime());
        StatusBarNotification card=MediaTest.note(MediaTest.UI,101,"sys","City Nights","Sample Artist");
        Shadows.shadowOf(service).addActiveNotification(card);
        service.onNotificationPosted(card);flush();
        waitFor(500);flush();
        assertTrue(a.face.protectedNow());
        assertEquals(0,a.face.notices.destination,0);
        assertEquals(1,a.face.music.destination,0);
        assertEquals(track,a.face.song);
        a.live.applyTrack(null,SystemClock.elapsedRealtime());
        service.onNotificationPosted(card);flush();
        assertTrue(a.face.protectedNow());assertEquals(0,a.face.notices.destination,0);
        a.live.applyTrack(Song.sample(1,0,SystemClock.elapsedRealtime()),SystemClock.elapsedRealtime());
        service.onNotificationPosted(card);flush();
        assertTrue(a.face.protectedNow());assertEquals(0,a.face.notices.destination,0);
        StatusBarNotification chat=add(3,"City Nights",0,Notification.CATEGORY_MESSAGE);
        service.onNotificationPosted(chat);flush();
        assertFalse(a.face.protectedNow());assertEquals(1,a.face.rail.rows.size());
        assertEquals(chat.getKey(),a.face.rail.rows.get(0).n.id);
        assertEquals(1,a.face.music.destination,0);
    }
    @Test public void lateMetadataRechecksVisibleSystemCard()throws Exception{
        a.face.setRunning(false);
        StatusBarNotification card=MediaTest.note(MediaTest.UI,102,"sys","Slow Tide","Sample Artist");
        Shadows.shadowOf(service).addActiveNotification(card);service.onListenerConnected();flush();
        assertEquals(1,a.face.notices.destination,0);
        MediaSession testSession=new MediaSession(a,"Mock music");
        MediaController ctl=new MediaController(a,testSession.getSessionToken());
        Shadows.shadowOf(ctl).setPackageName("demo.player");
        Shadows.shadowOf(ctl).setPlaybackState(new PlaybackState.Builder()
                .setState(PlaybackState.STATE_PLAYING,6300,1).build());
        Shadows.shadowOf(ctl).setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE,"Slow Tide")
                .putString(MediaMetadata.METADATA_KEY_ARTIST,"Sample Artist").build());
        Shadows.shadowOf(a.live.manager).addController(ctl);
        a.live.requestSessions();
        flush();assertEquals(0,a.face.notices.destination,0);
        assertEquals("Slow Tide",a.face.song.title);
        assertEquals(1,a.face.music.destination,0);
    }
    @Test public void simultaneousChatIsNotDelayedByMetadataGracePeriod()throws Exception{
        a.face.setRunning(false);
        waitFor(32000);assertTrue(a.face.protectedNow());
        StatusBarNotification card=MediaTest.note(MediaTest.UI,110,"sys","Slow Tide","Sample Artist");
        Shadows.shadowOf(service).addActiveNotification(card);service.onNotificationPosted(card);flush();
        assertTrue(a.face.protectedNow());
        assertEquals(0,a.face.notices.destination,0);
        StatusBarNotification chat=add(111,"읽을 메시지",0,Notification.CATEGORY_MESSAGE);
        service.onNotificationPosted(chat);flush();
        assertFalse(a.face.protectedNow());assertEquals(1,a.face.rail.rows.size());
        a.live.applyTrack(Song.sample(1,0,SystemClock.elapsedRealtime()),SystemClock.elapsedRealtime());
        flush();waitFor(500);flush();
        assertEquals(1,a.face.rail.rows.size());
        assertEquals(chat.getKey(),a.face.rail.rows.get(0).n.id);
        StatusBarNotification power=MediaTest.note(MediaTest.UI,112,"ALERTS","배터리 부족","15%");
        Shadows.shadowOf(service).addActiveNotification(power);service.onNotificationPosted(power);
        waitFor(500);flush();
        assertEquals(2,a.face.rail.rows.size());
    }

    @Test public void oneUiCardCannotHideSecondsOrResetProtection()throws Exception{
        a.face.setRunning(false);
        StatusBarNotification card=MediaTest.note(MediaTest.UI,321,"ongoing_activity","시스템 UI","MediaOngoingActivity");
        Shadows.shadowOf(service).addActiveNotification(card);
        service.onListenerConnected();flush();
        assertEquals(0,a.face.notices.destination,0);
        waitFor(32000);assertTrue(a.face.protectedNow());
        service.onNotificationPosted(card);flush();waitFor(600);flush();
        assertEquals(0,a.face.rail.rows.size());
        assertTrue(a.face.protectedNow());
        service.onNotificationPosted(add(322,"진짜 알림",0,Notification.CATEGORY_MESSAGE));flush();
        assertEquals(1,a.face.rail.rows.size());
        assertFalse(a.face.protectedNow());
    }
}
