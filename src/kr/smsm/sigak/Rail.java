package kr.smsm.sigak;
import android.graphics.*;
import android.text.*;
import java.util.*;

/** Geometry in a 1224 unit-wide design space. The list and player never share a clip. */
final class Rail {
    static final float X=791, W=394, ICON=49;
    static final int WHITE=0xfff3f5f6;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    final TextPaint copy=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    final Paint shade=new Paint();
    final Typeface normal=Typeface.create("sans-serif",Typeface.NORMAL);
    final Typeface medium=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    final Typeface bold=Typeface.create("sans-serif",Typeface.BOLD);
    final Path path=new Path();
    final Matrix transform=new Matrix();
    final Shader black=new LinearGradient(0,0,0,1,new int[]{0x00000000,0x38000000,0xb2000000,0xff000000},
            new float[]{0,.32f,.69f,1},Shader.TileMode.CLAMP);
    final Rhythm pattern=new Rhythm();
    static final class Row {
        final Notice n;
        final StaticLayout body;
        final float top;
        Row(Notice note,StaticLayout block,float y){n=note;body=block;top=y;}
    }
    ArrayList<Row> rows=new ArrayList<>();
    float bottom;
    boolean moving,resting;
    int nextMarquee;
    Rail() {
        copy.setTypeface(normal);
        copy.setLetterSpacing(-.025f);
        copy.setTextSize(34.5f);
        copy.setColor(0xffe1e5ea);
        copy.setTextLocale(Locale.KOREAN);
        p.setTextLocale(Locale.KOREAN);
        shade.setShader(black);
    }
    float anchor(String id) {
        for(Row r:rows)if(r.n.id.equals(id))return r.top;
        return -1;
    }
    float layout(List<Notice> all,float offset){
        String anchor=null;
        float top=0;
        if(offset>8){
            for(Row r:rows)if(r.top<=offset+35){anchor=r.n.id;top=r.top;}
        }
        rows=new ArrayList<>(all.size());
        float y=24;
        for(Notice n:all){
            StaticLayout.Builder builder=StaticLayout.Builder.obtain(n.message,0,n.message.length(),copy,(int)W)
                        .setLineSpacing(2,1.02f).setIncludePad(false)
                        .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
                        .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
            if(android.os.Build.VERSION.SDK_INT>=33) {
                builder.setLineBreakConfig(new android.graphics.text.LineBreakConfig.Builder()
                  .setLineBreakWordStyle(android.graphics.text.LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE).build());
            }
            StaticLayout body=builder.build();
            rows.add(new Row(n,body,y));
            y+=ICON+14+body.getHeight()+58;
        }
        bottom=all.isEmpty()?0:y-29;
        float next=anchor==null?-1:anchor(anchor);
        return next<0?0:offset+next-top;
    }
    void fill(int color){p.setStyle(Paint.Style.FILL);p.setColor(color);}
    void label(Canvas c,String s,float x,float cy,float size,int color,Typeface face,Paint.Align align) {
        fill(color);p.setTextSize(size);p.setTypeface(face);p.setTextAlign(align);p.setLetterSpacing(-.025f);
        c.drawText(s,x,cy-(p.ascent()+p.descent())*.5f,p);
    }
    void gradient(Canvas c,float left,float top,float right,float bottom,boolean horizontal,boolean reverse) {
        float len=horizontal?right-left:bottom-top;
        if(len<=.1f)return;
        transform.reset();
        transform.setScale(1,reverse?-len:len);
        if(horizontal)transform.postRotate(-90f);
        transform.postTranslate(horizontal&&reverse?right:left,!horizontal&&reverse?bottom:top);
        black.setLocalMatrix(transform);
        c.drawRect(left,top,right,bottom,shade);
    }
    static float clamp(float n){return Math.min(1f,Math.max(0,n));}
    static float smooth(float x){x=clamp(x);return x*x*(3-2*x);}
    void marquee(Canvas c,String s,float x,float y,float w,float size,Typeface face,float seconds,float velocity) {
        p.setTypeface(face);p.setTextSize(size);p.setLetterSpacing(-.025f);
        float end=p.measureText(s)-w;
        if(end<=.5f){label(c,s,x,y,size,WHITE,face,Paint.Align.LEFT);return;}
        end+=3;
        float duration=Math.max(1.45f,end/velocity),hold=1.20f;
        if(resting)seconds=0;
        float t=Math.max(0,seconds-hold)%(duration*2+hold*2);
        float wait=seconds<hold?hold-seconds:
                (t>duration&&t<duration+hold?duration+hold-t:
                (t>duration*2+hold?duration*2+hold*2-t:0));
        if(!resting){
            if(wait<=.016f)moving=true;
            else nextMarquee=Math.min(nextMarquee,Math.max(1,Math.round(wait*1000)));
        }
        float k=t<=duration? t/duration : t<duration+hold?1:clamp(1-(t-duration-hold)/duration);
        float dx=end*(.65f*k+.35f*smooth(k));
        c.save();c.clipRect(x-1,y-size,x+w,y+size);
        label(c,s,x-dx,y,size,WHITE,face,Paint.Align.LEFT);
        gradient(c,x-1,y-size,x+Math.min(32,dx),y+size,true,true);
        gradient(c,x+w-Math.min(32,end-dx),y-size,x+w,y+size,true,false);
        c.restore();
    }
    void icon(Canvas c,Notice n,float x,float top){
        c.save();c.translate(x,top);
        if(n.icon!=null){
            n.icon.setBounds(0,0,(int)ICON,(int)ICON);n.icon.draw(c);c.restore();return;
        }
        c.scale(ICON/100,ICON/100);
        int kind=n.example;
        int bg=kind==1?0xffffe100:(kind==2?0xfffafbfc:kind==3?0xff3186ff:kind==4?0xff43bb7c:0xff545c66);
        fill(bg);c.drawRoundRect(0,0,100,100,25,25,p);
        if(kind==1 || kind==4){
            fill(kind==1?0xff32201d:0xffffffff);
            c.drawOval(13,17,87,73,p);
            path.rewind();path.moveTo(34,62);path.lineTo(29,85);path.lineTo(58,65);path.close();
            c.drawPath(path,p);
            if(kind==1)label(c,"TALK",50,46,21,bg,bold,Paint.Align.CENTER);
        }else if(kind==2){
            fill(0xffff5059);c.drawRoundRect(0,0,100,35,22,22,p);c.drawRect(0,16,100,29,p);
            label(c,"17",50,63,56,0xff14171d,bold,Paint.Align.CENTER);
        }else if(kind==3){
            fill(0xffffffff);
            c.drawRoundRect(21,16,79,77,11,11,p);c.drawRoundRect(27,69,36,85,3,3,p);
            c.drawRoundRect(64,69,73,85,3,3,p);fill(bg);c.drawRoundRect(28,31,72,55,3,3,p);
            c.drawRoundRect(39,22,61,26,2,2,p);c.drawCircle(34,66,4,p);c.drawCircle(66,66,4,p);
        }else label(c,n.app.substring(0,n.app.offsetByCodePoints(0,1)),50,50,50,WHITE,bold,Paint.Align.CENTER);
        c.restore();
    }
    void list(Canvas c,float offset,float h,float seconds) {
        c.save();c.clipRect(X-1,0,X+W+1,h);
        for(int i=0;i<rows.size();i++){
            Row row=rows.get(i);Notice n=row.n;
            float y=row.top-offset;
            if(y>h)break;
            if(y+ICON+row.body.getHeight()+50<0)continue;
            if(i>0){fill(0xff24272a);c.drawRect(X,y-30,X+W,y-28.5f,p);}
            if(y+ICON>0){
                icon(c,n,X,y);
                label(c,n.stamp,X+W,y+ICON/2,23,0xff969ea8,normal,Paint.Align.RIGHT);
                float space=p.measureText(n.stamp);
                marquee(c,n.app,X+ICON+14,y+ICON/2,W-ICON-14-space-18,31,bold,seconds,42);
            }
            c.save();c.translate(X,y+ICON+14);row.body.draw(c);c.restore();
        }
        gradient(c,X-2,0,X+W+2,Math.min(56,offset),false,true);
        float fade=Math.min(Math.min(91,h*.22f),Math.max(0,(bottom-h-offset)*1.4f));
        gradient(c,X-2,h-fade,X+W+2,h,false,false);
        c.restore();
    }
    private void skip(Canvas c,float x,float y,int dir,int color){
        c.save();c.translate(x,y);c.scale(dir,1);
        fill(color);path.rewind();path.moveTo(-19,-16);path.quadTo(-19,-21,-14,-18);
        path.lineTo(10,-3);path.quadTo(15,0,10,3);path.lineTo(-14,18);path.quadTo(-19,21,-19,16);
        path.close();c.drawPath(path,p);c.drawRoundRect(11,-18,18,18,3.5f,3.5f,p);
        c.restore();
    }
    static final float RECLAIM=140;
    float folded;
    private long secondsShown=-1;
    String elapsed="";
    void player(Canvas c,Song track,float h,long time,long pos,float ticker,Options prefs,float[] energy,
                float push) {
        final int accent=prefs.accent();
        float center=X+W/2;
        float top=h-246+folded*RECLAIM;
        fill(0xff34383c);c.drawRect(X,top,X+W,top+2,p);
        float titleY=top+45+folded*9;
        marquee(c,track.title,X,titleY,W-99*folded,35-4*folded,medium,ticker,57);
        // Fade the controls first, so the moving title never runs over them.
        if(folded<.22f){
            if(folded>0)c.saveLayerAlpha(X-1,h-180,X+W+1,h,Math.round(255*(1-folded/.22f)));
            long whole=pos/1000;
            if(whole!=secondsShown) {
                secondsShown=whole;elapsed=whole/60+":"+(whole%60<10?"0":"")+(whole%60);
            }
            label(c,elapsed,X,h-143,24.5f,0xffc5cbd2,medium,Paint.Align.LEFT);
            float gap=Math.max(70,p.measureText(elapsed)+15);
            pattern.draw(c,X+gap,h-143,W-gap,56,resting||track.paused()?3:prefs.style,
                    track.duration>0?clamp(pos/(float)track.duration):-1,
                    accent,pos*.001,track.seed,energy,false);
            skip(c,center-122,h-59,-1,track.can(android.media.session.PlaybackState.ACTION_SKIP_TO_PREVIOUS)?WHITE:0xff535963);
            skip(c,center+122,h-59,1,track.can(android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT)?WHITE:0xff535963);
            if(folded>0)c.restore();
        }
        c.save();c.translate(center+folded*(W/2-40),h-59+7*folded);
        float k=(1-push*.09f)*(1-.14f*folded);c.scale(k,k);
        fill(accent);c.drawCircle(0,0,41,p);fill(0xff0a0d0f);
        if(track.paused()){
            path.rewind();path.moveTo(-12,-16);path.quadTo(-12,-22,-7,-19);
            path.lineTo(19,-3);path.quadTo(24,0,19,3);path.lineTo(-7,19);
            path.quadTo(-12,22,-12,16);path.close();c.drawPath(path,p);
        }else{
            c.drawRoundRect(-13,-15,-4,15,3,3,p);c.drawRoundRect(4,-15,13,15,3,3,p);
        }
        c.restore();
    }
}
