package kr.smsm.sigak;

import android.media.audiofx.Visualizer;
import android.os.*;

/**
 * Optional device output FFT. No microphone source, recorder, file output or network.
 * The clock receives only 24 smoothed frequency magnitudes while music is active.
 */
final class Spectrum {
    private final Face face;
    private final ClockActivity activity;
    private final Handler main=new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Reader reader;
    private int generation;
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
        final float[] levels=new float[24];
        Visualizer fx;
        byte[] frequency;
        int quiet;
        Reader(Handler h,int id){worker=h;token=id;}
        void begin(){
            worker.post(()->{
                try{
                    fx=new Visualizer(0);
                    int[] range=Visualizer.getCaptureSizeRange();
                    int count=Math.min(1024,range[1]);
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
                face.sound=null;
                if(!warned){warned=true;activity.toast("오디오 출력을 읽을 수 없어 곡별 모션으로 표시합니다.");}
            });
        }
        @Override public void run(){
            try{
                if(fx.getFft(frequency)!=Visualizer.SUCCESS){fallback();return;}
                boolean signal=measure(frequency,levels);
                quiet=signal?0:quiet+1;
                float[] result=quiet>12?null:levels.clone();
                main.post(()->{
                    if(token==generation)face.sound=result;
                });
                if(!worker.postDelayed(this,36))release();
            }catch(RuntimeException|LinkageError ignored){fallback();}
        }
    }
    static boolean measure(byte[] fft,float[] envelope) {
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
            float level=(float)Math.min(1,Math.log1p(Math.sqrt(peak))/4.72);
            envelope[i]+=(level-envelope[i])*(level>envelope[i]?.68f:.175f);
            left=right;
        }
        return active;
    }
}
