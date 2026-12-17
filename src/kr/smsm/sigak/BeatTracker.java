package kr.smsm.sigak;

/**
 * Causal onset detection and tempo estimation. A good tempo estimate can
 * emphasize a measured onset, but the clock alone can never fire a beat.
 */
final class BeatTracker {
    private final long[] times=new long[14];
    private final float[] weights=new float[14];
    private int count;
    private float mean,spread,period;
    private long lockedAt;
    void clear(){
        count=0;mean=spread=period=0;lockedAt=0;
    }
    int bpm(long now){
        return period>0 && now-lockedAt<Math.max(1600,2.4f*period)
                ?Math.round(60000/period):0;
    }
    float observe(long now,float flux,float bass){
        float threshold=.063f+mean+1.6f*spread;
        float diff=flux-mean;
        mean+=.038f*diff;
        spread+=.038f*(Math.abs(diff)-spread);
        if(flux<threshold || (count>0&&now-times[0]<155))return 0;
        if(count>0 && now-times[0]>(period>0?Math.max(1250,2.18f*period):2100)){
            count=0;period=0;
        }
        count=Math.min(times.length,count+1);
        System.arraycopy(times,0,times,1,count-1);
        System.arraycopy(weights,0,weights,1,count-1);
        times[0]=now;
        weights[0]=Math.min(1,.14f+flux*1.4f+bass*.33f);
        if(count>=4)estimate(now);
        float strength=Math.min(1,(flux-threshold)*2.1f+.12f+bass*.3f);
        if(bpm(now)==0)return strength;
        // A weak off-beat is less prominent than an attack on the tracked grid.
        float steps=(now-lockedAt)/period;
        return strength*(Math.abs(steps-Math.round(steps))<.14f?1:.55f);
    }

    private void estimate(long now){
        float best=0,chosen=0;
        int bestRoot=0;
        // Fit a grid to recent attacks. Consider a second anchor when the
        // newest event is a subdivision. Allow a missed downbeat, never emit it.
        for(int root=0;root<2;root++){
            for(int j=root+1;j<count;j++){
                long span=times[root]-times[j];
                if(span>6200)break;
                for(int steps=1;steps<=Math.min(10,j-root+2);steps++){
                    float candidate=span/(float)steps;
                    if(candidate<300||candidate>1035)continue;
                    int matches=0,last=0;
                    float score=weights[root]*.45f,possible=0;
                    float tolerance=Math.min(65,candidate*.13f);
                    for(int k=root+1;k<count;k++){
                        long delta=times[root]-times[k];
                        if(delta>6200)break;
                        int beat=Math.round(delta/candidate);
                        float error=Math.abs(delta-beat*candidate);
                        float weight=(.32f+.68f*weights[k])/(1+delta*.00024f);
                        possible+=weight;
                        if(beat<=last||error>tolerance)continue;
                        score+=weight*(1-.42f*error/tolerance);
                        matches++;last=beat;
                    }
                    if(matches<3||matches*2<last||score<.48f*possible)continue;
                    score-=.18f*(last-matches);
                    if(period>0&&Math.abs(candidate-period)<.055f*period)score*=1.08f;
                    if(score>best){best=score;chosen=candidate;bestRoot=root;}
                }
            }
        }
        if(chosen>0){
            period=Math.abs(period-chosen)<.07f*chosen?.65f*period+.35f*chosen:chosen;
            lockedAt=times[bestRoot];
        }else if(bpm(now)==0)period=0;
    }
}
