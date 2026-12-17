package kr.smsm.sigak;

import java.util.Arrays;

/** Consumes Visualizer FFT snapshots in time order. No player metadata is used. */
final class AudioPulse {
    static final int BANDS=24, HISTORY=59;
    static final class Frame {
        final float[] bands,history;
        final float pulse;
        final int bpm;
        Frame(float[] bands,float[] history,float pulse,int bpm){
            this.bands=bands.clone();this.history=history.clone();
            this.pulse=pulse;this.bpm=bpm;
        }
    }
    private final BeatTracker beats=new BeatTracker();
    private final int[] edges=new int[BANDS+1];
    private final float[] previous=new float[BANDS],slow=new float[BANDS],fast=new float[BANDS];
    private final float[] levels=new float[BANDS],history=new float[HISTORY];
    private final int bassEnd;
    private long lastSignal=-1,lastTime=-1;
    private float volume,baseline,accent;
    private boolean visible;

    AudioPulse(int size,int sampleRateHz){
        // FFT byte 0 is DC and byte 1 is Nyquist. Bin 1 starts at byte 2.
        int rate=sampleRateHz>0?sampleRateHz:48000;
        int end=Math.min(size/2,Math.max(BANDS+1,Math.round(size*16000f/rate)));
        edges[0]=1;
        for(int i=1;i<=BANDS;i++){
            int edge=(int)Math.round(Math.pow(end,i/(double)BANDS));
            edges[i]=Math.min(end-(BANDS-i),Math.max(edges[i-1]+1,edge));
        }
        bassEnd=Math.max(2,1+Math.round(size*200f/rate));
    }
    private static float clip(float v){return Math.max(0,Math.min(1,v));}
    static float loudness(int rms,int peak){
        if(rms==0 && peak==0)return 1;
        float body=clip((rms+5900)/5800f);
        return .74f*body*(.35f+.65f*body)+.26f*clip((peak+4500)/4400f);
    }
    void reset(){
        lastTime=lastSignal=-1;visible=false;baseline=volume=accent=0;
        Arrays.fill(previous,0);Arrays.fill(fast,0);Arrays.fill(slow,0);Arrays.fill(history,0);
        beats.clear();
    }
    Frame update(byte[] fft,float strength,long now){
        if(lastTime>=0&&(now<lastTime||now-lastTime>360))reset();
        long dt=lastTime<0?25:Math.max(1,now-lastTime);
        lastTime=now;
        float decay=(float)Math.exp(-dt/110f),adapt=1-(float)Math.exp(-dt/1050f);
        float bass=0,rise=0,flux=0,mean=0,peak=0,rawPeak=0;
        for(int i=0;i<BANDS;i++){
            int square=0;
            for(int b=edges[i];b<edges[i+1];b++){
                int re=fft[2*b],im=fft[2*b+1];
                square=Math.max(square,re*re+im*im);
            }
            float value=square>1?clip((float)Math.log1p(Math.sqrt(square))/4.8f*strength):0;
            float change=Math.max(0,value-previous[i]);
            previous[i]=value;
            if(edges[i]<bassEnd)bass=Math.max(bass,change);
            rise=Math.max(rise,change);flux+=change;
            rawPeak=Math.max(rawPeak,value);
            fast[i]+=(value-fast[i])*(value>fast[i]?.83f:1-decay);
            mean+=fast[i];peak=Math.max(peak,fast[i]);
        }
        mean/=BANDS;
        boolean signal=rawPeak>.012f;
        if(signal)lastSignal=now;
        // Keep tempo across rests, but clear the drawing when input goes quiet.
        if(lastSignal<0||now-lastSignal>=160){
            if(visible){
                Arrays.fill(history,0);Arrays.fill(fast,0);baseline=volume=accent=0;
                visible=false;
            }
            if(lastSignal>=0&&now-lastSignal>2100)reset();
            return null;
        }
        float transientStrength=beats.observe(now,.48f*bass+.32f*rise+.93f*flux/BANDS,bass);
        accent=Math.max(transientStrength,accent*decay);
        for(int i=0;i<BANDS;i++){
            float v=fast[i];
            if(!visible)slow[i]=v;
            float contrast=(v-mean)*.47f+(v-slow[i])*1.12f;
            levels[i]=clip(Math.max(.23f*v,.73f*v+contrast)*(1+.62f*accent));
            slow[i]+=adapt*(v-slow[i]);
        }
        // A short trace of measured amplitude changes. No oscillator or
        // generated waveform: a sustained note settles, a fresh beat rises.
        float energy=.62f*peak+.38f*mean;
        baseline+=(energy-baseline)*(1-(float)Math.exp(-dt/175f));
        volume+=(energy-volume)*(energy>volume?.87f:.42f);
        System.arraycopy(history,1,history,0,HISTORY-1);
        history[HISTORY-1]=Math.max(-1,Math.min(1,2.15f*(baseline-volume)-.49f*accent));
        visible=true;
        return new Frame(levels,history,accent,beats.bpm(now));
    }
}
