package kr.smsm.sigak;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;

/** A shared renderer for player, live preview and style choices.
 *  Modes 0..3 are bars, waveform, dots and a plain seek line. */
final class Rhythm {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path line=new Path();
    private static final int COUNT=AudioPulse.HISTORY;
    private final float[] values=new float[COUNT],motion=new float[COUNT];
    // Static picker symbols only. The player never uses sample data.
    void icon(Canvas c,float x,float y,float w,float h,int style,int color){
        p.setColor(color);p.setStrokeCap(Paint.Cap.ROUND);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w*.032f);
        if(style==3){c.drawLine(x,y,x+w,y,p);return;}
        if(style==0){
            final int[] lengths={3,7,5,8,4,2,3,4,6,3,5,8,4};
            for(int i=0;i<lengths.length;i++){
                float at=x+w*(i+.5f)/lengths.length,r=h*lengths[i]/18;
                c.drawLine(at,y-r,at,y+r,p);
            }
            return;
        }
        line.rewind();line.moveTo(x,y);
        line.rCubicTo(w*.24f,-h,w*.30f,h,w*.54f,0);
        line.rCubicTo(w*.16f,-h*.54f,w*.26f,h*.52f,w*.46f,0);
        if(style==1)c.drawPath(line,p);
        else {
            PathMeasure symbol=new PathMeasure(line,false);
            float[] pt=new float[2];p.setStyle(Paint.Style.FILL);
            for(int i=0;i<=13;i++){
                symbol.getPosTan(symbol.getLength()*i/13f,pt,null);
                c.drawCircle(pt[0],pt[1],w*.024f,p);
            }
        }
    }

    void draw(Canvas c,float x,float y,float w,float height,int style,float progress,
              int accent,AudioPulse.Frame signal,boolean miniature) {
        if(signal==null)style=3;
        int n=miniature?21:COUNT;
        float dx=w/n, mid=x+progress*w;
        float stroke=miniature?Math.max(1.7f,dx*.50f):3.7f;
        float pulse=style==3?0:signal.pulse;
        if(style!=3) {
            for(int i=0;i<n;i++) {
                float at=i*(AudioPulse.BANDS-1f)/(n-1);
                int lo=(int)at,hi=Math.min(lo+1,AudioPulse.BANDS-1);
                float v=signal.bands[lo]+(signal.bands[hi]-signal.bands[lo])*Rail.smooth(at-lo);
                values[i]=v*height*.5f;
                float trace=signal.history[i*(COUNT-1)/(n-1)];
                motion[i]=(style==1?trace:(.42f-v)*1.50f)*(height-stroke)*.5f;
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
                float r=height*(.44f+.13f*pulse)+4;
                if(pulse>.04f){
                    p.setColor(Face.alpha(accent,.29f*pulse));
                    c.drawCircle(mid,y,6+10*pulse,p);
                    p.setColor(0xff08090a);
                }
                c.drawRoundRect(mid-5,y-r,mid+5,y+r,4,4,p);p.setColor(0xfff5f6f7);
                c.drawRoundRect(mid-2.8f,y-r,mid+2.8f,y+r,3,3,p);
            }
        }
    }
}
