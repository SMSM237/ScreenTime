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
        for(float v:values){assertTrue(v>=0&&v<=1);top=Math.max(v,top);}
        return top;
    }
    private static byte[] tone(int bin,int strength){
        byte[] fft=new byte[1024];fft[bin*2]=(byte)strength;return fft;
    }
    private static Bitmap draw(int style,AudioPulse.Frame signal){
        Bitmap image=Bitmap.createBitmap(380,72,Bitmap.Config.ARGB_8888);
        new Rhythm().draw(new Canvas(image),10,36,360,46,style,.45f,0xff9fe9d1,signal,false);
        return image;
    }
    @Test public void silentAndUnavailableAreExactlyThePlainProgressBar(){
        AudioPulse input=new AudioPulse(1024,48000);
        byte[] empty=tone(0,111);empty[1]=99; // Ignore DC and Nyquist
        Bitmap plain=draw(3,null);
        for(int style=0;style<4;style++){
            assertTrue(plain.sameAs(draw(style,input.update(empty,1,style*25))));
            assertTrue(plain.sameAs(draw(style,null)));
        }
        input.update(tone(2,110),1,125);
        assertNull(input.update(empty,0,300));
        assertNull(input.update(empty,0,9250));
        assertNull(input.update(tone(2,110),0,9350));
    }
    @Test public void measuredFramesDriveAllThreeStyles(){
        AudioPulse input=new AudioPulse(1024,48000);
        AudioPulse.Frame soft=input.update(tone(2,92),AudioPulse.loudness(-4900,-3600),0);
        AudioPulse.Frame kick=input.update(tone(2,118),AudioPulse.loudness(-880,-230),200);
        assertTrue(max(kick.bands)>2*max(soft.bands));
        assertTrue(kick.pulse>soft.pulse);
        for(int i=0;i<4;i++){
            assertEquals(i==3,draw(i,soft).sameAs(draw(i,kick)));
            assertEquals(i==3,draw(i,kick).sameAs(draw(3,null)));
        }
        assertTrue(Spectrum.State.ACTIVE.label(120).contains("120 BPM"));
        assertFalse(Spectrum.State.SILENT.label(120).contains("BPM"));
    }
    @Test public void bassAndTrebleOccupyDifferentBands(){
        AudioPulse input=new AudioPulse(1024,48000);
        AudioPulse.Frame bass=input.update(tone(2,90),.82f,0);
        input.reset();
        AudioPulse.Frame treble=input.update(tone(206,90),.82f,30);
        assertTrue(bass.bands[1]>.5f&&treble.bands[1]==0);
        assertTrue(max(treble.bands)>.5f);
        assertFalse(draw(0,bass).sameAs(draw(0,treble)));
        assertFalse(draw(2,bass).sameAs(draw(2,treble)));
    }
    @Test public void sameSignalDifferentTitlesAndPositionsNeverGenerateMotion(){
        Song first=new Song("Intro",180000,0,0,1,0,"Alpha","A","1","p1");
        Song second=new Song("Chorus",210000,0,0,1,0,"Beta","B","2","p2");
        assertFalse(first.sameTrack(second));
        Bitmap a=Bitmap.createBitmap(1224,260,Bitmap.Config.ARGB_8888);
        Bitmap b=Bitmap.createBitmap(1224,260,Bitmap.Config.ARGB_8888);
        Options options=new Options(org.robolectric.RuntimeEnvironment.getApplication());
        for(int style=0;style<4;style++){
            options.style=style;
            new Rail().player(new Canvas(a),first,260,30,90000,1,options,null,0);
            new Rail().player(new Canvas(b),second,260,8600,105000,3,options,null,0);
            // Same progress fraction but different elapsed time and track identity.
            assertTrue(Bitmap.createBitmap(a,862,80,322,75).sameAs(Bitmap.createBitmap(b,862,80,322,75)));
        }
    }
    @Test public void noPhantomBeatsDuringSustain(){
        AudioPulse in=new AudioPulse(1024,48000);
        byte[] held=tone(2,100);
        for(int ms=0;ms<14000;ms+=25){
            AudioPulse.Frame f=in.update(held,1,ms);
            assertEquals(0,f.bpm);
            if(ms>=1100)assertEquals(0,f.pulse,.001);
        }
    }
    @Test public void periodicAttacksWithoutMetadata(){
        for(int target:new int[]{60,75,90,100,110,120,135,160,180}){
            AudioPulse in=new AudioPulse(1024,48000);
            byte[] fft=tone(20,12);
            int beats=0;
            float previous=0;
            for(int time=0;time<12000;time+=25){
                double phase=(time*target%60000)/(double)target;
                fft[4]=(byte)(100*Math.exp(-phase/52));
                AudioPulse.Frame f=in.update(fft,.89f,time);
                if(time>4900)assertEquals("target "+target,target,f.bpm,3);
                if(f.pulse>previous&&f.pulse>.45f){
                    beats++;
                    assertTrue("unexpected pulse at "+time,phase<26);
                }
                previous=f.pulse;
            }
            assertEquals(target/5,beats);
        }
    }
    @Test public void absentDownbeatIsNeverFilledInAndSeekClearsHistory(){
        AudioPulse input=new AudioPulse(1024,48000);
        byte[] fft=tone(28,12);
        for(int ms=0;ms<=6500;ms+=25){
            fft[4]=(byte)(ms%500==0&&ms!=6000?98:0);
            AudioPulse.Frame f=input.update(fft,1,ms);
            if(ms==6000){assertEquals(120,f.bpm,2);assertTrue(f.pulse<.03f);}
        }
        input.reset();
        AudioPulse.Frame after=input.update(fft,1,6600);
        assertEquals(0,after.bpm);
        for(int i=0;i<after.history.length-1;i++)assertEquals(0,after.history[i],0);
    }
    @Test public void tempoFollowsTheNewSectionWithoutSeek(){
        AudioPulse input=new AudioPulse(1024,48000);
        byte[] fft=tone(20,12);
        AudioPulse.Frame result=null;
        for(int ms=0;ms<20500;ms+=25){
            int beat=ms<10000?500:750;
            fft[6]=(byte)((ms-10000)%beat==0?110:0);
            result=input.update(fft,1,ms);
            if(ms==9500)assertEquals(120,result.bpm,2);
        }
        assertEquals(80,result.bpm,2);
    }
}
