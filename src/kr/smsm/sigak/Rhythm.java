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
    private final TrackPattern profile=new TrackPattern(COUNT);
    private final float[] motion=new float[COUNT];
    void draw(Canvas c,float x,float y,float w,float height,int style,float progress,
              int accent,double seconds,int seed,float[] spectrum,boolean miniature) {
        int n=miniature?15:COUNT;
        float dx=w/n, mid=x+progress*w;
        float stroke=miniature?Math.max(1.7f,dx*.50f):3.7f;
        if(style!=3) {
            if(spectrum!=null && spectrum.length>0 && !miniature)
                TrackPattern.live(spectrum,n,values,motion);
            else profile.sample(seed,seconds,n,values,motion);
            for(int i=0;i<n;i++) {
                values[i]*=height*.5f;
                motion[i]*=height*.5f-stroke*.5f;
            }
        }
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(stroke);
        if(style==1){
            line.rewind(); line.moveTo(x,y);
            for(int i=0;i<n;i++){
                float px=x+(i+.5f)*dx;
                line.quadTo(px,y+motion[i],px+dx*.5f,
                        y+(i==n-1?0:(motion[i]+motion[i+1])*.5f));
            }
        }
        if(style==1||style==3){
            p.setStyle(Paint.Style.STROKE);
            for(int j=0;j<2;j++){
                c.save();
                if(j==1)c.clipRect(x-stroke,y-height,mid,y+height);
                p.setColor(j==1?accent:0xff68747c);
                if(style==1)c.drawPath(line,p);
                else c.drawLine(x+stroke/2,y,x+w-stroke/2,y,p);
                c.restore();
            }
        }else{
            for(int i=0;i<n;i++){
                float px=x+(i+.5f)*dx;
                p.setColor(px<=mid?accent:0xff68747c);
                if(style==0){
                    p.setStyle(Paint.Style.STROKE);
                    float r=Math.max(.8f,values[i]-stroke*.43f);
                    c.drawLine(px,y-r,px,y+r,p);
                }else{
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(px,y+motion[i],dx*(.30f+.115f*(values[i]*2/height)),p);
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
