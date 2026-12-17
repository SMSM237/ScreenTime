package kr.smsm.sigak;

import android.media.audiofx.Visualizer;
import android.os.*;
import java.util.Arrays;

/** Optional device output analysis. Only the smoothed band levels reach the UI. */
final class Spectrum {
    private final Face face;
    private final ClockActivity activity;
    private final Handler main=new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Reader reader;
    private int generation;
    private volatile int segment;
    private boolean warned;
    Spectrum(ClockActivity screen,Face dial){activity=screen;face=dial;}
    void start(){
        if(thread!=null)return;
        final int token=++generation;
        thread=new HandlerThread("ScreenTime-display");
        thread.start();
        reader=new Reader(new Handler(thread.getLooper()),token);
        reader.begin();
    }
    void reset(){
        // Do not let queued samples from a previous song or seek repaint this one.
        segment++;
        face.sound=null;
    }
    void stop(){
        generation++;
        if(thread!=null){
            Reader current=reader;
            current.worker.removeCallbacks(current);
            current.worker.post(current::release);
            thread.quitSafely();thread=null;reader=null;
        }
        face.sound=null;
        main.removeCallbacksAndMessages(null);
    }
    private final class Reader implements Runnable {
        final Handler worker;
        final int token;
        final Envelope envelope=new Envelope();
        Visualizer fx;
        Visualizer.MeasurementPeakRms meter;
        byte[] frequency;
        int lastSegment;
        Reader(Handler h,int id){worker=h;token=id;}
        void begin(){
            worker.post(()->{
                try{
                    fx=new Visualizer(0);
                    int[] range=Visualizer.getCaptureSizeRange();
                    int count=Math.min(1024,range[1]);
                    // Some routes expose the FFT but not the loudness meter.
                    try {
                        if(fx.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS)==Visualizer.SUCCESS)
                            meter=new Visualizer.MeasurementPeakRms();
                    } catch(RuntimeException|LinkageError unavailable) { meter=null; }
                    if(fx.setCaptureSize(count)!=Visualizer.SUCCESS||fx.setEnabled(true)!=Visualizer.SUCCESS){
                        fallback();return;
                    }
                    frequency=new byte[count];run();
                }catch(RuntimeException|LinkageError unavailable){fallback();}
            });
        }
        void release(){
            if(fx!=null){
                try{fx.setEnabled(false);}catch(RuntimeException ignored){}
                try{fx.release();}catch(RuntimeException ignored){}
                fx=null;
            }
        }
        void fallback(){
            release();
            main.post(()->{
                if(token!=generation)return;
                stop();
                face.invalidate();
                if(!warned){warned=true;activity.toast("출력 분석을 지원하지 않아 곡과 구간별 패턴을 사용합니다.");}
            });
        }
        float strength(){
            if(meter!=null){
                try {
                    if(fx.getMeasurementPeakRms(meter)==Visualizer.SUCCESS)
                        return loudness(meter.mRms,meter.mPeak);
                } catch(RuntimeException|LinkageError unsupported) { meter=null; }
            }
            return 1;
        }
        @Override public void run(){
            try{
                int stamp=segment;
                if(stamp!=lastSegment){envelope.reset();lastSegment=stamp;}
                if(fx.getFft(frequency)!=Visualizer.SUCCESS){fallback();return;}
                float[] result=envelope.update(frequency,strength());
                main.post(()->{
                    if(token!=generation||stamp!=segment)return;
                    if(result!=null||face.sound!=null){
                        face.sound=result;
                        face.postInvalidateOnAnimation();
                    }
                });
                if(!worker.postDelayed(this,36))release();
            }catch(RuntimeException|LinkageError ignored){fallback();}
        }
    }

    // Visualizer levels are in millibels. Keep transient peaks visible even in a quiet passage.
    static float loudness(int rms,int peak){
        if(rms==0 && peak==0)return 1;
        return .76f*Rail.clamp((rms+6100)/4900f)+.24f*Rail.clamp((peak+4700)/4200f);
    }

    static final class Envelope {
        final float[] levels=new float[24];
        private boolean received;
        void reset(){Arrays.fill(levels,0);received=false;}
        float[] update(byte[] fft,float strength){
            boolean signal=measure(fft,levels,strength);
            received|=signal;
            // An unsupported route can return zero forever. Once sound has been
            // measured, actual silence should settle rather than start a fake beat.
            return received?levels.clone():null;
        }
    }
    static boolean measure(byte[] fft,float[] envelope){return measure(fft,envelope,1);}
    static boolean measure(byte[] fft,float[] envelope,float strength) {
        boolean active=false;
        int end=Math.max(2,fft.length/3),left=1;
        for(int i=0;i<envelope.length;i++){
            int right=Math.min(fft.length/2,Math.max(left+1,
                    (int)Math.round(Math.pow(end,(double)(i+1)/envelope.length))));
            int peak=0;
            for(int b=left;b<right;b++){
                int re=fft[b*2],im=fft[b*2+1];
                peak=Math.max(peak,re*re+im*im);
            }
            if(peak>1)active=true;
            float magnitude=peak>1?(float)Math.log1p(Math.sqrt(peak)-1)/4.55f:0;
            float level=Rail.clamp(magnitude*strength);
            // A fast attack and slower release keep drums distinct without flicker.
            envelope[i]+=(level-envelope[i])*(level>envelope[i]?.83f:.235f);
            left=right;
        }
        return active;
    }
}
