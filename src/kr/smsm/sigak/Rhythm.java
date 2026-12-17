package kr.smsm.sigak;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** A shared renderer for player, live preview and style choices.
 *  Modes 0..3 are bars, waveform, dots and a plain seek line. */
final class Rhythm {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path line=new Path();
    final float[] values=new float[60];
    static final int COUNT=59;
    private static double s(double x){return Math.sin(x);}
    void draw(Canvas c,float x,float y,float w,float height,int style,float progress,
              int accent,double seconds,int seed,float[] spectrum,boolean miniature) {
        int n=miniature?15:COUNT;
        float dx=w/n, mid=x+progress*w;
        float stroke=miniature?Math.max(1.7f,dx*.50f):3.7f;
        if(style!=3) {
            int id=seed&0x7fffffff;
            double beat=seconds*(80+(id%64))/60d, phase=(id%197)*.124;
            double pulse=Math.pow(.5+.5*Math.cos(beat*6.28318),4);
            for(int i=0;i<n;i++){
                float a=(float)i/(n-1);
                float amp;
                if(spectrum!=null && !miniature) {
                    float at=a*(spectrum.length-1);
                    int idx=(int)at;
                    amp=.085f+.90f*(spectrum[idx]+(spectrum[Math.min(idx+1,spectrum.length-1)]-spectrum[idx])*(at-idx));
                } else {
                    double v=.52+.20*s(a*(20+id%10)-beat*2.1+phase)
                              +.17*s(a*46+beat*3.5)+.11*s(a*77-beat*4.9+phase);
                    amp=(float)(.08+Math.max(0,v)*(.58+pulse*.36)
                            *(.7+.3*s(a*17+beat*.85+phase))+.16*Math.abs(s(phase+beat*2.0+i*11.9)));
                }
                values[i]=Math.min(1,amp)*height*.5f;
            }
        }
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(stroke);
        if(style==1){
            line.rewind(); line.moveTo(x,y);
            double phi=seconds*(4+Math.abs(seed%5)*.45);
            for(int i=0;i<n;i++){
                float a=i/(float)(n-1);
                float val=values[i]*(float) s(a*(miniature?11:37)+phi);
                float px=x+(i+.5f)*dx;
                line.quadTo(px,y+val,px+dx*.5f,y+(i==n-1?0:
                    (val+values[i+1]*(float)s((a+1f/(n-1))*(miniature?11:37)+phi))*.5f));
            }
        }
        if(style==1||style==3){
            p.setStyle(Paint.Style.STROKE);
            for(int j=0;j<2;j++){
                c.save();
                if(j==1)c.clipRect(x-stroke,y-height,mid,y+height);
                p.setColor(j==1?accent:0xff50575e);
                if(style==1)c.drawPath(line,p);
                else c.drawLine(x+stroke/2,y,x+w-stroke/2,y,p);
                c.restore();
            }
        }else{
            for(int i=0;i<n;i++){
                float px=x+(i+.5f)*dx;
                p.setColor(px<=mid?accent:0xff4a5057);
                if(style==0){
                    p.setStyle(Paint.Style.STROKE);
                    float r=Math.max(.8f,values[i]-stroke*.43f);
                    c.drawLine(px,y-r,px,y+r,p);
                }else{
                    p.setStyle(Paint.Style.FILL);
                    float j= (float) s(i*.68+seconds*4.2);
                    c.drawCircle(px,y+j*values[i],dx*(.255f+.11f*(values[i]*2/height)),p);
                }
            }
        }
        if(!miniature && progress>=0) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xff08090a);
            float dot=style==3?6.3f:5.5f;
            if(style==3) {
                c.drawCircle(mid,y,dot+2,p);p.setColor(accent);c.drawCircle(mid,y,dot,p);
            }else{
                float r=height*.5f+4;
                c.drawRoundRect(mid-5,y-r,mid+5,y+r,4,4,p);p.setColor(0xfff5f6f7);
                c.drawRoundRect(mid-2.8f,y-r,mid+2.8f,y+r,3,3,p);
            }
        }
    }
}
