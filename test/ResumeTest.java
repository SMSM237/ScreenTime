package kr.smsm.sigak;

import android.app.NotificationManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.SystemClock;
import java.util.Arrays;
import java.util.Collections;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=37,qualifiers="ko-rKR-sw760dp-w1020dp-h770dp-land-xhdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ResumeTest {
    ActivityController<ClockActivity> activity;
    ClockActivity a;
    MediaController player;
    MediaController make(String title){
        MediaSession s=new MediaSession(a,title);
        MediaController ctl=new MediaController(a,s.getSessionToken());
        shadowOf(ctl).setPackageName("demo.player");
        shadowOf(ctl).setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE,title)
                .putLong(MediaMetadata.METADATA_KEY_DURATION,192000).build());
        return ctl;
    }
    void status(MediaController ctl,int state,long pos){
        shadowOf(ctl).setPlaybackState(new PlaybackState.Builder()
                .setState(state,pos,1,SystemClock.elapsedRealtime())
                .setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_SEEK_TO)
                .build());
    }
    @Before public void setup(){
        activity=Robolectric.buildActivity(ClockActivity.class).setup();
        a=activity.get();a.face.setRunning(false);
        shadowOf(a.getSystemService(NotificationManager.class)).setNotificationListenerAccessGranted(a.listener(),true);
        a.live.start();player=make("Night Train");
    }
    @After public void close(){activity.close();}
    void startTrack(){
        status(player,PlaybackState.STATE_PLAYING,12200);
        a.live.watch(Collections.singletonList(player));
        assertNotNull(a.face.song);
        assertFalse(a.face.song.paused());
    }
    @Test public void sameControllerReceivesPauseAndPlay(){
        startTrack();
        a.live.transport(0);
        assertEquals(PlaybackState.ACTION_PAUSE,shadowOf(player.getTransportControls()).getLastPerformedAction());
        status(player,PlaybackState.STATE_PAUSED,12500);
        a.live.showTrack();
        Song frozen=a.face.song;
        assertTrue(frozen.paused());
        assertEquals(12500,frozen.playhead(frozen.pausedSince+70000));
        assertEquals(1,a.face.music.destination,0);
        a.live.showTrack();
        assertEquals(frozen.pausedSince,a.face.song.pausedSince);
        a.live.transport(0);
        assertEquals(PlaybackState.ACTION_PLAY,shadowOf(player.getTransportControls()).getLastPerformedAction());
        status(player,PlaybackState.STATE_PLAYING,12500);a.live.showTrack();
        assertEquals(13500,a.face.song.playhead(a.face.song.at+1000));
        status(player,PlaybackState.STATE_STOPPED,0);a.live.showTrack();
        assertEquals(0,a.face.music.destination,0);
        assertNull(a.live.selected);
    }
    @Test public void pausedSessionCannotHijackActiveOrUnrelatedPlayer(){
        status(player,PlaybackState.STATE_PAUSED,3200);
        a.live.watch(Collections.singletonList(player));
        assertNull(a.live.selected);
        startTrack();
        status(player,PlaybackState.STATE_PAUSED,-1);
        shadowOf(player).setMetadata(null);a.live.showTrack();
        assertTrue(a.face.song.paused());
        assertEquals("Night Train",a.face.song.title);
        assertTrue(a.face.song.position>=12200);
        MediaController second=make("Day Train");
        status(second,PlaybackState.STATE_PLAYING,9000);
        a.live.watch(Arrays.asList(player,second));
        assertSame(second,a.live.selected);
        assertEquals("Day Train",a.face.song.title);
        a.live.watch(Collections.emptyList());
        assertNull(a.live.selected);
        assertEquals(0,a.face.music.destination,0);
    }

    @Test public void fullAndCompactButtonsResumeTheSameMusic(){
        startTrack();
        status(player,PlaybackState.STATE_PAUSED,25000);a.live.showTrack();
        Bitmap frame=Bitmap.createBitmap(1224,924,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(frame);
        long paused=a.face.song.pausedSince;
        a.face.render(c,1224,924,ClockTest.WALL,paused+1000);
        assertEquals("0:25",a.face.rail.elapsed);
        ClockTest.tap(a.face,985,865);
        assertEquals(PlaybackState.ACTION_PLAY,shadowOf(player.getTransportControls()).getLastPerformedAction());
        player.getTransportControls().pause();
        a.face.render(c,1224,924,ClockTest.WALL,paused+31000);
        assertEquals(1,a.face.rail.folded,0);
        ClockTest.tap(a.face,1145,871);
        assertEquals(PlaybackState.ACTION_PLAY,shadowOf(player.getTransportControls()).getLastPerformedAction());
        frame.recycle();
    }
}
