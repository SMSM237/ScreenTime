package kr.smsm.sigak;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** The ink bounds, not a font's ascent or descent, determine the dial height. */
final class Digits {
    final Path[] glyphs=new Path[10];
    final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private int weight=-1;
    float outline;
    private static final float w=1000, h=6400;
    private static void shape(Path p, float... xy) {
        p.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2) p.lineTo(xy[i],xy[i+1]);
        p.close();
    }
    private static void box(Path p,float l,float t,float r,float b,float c) {
        shape(p,l+c,t, r-c,t, r,t+c, r,b-c, r-c,b, l+c,b, l,b-c, l,t+c);
    }
    void weight(int value) {
        if(weight==value)return;
        weight=value;
        final float s=160+2.06f*value, t=s*1.14f, k=106, z=35, m=h/2,
              u=m-t/2,v=m+t/2,b=h-t,a=w-s;
        for(int i=0;i<10;i++){
            Path p=glyphs[i];
            if(p==null)p=glyphs[i]=new Path();
            p.rewind();
            p.setFillType(Path.FillType.EVEN_ODD);
            switch(i){
                case 0:
                    box(p,0,0,w,h,k); box(p,s,t,a,b,z); break;
                case 1:
                    float left=(w-s)*.6f, right=left+s;
                    shape(p,0,440, left,0, right,0, right,b, w,b, w,h, 0,h,
                            0,b, left,b, left,430, 0,860);break;
                case 2:
                    shape(p,0,k,k,0,w-k,0,w,k,w,v-k,w-k,v,s+z,v,s,v+z,
                            s,b,w,b,w,h,0,h,0,u+k,k,u,a-z,u,a,u-z,
                            a,t+z,a-z,t,s+z,t,s,t+z,s,h*.182f,0,h*.182f);break;
                case 3:
                    shape(p,0,k,k,0,w-k,0,w,k,w,m-143,w-143,m,w,m+143,w,h-k,
                            w-k,h,k,h,0,h-k,0,h*.814f,s,h*.814f,s,b-z,s+z,b,
                            a-z,b,a,b-z,a,v+z,a-z,v,s*.9f,v,s*.9f,u,
                            a-z,u,a,u-z,a,t+z,a-z,t,s+z,t,s,t+z,s,h*.186f,0,h*.186f);break;
                case 4:
                    float mid=h*.572f,st=s*.95f,edge=w*.881f;
                    shape(p,0,0,st,0,st,mid,edge-st,mid,edge-st,0,edge,0,edge,mid,w,mid,
                            w,mid+t,edge,mid+t,edge,h,edge-st,h,edge-st,mid+t,0,mid+t);break;
                case 5:
                    shape(p,0,0,w,0,w,t,s,t,s,u,w-k,u,w,u+k,w,h-k,
                            w-k,h,k,h,0,h-k,0,h*.818f,s,h*.818f,s,b-z,s+z,b,
                            a-z,b,a,b-z,a,v+z,a-z,v,0,v);break;
                case 6:
                    shape(p,0,k,k,0,w-k,0,w,k,w,h*.169f,a,h*.169f,a,t+z,a-z,t,
                            s+z,t,s,t+z,s,u+z,s+z,u,w-k,u,w,u+k,w,h-k,w-k,h,k,h,0,h-k);
                    box(p,s,v,a,b,z);break;
                case 7:
                    shape(p,0,0,w,0,w,t,500,h,500-s,h,a,t,s,t,s,h*.152f,0,h*.152f);break;
                case 8:
                    shape(p,0,k,k,0,w-k,0,w,k,w,m-123,w-123,m,w,m+123,w,h-k,
                            w-k,h,k,h,0,h-k,0,m+123,123,m,0,m-123);
                    box(p,s,t,a,u,z);box(p,s,v,a,b,z);break;
                case 9:
                    android.graphics.Matrix flip=new android.graphics.Matrix();
                    flip.setRotate(180,w/2,h/2);
                    glyphs[6].transform(flip,p);break;
            }
        }
    }
    void draw(Canvas c, int number,float x,float y,float width,float height,int color) {
        c.save();
        c.translate(x,y);c.scale(width/w,height/h);
        if(outline<1) {
            ink.setStyle(Paint.Style.FILL);ink.setColor(color);
            if(outline>0)ink.setAlpha(Math.round(ink.getAlpha()*(1-outline)));
            c.drawPath(glyphs[number],ink);
        }
        if(outline>0){
            ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(47f);
            ink.setStrokeJoin(Paint.Join.BEVEL);ink.setColor(color);
            ink.setAlpha(Math.round(ink.getAlpha()*outline));
            c.drawPath(glyphs[number],ink);
        }
        c.restore();
    }
    void colon(Canvas c,float x,float height,int color) {
        ink.setStyle(outline>.5f?Paint.Style.STROKE:Paint.Style.FILL);
        ink.setStrokeWidth(5.5f);ink.setColor(color);
        float r=13+weight*.148f, y=height*.326f;
        c.drawRect(x-r,y-r,x+r,y+r,ink);
        c.drawRect(x-r,height-y-r,x+r,height-y+r,ink);
    }
}
