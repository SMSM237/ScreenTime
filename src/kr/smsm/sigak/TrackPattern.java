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

    private static float hill(float x,float center,float radius) {
        return Rail.smooth(1-Math.abs(x-center)/radius);
    }
    private static float pulse(double phase) {
        return (float)(.5+.5*Math.cos(TAU*phase));
    }

    // Visit each of eight distinct silhouettes once per group. An odd stride
    // alternates the two families even when a new group changes direction.
    private static void phrase(int seed,int index,double beat,int count,float[] level,float[] motion) {
        int group=seed^(index/8)*0x6a09e667;
        int stride=1+2*(int)(unit(group,24)*4);
        int shape=(((int)(unit(group,5)*4)*2+(seed&1))+index*stride)&7;
        int key=seed^(index*0x632be5ab);
        float travel=(float)Math.sin(TAU*(beat*.12+unit(key,11)));
        float focus=.5f+.115f*travel;
        float width=.25f+.14f*unit(key,7);
        float hit=pulse(beat+unit(key,1));
        float strength=(.65f+.16f*hit*hit+.23f*noise(key,beat*.69))*(.81f+.21f*unit(key,44));
        float spacing=unit(key,17)*3+5;
        double cycles=(shape%2==0?1.8:4.8)+unit(key,31)*(shape%2==0?1.7:3.7);
        if(count<20)cycles*=.44;
        double phase=beat*(.22+.23*unit(key,21))*((shape&2)==0?-1:1);
        for(int i=0;i<count;i++){
            float t=i/(float)(count-1);
            float envelope;
            switch(shape){
                case 0: envelope=hill(t,focus,width+.08f);break;
                case 1: envelope=hill(t,.14f+.06f*travel,width*.72f)
                        +hill(t,.86f-.06f*travel,width*.72f);break;
                case 2: envelope=1-Rail.smooth((t-.08f-.09f*travel)*1.7f);break;
                case 3: envelope=Rail.smooth((t-.29f-.09f*travel)*1.85f);break;
                case 4: envelope=.08f+.92f*pulse(t*(2.2+unit(key,9)*1.3)+phase*.38);break;
                case 5: envelope=pulse(t*spacing+phase*.6);envelope*=envelope;break;
                case 6: envelope=1-hill(t,focus,width+.06f);break;
                default: envelope=hill(t,.37f+.07f*travel,.20f)
                        +hill(t,.63f+.07f*travel,.20f);
            }
            float roughness=noise(key+41,t*spacing*2+phase*2.2);
            float detail=noise(key+59+i*983,beat*1.6);
            float scale=.60f+.43f*roughness+.31f*detail;
            level[i]=Rail.clamp(.018f+.055f*detail+envelope*strength*scale);
            motion[i]=level[i]*(float)Math.sin(TAU*(cycles*t+phase+roughness*.06));
        }
    }

    private final float[] nextLevel,nextMotion;
    TrackPattern(int count) {
        nextLevel=new float[count];
        nextMotion=new float[count];
    }

    void sample(int seed,double seconds,int n,float[] level,float[] motion) {
        double t=Math.max(0,seconds);
        double beat=t*(78+unit(seed,0)*68)/60;
        double section=t/(5.2+unit(seed,1)*1.6);
        int index=(int)Math.floor(section);
        phrase(seed,index,beat,n,level,motion);
        double phase=section-index;
        if(phase<=.86)return;
        float k=Rail.smooth((float)((phase-.86)/.14));
        phrase(seed,index+1,beat,n,nextLevel,nextMotion);
        for(int i=0;i<n;i++){
            level[i]=mix(level[i],nextLevel[i],k);
            motion[i]=mix(motion[i],nextMotion[i],k);
        }
    }

    // Real mode uses measured bands for both the height and the wave shape.
    // Silence contracts the drawing to the base line. No automatic beat is mixed in.
    static void live(float[] bands,int n,float[] level,float[] motion) {
        // Pitch distribution changes the width of the wave. All inputs come
        // from measured levels, including its phase. Silence stays flat.
        float power=0,weighted=0;
        for(int i=0;i<bands.length;i++){
            float v=bands[i]*bands[i];
            power+=v;
            weighted+=i*v;
        }
        float center=weighted/(Math.max(.001f,power)*(bands.length-1));
        float rms=(float)Math.sqrt(power/bands.length);
        float cycles=2.2f+4.6f*center+1.4f*rms;
        for(int i=0;i<n;i++){
            float at=(bands.length-1)*i/(float)(n-1);
            int lo=(int)at,hi=Math.min(lo+1,bands.length-1);
            float k=Rail.smooth(at-lo);
            float a=Rail.clamp(mix(bands[lo],bands[hi],k));
            level[i]=a;
            float phase=(i/(float)(n-1)-.5f)*cycles+.73f*rms+.32f*center;
            motion[i]=a*(float)Math.sin(TAU*phase);
        }
    }
}
