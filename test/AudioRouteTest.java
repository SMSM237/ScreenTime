package kr.smsm.sigak;

import android.Manifest;
import android.app.NotificationManager;
import android.media.AudioAttributes;
import android.media.MediaMetadata;
import android.media.audiofx.Visualizer;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Looper;
import android.os.SystemClock;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.PlaybackInfoBuilder;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=37,qualifiers="ko-rKR-sw760dp-w1020dp-h770dp-land-xhdpi",shadows=AudioRouteTest.Output.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AudioRouteTest {
    @Implements(Visualizer.class)
    public static class Output {
        static volatile int bin,opens;
        static volatile boolean fail;
        @Implementation protected void __constructor__(int id){assertEquals(0,id);opens++;}
        @Implementation protected static int[] getCaptureSizeRange(){return new int[]{128,1024};}
        @Implementation protected int setCaptureSize(int size){return 0;}
        @Implementation protected int setMeasurementMode(int mode){return Visualizer.ERROR;}
        @Implementation protected int setScalingMode(int mode){return 0;}
        @Implementation protected int setEnabled(boolean enabled){return 0;}
        @Implementation protected int getSamplingRate(){return 48000000;}
        @Implementation protected int getFft(byte[] fft){
            Arrays.fill(fft,(byte)0);
            int b=bin;
            if(b>0)fft[2*b]=80;
            return fail?Visualizer.ERROR:Visualizer.SUCCESS;
        }
        @Implementation protected void release(){}
    }
    ActivityController<ClockActivity> ctl;
    ClockActivity a;
    MediaController first;
    MediaController make(String app,String name){
        MediaSession session=new MediaSession(a,app);
        MediaController c=new MediaController(a,session.getSessionToken());
        shadowOf(c).setPackageName(app);
        if(name!=null)shadowOf(c).setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE,name).build());
        status(c,PlaybackState.STATE_PLAYING);
        return c;
    }
    void status(MediaController c,int state){
        shadowOf(c).setPlaybackState(new PlaybackState.Builder()
                .setState(state,18000,1,SystemClock.elapsedRealtime()).build());
    }
    void waitFor(Spectrum.State state){
        for(int i=0;i<80&&a.live.spectrum.state()!=state;i++){
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(32));
            Thread.yield();
        }
        assertEquals(state,a.live.spectrum.state());
    }
    @Before public void open(){
        Output.bin=2;Output.fail=false;Output.opens=0;
        ctl=Robolectric.buildActivity(ClockActivity.class).setup();
        a=ctl.get();a.face.setRunning(false);
        shadowOf(a.getSystemService(NotificationManager.class)).setNotificationListenerAccessGranted(a.listener(),true);
        shadowOf(a.getApplication()).grantPermissions(Manifest.permission.RECORD_AUDIO);
        first=make("example.audio.first","Track");
        a.live.start();a.prefs.react=true;a.prefs.style=0;
    }
    @After public void close(){ctl.close();}
    @Test public void followsSessionsClearsOldBandsAndNeverNeedsAppSpecificData(){
        a.live.watch(Collections.singletonList(first));waitFor(Spectrum.State.ACTIVE);
        assertTrue(a.face.sound.bands[1]>.2f);
        MediaController second=make("test.unknown.player","Track");
        status(first,PlaybackState.STATE_PAUSED);
        Output.bin=197;
        a.live.watch(Arrays.asList(first,second));
        assertNull(a.face.sound);
        waitFor(Spectrum.State.ACTIVE);
        assertSame(second,a.live.selected);
        assertEquals(0,a.face.sound.bands[1],0);
        assertEquals(0,a.face.sound.bpm);
        status(second,PlaybackState.STATE_PAUSED);a.live.showTrack();
        waitFor(Spectrum.State.PAUSED);assertNull(a.face.sound);
        a.live.watch(Collections.singletonList(make("local.third",null)));
        waitFor(Spectrum.State.ACTIVE);
        assertFalse(a.face.song.title.isEmpty());
    }
    @Test public void disabledProtectedRemoteAndPermissionDeniedNeverOpenAudio(){
        a.prefs.react=false;
        a.live.watch(Collections.singletonList(first));waitFor(Spectrum.State.OFF);
        a.prefs.react=true;a.prefs.style=3;a.live.updateSpectrum();waitFor(Spectrum.State.PLAIN);
        a.prefs.style=0;a.face.protect(true,false);a.live.updateSpectrum();waitFor(Spectrum.State.PROTECTED);
        a.face.protect(false,false);
        shadowOf(first).setPlaybackInfo(PlaybackInfoBuilder.newBuilder()
                .setVolumeType(MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setMaxVolume(10).setCurrentVolume(5).build());
        a.live.showTrack();waitFor(Spectrum.State.REMOTE);
        shadowOf(a.getApplication()).denyPermissions(Manifest.permission.RECORD_AUDIO);
        a.live.updateSpectrum();waitFor(Spectrum.State.PERMISSION);
        assertEquals(0,Output.opens);assertNull(a.face.sound);
    }
    @Test public void quietSignalRecoversAndFailureCannotLeaveStaleMotion(){
        Output.bin=0;
        shadowOf(a.live.manager).addController(first);
        a.live.requestSessions();waitFor(Spectrum.State.SILENT);assertNull(a.face.sound);
        Output.bin=3;waitFor(Spectrum.State.ACTIVE);assertNotNull(a.face.sound);
        Output.fail=true;waitFor(Spectrum.State.UNAVAILABLE);assertNull(a.face.sound);
        a.live.stop();assertEquals(Spectrum.State.OFF,a.live.spectrum.state());
    }
    @Test public void connectionPanelReceivesLiveStatusAndReleasesOnExit(){
        shadowOf(a.live.manager).addController(first);
        ClockTest.measure(a.root,2448,1848);a.openOptions();ClockTest.measure(a.root,2448,1848);
        a.panel.tabs[2].performClick();waitFor(Spectrum.State.ACTIVE);
        assertTrue(a.panel.signalLabel.getText().toString().contains("소리 감지"));
        assertNull(a.face.sound);
        a.panel.tabs[0].performClick();
        assertFalse(a.live.started);
        a.finishOptions();waitFor(Spectrum.State.ACTIVE);assertNotNull(a.face.sound);
        ctl.pause();assertNull(a.face.sound);assertFalse(a.live.started);
    }
}
