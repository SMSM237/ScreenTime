package kr.smsm.sigak;

/** Reconstructible, allocation-free motion when the device output is unavailable.
 *  The synthetic tempo is a drawing parameter, not a measured BPM. */
final class TrackPattern {
    private static final double TAU = 2 * Math.PI;
    private static float unit(int seed, int index) {
        int x = seed + 0x9e3779b9 * index;
        x ^= x >>> 16;
        x *= 0x7feb352d;
        x ^= x >>> 15;
        x *= 0x846ca68b;
        return ((x ^ (x >>> 16)) >>> 8) * 0x1.0p-24f;
    }

    private static float mix(float a,float b,float amount) {
        return a+(b-a)*amount;
    }

    private static float noise(int seed,double x) {
        int i=(int)Math.floor(x);
        return mix(unit(seed,i),unit(seed,i+1),Rail.smooth((float)(x-i)));
    }

    // A new envelope, pulse subdivision and spacing for each 16-beat phrase.
    private static void phrase(int seed,int index,double beat,int count,float[] level,float[] motion) {
        int key=seed ^ (index*0x632be5ab);
        int shape=(int)(unit(key,3)*5);
        float focus=.13f+.74f*unit(key,7);
        float density=3+9*unit(key,11);
        float power=.45f+.54f*unit(key,13);
        float rate=unit(key,17)<.38f?2:1;
        double step=beat*rate;
        float attack=(float)(.5+.5*Math.cos(TAU*step));
        float hit=attack*attack*(.32f+.68f*noise(key+183,step));
        float intensity=power*(.51f+.32f*noise(key+29,beat*.53)+.36f*hit);
        float width=2.0f+unit(key,21)*4;
        double travel=beat*(.41+unit(key,31)*.51);
        double cycles=(count<20?1.35:2.7)+unit(key,37)*(count<20?1.2:4.1);
        for(int i=0;i<count;i++){
            float t=i/(float)(count-1);
            float grain=noise(key+41,t*density+travel);
            float envelope;
            switch(shape){
                case 0: envelope=1f-.88f*t; break;
                case 1: envelope=.13f+.87f*t; break;
                case 2: envelope=1-Math.min(.92f,Math.abs(t-focus)*width);break;
                case 3: envelope=.14f+.86f*Math.abs(2*t-1);break;
                default: envelope=noise(key+51,t*4.2+beat*.15);
            }
            float accent=noise(key+59+i*983,step*1.5);
            float value=(.19f+.83f*envelope)*(.36f+.7f*grain)+.18f*accent;
            level[i]=Rail.clamp(.038f+value*intensity*(.8f+.42f*accent));
            motion[i]=level[i]*(float)Math.sin(TAU*(cycles*t-travel*.59+grain*.18));
        }
    }

    private final float[] nextLevel,nextMotion;
    TrackPattern(int count) {
        nextLevel=new float[count];
        nextMotion=new float[count];
    }

    void sample(int seed,double seconds,int n,float[] level,float[] motion) {
        double beat=Math.max(0,seconds)*(72+unit(seed,0)*82)/60;
        int index=(int)Math.floor(beat/16);
        phrase(seed,index,beat,n,level,motion);
        double phase=beat-16d*index;
        if(phase<=14)return;
        float k=Rail.smooth((float)((phase-14)*.5));
        phrase(seed,index+1,beat,n,nextLevel,nextMotion);
        for(int i=0;i<n;i++){
            level[i]=mix(level[i],nextLevel[i],k);
            motion[i]=mix(motion[i],nextMotion[i],k);
        }
    }

    // Real mode uses measured bands for both the height and the wave shape.
    // Silence contracts the drawing to the base line. No automatic beat is mixed in.
    static void live(float[] bands,int n,float[] level,float[] motion) {
        for(int i=0;i<n;i++){
            float at=(bands.length-1)*i/(float)(n-1);
            int lo=(int)at,hi=Math.min(lo+1,bands.length-1);
            float k=Rail.smooth(at-lo);
            float a=Rail.clamp(mix(bands[lo],bands[hi],k));
            level[i]=a;
            // Alternating lobes, shaped only by the spectrum. High and low
            // frequencies occupy opposite ends of the scrubber.
            motion[i]=mix((lo&1)==0?bands[lo]:-bands[lo],
                          (hi&1)==0?bands[hi]:-bands[hi],k);
        }
    }
}
