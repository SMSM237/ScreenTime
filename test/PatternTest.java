package kr.smsm.sigak;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=37)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PatternTest {
    private static float max(float[] values){
        float top=0;
        for(float v:values)top=Math.max(v,top);
        return top;
    }
    private static float[] profile(Song song,double seconds){
        float[] levels=new float[Rhythm.COUNT],motion=new float[Rhythm.COUNT];
        new TrackPattern(levels.length).sample(song.seed,seconds,levels.length,levels,motion);
        return levels;
    }
    private static double distance(float[] a,float[] b) {
        double total=0;
        for(int i=0;i<a.length;i++)total+=Math.abs(a[i]-b[i]);
        return total/a.length;
    }
    @Test public void differentSongsAndSectionsReconstructAfterSeeking(){
        Song first=new Song("Intro",180000,0,100,1,0,"Alpha","Album","abc","player");
        Song second=new Song("Intro",180000,0,100,1,0,"Beta","Album","xyz","player");
        Song sought=new Song("Intro",180000,83000,9000,1,0,"Alpha","Album","abc","player");
        assertFalse(first.sameTrack(second));
        assertTrue(first.sameTrack(sought));
        float[] original=profile(first,83);
        assertArrayEquals(original,profile(sought,sought.playhead(9000)*.001),0f);
        assertTrue(distance(original,profile(second,83))>.06);
        assertTrue(distance(original,profile(first,14))>.06);
        assertTrue(distance(original,profile(first,83.016))<.05);
    }
    @Test public void noStepAtPhraseBoundaries(){
        Song track=Song.sample(0,0,0);
        float[] last=profile(track,0);
        for(int i=1;i<=6000;i++){
            float[] current=profile(track,i*.01);
            for(float value:current)assertTrue(value>=0&&value<=1);
            assertTrue("step at "+i,distance(last,current)<.065);
            last=current;
        }
    }
    @Test public void dynamicsSilenceAndRouteWithoutSamples(){
        byte[] empty=new byte[1024],bass=new byte[1024];
        bass[4]=100;
        Spectrum.Envelope envelope=new Spectrum.Envelope();
        assertNull(envelope.update(empty,1));
        float[] soft=envelope.update(bass,Spectrum.loudness(-4900,-3600));
        float[] kick=envelope.update(bass,Spectrum.loudness(-880,-230));
        assertTrue(max(kick)>2*max(soft));
        for(int i=0;i<25;i++)assertNotNull(envelope.update(empty,0));
        assertTrue(max(envelope.levels)<.005f);
        envelope.reset();
        assertNull(envelope.update(empty,0));
    }
    private static Bitmap draw(int style,double seconds,int seed,float[] energy){
        Bitmap image=Bitmap.createBitmap(380,72,Bitmap.Config.ARGB_8888);
        new Rhythm().draw(new Canvas(image),10,36,360,46,style,.45f,0xff9fe9d1,seconds,seed,energy,false);
        return image;
    }
    @Test public void threeStylesRespondToFrequencyAndOffStaysPlain(){
        float[] bass=new float[24],high=new float[24];
        byte[] a=new byte[1024],b=new byte[1024];
        a[6]=99;b[412]=99;
        assertTrue(Spectrum.measure(a,bass));assertTrue(Spectrum.measure(b,high));
        for(int style=0;style<4;style++){
            Bitmap low=draw(style,8,10,bass);
            // Equal audio at different times should not acquire a simulated beat.
            assertTrue(low.sameAs(draw(style,36,72,bass)));
            assertEquals(style==3,low.sameAs(draw(style,8,10,high)));
            assertEquals(style==3,draw(style,8,10,null).sameAs(draw(style,52,10,null)));
            assertEquals(style==3,draw(style,8,10,null).sameAs(draw(style,8,72,null)));
        }
    }

    @Test public void sectionChangesAreLargeEnoughToSee(){
        int n=Rhythm.COUNT;
        TrackPattern profile=new TrackPattern(n);
        float[] a=new float[n],b=new float[n],m=new float[n],w=new float[n];
        int similar=0,count=0;
        double change=0,wave=0;
        for(int seed=1;seed<=50;seed++){
            for(int t=0;t<180;t++){
                profile.sample(seed,t,n,a,m);
                profile.sample(seed,t+6,n,b,w);
                double delta=distance(a,b);
                if(delta<.15)similar++;
                change+=delta;wave+=distance(m,w);count++;
            }
        }
        assertTrue("bars "+change/count,change/count>.29);
        assertTrue("wave and dots "+wave/count,wave/count>.31);
        assertTrue("similar "+similar,similar<count*.1);
    }
    @Test public void transientsStandOutEvenWithNearlyConstantVolume(){
        Spectrum.Envelope e=new Spectrum.Envelope();
        byte[] fft=new byte[1024];
        for(int i=2;i<fft.length;i+=2)fft[i]=14;
        for(int i=0;i<80;i++)e.update(fft,.74f);
        float[] bed=e.levels.clone();
        fft[4]=62;
        float[] accent=e.update(fft,.74f);
        assertTrue(max(accent)>max(bed)+.28f);
        assertTrue(accent[1]>accent[18]+.28f);
        assertTrue(Spectrum.loudness(-150,-50)>Spectrum.loudness(-1150,-50)+.14f);
        e.reset();
        assertArrayEquals(new Spectrum.Envelope().update(fft,.74f),e.update(fft,.74f),0f);
    }
}
