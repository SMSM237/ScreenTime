package kr.smsm.sigak;

import android.media.audiofx.Visualizer;
import android.os.*;

/** Local output mix only. No microphone recording, streaming service API or audio storage. */
final class Spectrum {
    enum State {
        OFF("꺼짐 · 직선 표시"), ACCESS("알림 접근 필요"), PERMISSION("마이크 권한 필요"),
        PLAIN("디자인에서 패턴 선택"), WAITING("음악 재생 대기"), PAUSED("일시정지"),
        REMOTE("원격 재생 · 직선 표시"), PROTECTED("화면 보호 중"),
        STARTING("출력 신호 확인 중"), SILENT("신호 없음 · 직선 표시"),
        ACTIVE("소리 감지 · 박자 확인 중"), UNAVAILABLE("분석 불가 · 직선 표시");
        final String text;
        State(String label){text=label;}
        String label(int bpm){
            return this==ACTIVE&&bpm>0?"소리 감지 · 약 "+bpm+" BPM":text;
        }
    }

    private final Face face;
    private final ClockActivity activity;
    private final Handler main=new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Handler worker;
    private volatile Reader reader;
    private volatile int segment;
    private final Runnable stale=()->{
        if(reader!=null&&state()==State.ACTIVE)display(State.SILENT,null);
    };
    private State current=State.OFF;
    State state(){return current;}
    Spectrum(ClockActivity screen,Face dial){activity=screen;face=dial;}

    void start(){
        if(reader!=null)return;
        if(worker==null){
            thread=new HandlerThread("ScreenTime-output");
            thread.start();
            worker=new Handler(thread.getLooper());
        }
        display(State.STARTING,null);
        reader=new Reader();
        worker.post(reader);
    }
    void reset(){
        segment++;
        if(reader!=null)display(State.STARTING,null);
    }
    void stop(State reason){
        Reader active=reader;
        if(active!=null){
            reader=null;
            worker.removeCallbacks(active);
            worker.post(active::release);
        }
        display(reason,null);
    }
    void dispose(){
        stop(State.OFF);
        if(thread!=null){thread.quitSafely();thread=null;worker=null;}
    }
    private void display(State state,AudioPulse.Frame frame){
        current=state;
        main.removeCallbacks(stale);
        if(frame!=null)main.postDelayed(stale,450);
        if(activity.options){
            activity.panel.analysisChanged(state,frame);
        }else if(frame!=null||face.sound!=null){
            face.sound=frame;face.postInvalidateOnAnimation();
        }
    }
    // All native calls including release are serialized, even on fast app changes.
    private final class Reader implements Runnable {
        Visualizer fx;
        Visualizer.MeasurementPeakRms meter;
        byte[] frequency;
        AudioPulse analyzer;
        int lastSegment=-1;
        long started,quietSince;
        boolean received;
        State reported;
        void open(){
            fx=new Visualizer(0);
            int[] range=Visualizer.getCaptureSizeRange();
            int count=Math.max(range[0],Math.min(1024,range[1]));
            if(count<64||fx.setCaptureSize(count)!=Visualizer.SUCCESS)
                throw new IllegalStateException("Unsupported FFT size");
            try {
                if(fx.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS)==Visualizer.SUCCESS)
                    meter=new Visualizer.MeasurementPeakRms();
            }catch(RuntimeException|LinkageError ignored){meter=null;}
            if(meter==null){
                try{fx.setScalingMode(Visualizer.SCALING_MODE_AS_PLAYED);}
                catch(RuntimeException|LinkageError ignored){}
            }
            if(fx.setEnabled(true)!=Visualizer.SUCCESS)throw new IllegalStateException("Output unavailable");
            frequency=new byte[count];
            analyzer=new AudioPulse(count,fx.getSamplingRate()/1000);
            lastSegment=-1;
        }
        void release(){
            if(fx!=null){
                try{fx.setEnabled(false);}catch(RuntimeException|LinkageError ignored){}
                try{fx.release();}catch(RuntimeException|LinkageError ignored){}
                fx=null;
            }
            meter=null;frequency=null;analyzer=null;
        }
        float strength(){
            if(meter!=null){
                try{
                    if(fx.getMeasurementPeakRms(meter)==Visualizer.SUCCESS)
                        return AudioPulse.loudness(meter.mRms,meter.mPeak);
                }catch(RuntimeException|LinkageError ignored){meter=null;}
            }
            return 1;
        }
        void publish(int stamp,State state,AudioPulse.Frame sample){
            if(state==reported&&sample==null)return;
            reported=state;
            main.post(()->{
                if(reader==this&&stamp==segment)display(state,sample);
            });
        }
        @Override public void run(){
            if(reader!=this)return;
            int stamp=segment;
            long now=SystemClock.elapsedRealtime();
            int delay=25;
            try{
                if(fx==null)open();
                if(lastSegment!=stamp){
                    analyzer.reset();lastSegment=stamp;
                    started=quietSince=now;received=false;reported=null;
                }
                if(fx.getFft(frequency)!=Visualizer.SUCCESS)throw new IllegalStateException("No FFT");
                AudioPulse.Frame frame=analyzer.update(frequency,strength(),now);
                if(frame!=null){
                    received=true;quietSince=now;
                    publish(stamp,State.ACTIVE,frame);
                }else{
                    publish(stamp,received||now-started>1100?State.SILENT:State.STARTING,null);
                    if(now-quietSince>=1800)delay=80;
                }
            }catch(RuntimeException|LinkageError missing){
                release();
                publish(stamp,State.UNAVAILABLE,null);
                delay=8000;
            }
            Handler queue=worker;
            if(reader==this&&queue!=null)queue.postDelayed(this,delay);
        }
    }
}
