package kr.smsm.sigak;

import android.content.Context;
import android.graphics.*;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.view.*;
import android.widget.OverScroller;
import java.util.*;

final class Face extends View {
    static final float WIDTH=1224;
    final Digits digits=new Digits();
    final Rail rail=new Rail();
    final Options options;
    final Calendar local=Calendar.getInstance();
    final int[] before=new int[6], dial=new int[6];
    final OverScroller fling;
    final GestureDetector gesture;
    private long lastSec=-2;
    private float height,scale=1,offsetX,offsetY;
    float scroll,limit;
    boolean seeking;
    long pendingSeek;
    static final long PAUSE_HOLD=30000L;
    final Fade notices=new Fade(), music=new Fade(), pressure=new Fade(), collapse=new Fade();
    float[] sound;
    long noticeStart,trackStart;
    Song song;
    int demo=-1,trackIndex;
    PlayActions actions;
    Runnable settings;
    private boolean animated;
    private boolean running=true;
    final Fade sleeper=new Fade();
    boolean protectedNow(){return sleeper.destination==1;}
    void protect(boolean on,boolean animate){
        if(animate&&on==protectedNow())return;
        long now=SystemClock.elapsedRealtime();
        sleeper.to(on,now,animate?(on?1300:305):0);
        if(on){
            sound=null;fling.forceFinished(true);
        }else{
            noticeStart=now;trackStart=now;
        }
        invalidate();
    }
    void setRunning(boolean active){
        running=active;
        if(!active)removeCallbacks(tick);else invalidate();
    }
    int nextTick(long wall) {
        if(animated)return 0;
        // Keep seconds and elapsed time, with no continuous drawing in idle.
        int quantum=notices.destination==1&&music.destination==0
                ? (protectedNow()?10000:60000):1000;
        return Math.min(rail.nextMarquee,quantum+1-(int)(wall%quantum));
    }
    private final Runnable tick=this::invalidate;
    private long insertAt;
    private float insertOffset;
    private int contact;
    private boolean compact;
    static final class Fade {
        float start,destination;
        long began,len;
        float get(long now) {
            if(len==0 || now>=began+len)return destination;
            float k=Rail.smooth((now-began)/(float)len);
            return start+(destination-start)*k;
        }
        void to(boolean yes,long now,long duration) {
            float d=yes?1:0;
            if(d==destination&&duration!=0)return;
            start=get(now);began=now;len=duration;destination=d;
        }
        boolean running(long now){return now>=began&&now<began+len;}
    }
    interface PlayActions{
        void transport(int id);
        void seek(long ms);
    }
    Face(Context c,Options options) {
        super(c);this.options=options;
        setBackgroundColor(Color.BLACK);
        setClickable(true);setFocusable(true);
        setContentDescription("시계 숫자를 누르면 상세 설정이 열립니다.");
        fling=new OverScroller(c);
        gesture=new GestureDetector(c,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onScroll(MotionEvent start,MotionEvent current,float dx,float dy) {
                if(contact==1){
                    scroll=Math.max(0,Math.min(limit,scroll+dy/scale));invalidate();
                }
                return true;
            }
            @Override public boolean onFling(MotionEvent start,MotionEvent end,float vx,float vy){
                if(contact!=1||limit<=0)return false;
                fling.fling(0,Math.round(scroll*scale),0,Math.round(-vy),0,0,0,Math.round(limit*scale));
                postInvalidateOnAnimation();return true;
            }
            @Override public boolean onSingleTapUp(MotionEvent e){
                if(contact==0)performClick();
                if(contact>=3 && music.destination==1){
                    int index=contact-4;
                    if(demo>=0) {
                        if(index==0){
                            long now=SystemClock.elapsedRealtime();
                            long pos=song.playhead(now);
                            setSong(song.paused()?Song.sample(trackIndex,pos,now):
                                    new Song(song,pos,now,song.actions),now,true);
                        }else{
                            trackIndex=Math.floorMod(trackIndex+index,Song.TITLES.length);
                            long now=SystemClock.elapsedRealtime();
                            setSong(Song.sample(trackIndex,0,now),now,true);
                        }
                    }else if(actions!=null)actions.transport(index);
                }
                return true;
            }
        });
        gesture.setIsLongpressEnabled(false);
    }
    void compact(boolean small) {compact=small;}
    @Override public boolean performClick(){super.performClick();if(settings!=null)settings.run();return true;}
    private float localX(float x){return (x-offsetX)/scale;}
    private float localY(float y){return (y-offsetY)/scale;}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(compact)return super.onTouchEvent(e);
        float x=localX(e.getX()),y=localY(e.getY());
        int a=e.getActionMasked();long now=SystemClock.elapsedRealtime();
        if(a==MotionEvent.ACTION_DOWN){
            fling.forceFinished(true);insertOffset=0;contact=0;
            if(x>=Rail.X-26){
                if(music.destination==1 && song!=null && y>=height-246+rail.folded*Rail.RECLAIM){
                    if(rail.folded>.5f) {
                        contact=4;pressure.to(true,now,80);
                    }else if(y>height-108) {
                        contact=x<Rail.X+Rail.W*.34f?3:x>Rail.X+Rail.W*.66f?5:4;
                        if(contact==4)pressure.to(true,now,80);
                    }else if(y>height-180 && song.duration>0 && song.can(PlaybackState.ACTION_SEEK_TO)){
                        contact=2;seeking=true;
                    }else contact=-1;
                }else if(notices.destination==1)contact=1;
            }
        }
        if(contact==2 && song!=null && seeking) {
            pendingSeek=(long)(song.duration*Rail.clamp((x-Rail.X-70)/(Rail.W-70)));
            if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){
                seeking=false;
                if(a==MotionEvent.ACTION_UP){
                    if(demo>=0)setSong(song.paused()?new Song(song,pendingSeek,song.pausedSince,song.actions)
                            :Song.sample(trackIndex,pendingSeek,now),now,false);
                    else if(actions!=null)actions.seek(pendingSeek);
                }
            }
            invalidate();
        } else gesture.onTouchEvent(e);
        if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL) {
            if(contact==4)pressure.to(false,now,150);
            contact=-1;
        }
        return true;
    }
    @Override public void computeScroll(){
        if(fling.computeScrollOffset()){
            scroll=Math.max(0,Math.min(limit,fling.getCurrY()/scale));
            postInvalidateOnAnimation();
        }
    }
    void revealLatest(){
        fling.forceFinished(true);scroll=0;insertOffset=0;
    }
    void setList(List<Notice> list,long now,boolean animate){
        if(protectedNow())animate=false;
        if(!list.isEmpty()){
            String first=rail.rows.isEmpty()?null:rail.rows.get(0).n.id;
            boolean atTop=scroll<8;
            scroll=rail.layout(list,scroll);
            if(notices.destination==0)noticeStart=now;
            insertOffset=0;
            if(animate && atTop && notices.get(now)==1 && first!=null && !first.equals(list.get(0).id)) {
                float anchor=rail.anchor(first);
                if(anchor>24) {insertAt=now;insertOffset=anchor-24;noticeStart=now;}
            }
        } else if(!animate) {
            scroll=rail.layout(list,0);
        }
        notices.to(!list.isEmpty(),now,animate?460:0);
        invalidate();
    }
    void setSong(Song next,long now,boolean animate){
        if(protectedNow())animate=false;
        if(next!=null) {
            if(!next.sameTrack(song)||music.destination==0){
                trackStart=now;seeking=false;sound=null;
            }
            song=next;
        }else if(!animate){song=null;}
        if(next==null)seeking=false;
        if(next!=null&&next.paused()){
            sound=null;
            if(collapse.destination==0){
                collapse.to(true,now,360);
                collapse.began=next.pausedSince+PAUSE_HOLD;
            }
        }else if(next!=null||!animate)collapse.to(false,now,animate?330:0);
        music.to(next!=null,now,animate?470:0);
        invalidate();
    }
    void showDemo(int mode,boolean animate){
        long now=SystemClock.elapsedRealtime();
        insertOffset=0;demo=mode;trackIndex=0;scroll=0;fling.forceFinished(true);sound=null;
        setList((mode&1)!=0?Notice.samples():Collections.emptyList(),now,animate);
        setSong((mode&2)!=0?Song.sample(0,83000,now):null,now,animate);
    }
    void resetLive(){
        demo=-1;long now=SystemClock.elapsedRealtime();
        scroll=limit=0;sound=null;seeking=false;fling.forceFinished(true);
        setList(Collections.emptyList(),now,false);setSong(null,now,false);
    }
    @Override protected void onDetachedFromWindow(){removeCallbacks(tick);super.onDetachedFromWindow();}
    void zone(){local.setTimeZone(TimeZone.getDefault());lastSec=-2;invalidate();}
    private void updateDigits(long wall) {
        long sec=wall/1000;
        if(sec==lastSec)return;
        System.arraycopy(dial,0,before,0,6);
        local.setTimeInMillis(wall);
        int h=local.get(Calendar.HOUR_OF_DAY),m=local.get(Calendar.MINUTE),s=local.get(Calendar.SECOND);
        dial[0]=h/10;dial[1]=h%10;dial[2]=m/10;dial[3]=m%10;dial[4]=s/10;dial[5]=s%10;
        if(sec!=lastSec+1)System.arraycopy(dial,0,before,0,6);
        lastSec=sec;
    }
    private void number(Canvas c,int idx,float x,float w,float h,int color,float k) {
        if(k>=1||before[idx]==dial[idx])digits.draw(c,dial[idx],x,0,w,h,color);
        else{
            animated=true;
            c.save();c.clipRect(x,0,x+w,h);
            int old=Color.rgb((int)(Color.red(color)*(1-k)),(int)(Color.green(color)*(1-k)),(int)(Color.blue(color)*(1-k)));
            digits.draw(c,before[idx],x,-h*.038f*k,w,h,old);
            digits.draw(c,dial[idx],x,h*.038f*(1-k),w,h,alpha(color,k));
            c.restore();
        }
    }
    static int alpha(int rgb,float a){return (rgb&0x00ffffff)|(Math.round(Rail.clamp(a)*255)<<24);}
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        long now=SystemClock.elapsedRealtime(),wall=System.currentTimeMillis();
        if(demo>=0&&song!=null&&!song.paused()&&music.destination==1&&song.playhead(now)>=song.duration){
            trackIndex=(trackIndex+1)%Song.TITLES.length;
            setSong(Song.sample(trackIndex,0,now),now,false);
        }
        render(c,getWidth(),getHeight(),wall,now);
        removeCallbacks(tick);
        if(running&&isShown()&&getWindowVisibility()==VISIBLE) {
            int delay=nextTick(wall);
            if(delay==0)postInvalidateOnAnimation();else postDelayed(tick,delay);
        }
    }
    void render(Canvas c,int width,int high,long wall,long now){
        if(width==0||high==0)return;
        c.drawColor(0xff000000);
        scale=width/WIDTH;
        height=high/scale;
        if(height>1070){height=1070;}
        if(height<500){height=500;scale=high/500f;}
        offsetX=(width-WIDTH*scale)*.5f;offsetY=(high-height*scale)*.5f;
        c.save();c.translate(offsetX,offsetY);c.scale(scale,scale);
        float saver=sleeper.get(now);
        boolean quiet=protectedNow()&&saver>=1;
        digits.outline=saver;
        if(saver>0){
            // Shift the whole composition and reserve room on all four edges.
            // The two axes follow different periods so the path keeps changing.
            float dx=(float)Math.sin((now%239000)*2*Math.PI/239000d);
            float dy=(float)Math.cos((now%173000)*2*Math.PI/173000d);
            float inset=height*.029f*saver;
            c.translate(WIDTH*.5f+dx*WIDTH*.022f*saver,height*.5f+dy*inset*.77f);
            float size=1-.058f*saver;
            c.scale(size,size);
            c.translate(-WIDTH*.5f,-height*.5f);
        }
        updateDigits(wall);
        digits.weight(options.weight);
        float n=notices.get(now),m=music.get(now),busy=1-(1-n)*(1-m);
        animated=music.running(now)||notices.running(now)||pressure.running(now)||sleeper.running(now);
        rail.moving=false;rail.resting=protectedNow();rail.nextMarquee=Integer.MAX_VALUE;
        rail.folded=collapse.get(now);
        if(song!=null){
            animated|=collapse.running(now);
            if(now<collapse.began)rail.nextMarquee=(int)(collapse.began-now);
        }
        float reclaimed=Rail.RECLAIM*rail.folded;
        int white=Rail.WHITE;
        float k=quiet?1:Rail.smooth((wall%1000)/225f);
        final float L=38,g=23,gutter=108,w0=(WIDTH-L*2-g*3-gutter*2)/6;
        float w=w0+(134-w0)*busy,pair=2*w+g, leftEnd=L+2*pair+gutter;
        for(int i=0;i<4;i++)number(c,i,L+(i/2)*(pair+gutter)+(i%2)*(w+g),w,height,i<2?options.accent():white,k);
        digits.colon(c,L+pair+gutter*.5f,height,white);
        if(busy<.72f)digits.colon(c,leftEnd+gutter*.5f,height,alpha(white,1-Rail.smooth(busy/.72f)));
        if(n<.62f){
            float a=1-Rail.smooth(n/.62f);
            float sx=(leftEnd+gutter)*(1-m)+(Rail.X+9)*m;
            float sw=(1186-sx-g)*.5f, sh=height-(265-reclaimed)*Rail.smooth(m/.84f);
            for(int i=0;i<2;i++){
                if(a==1)number(c,i+4,sx+i*(sw+g),sw,sh,white,k);
                else digits.draw(c,dial[i+4],sx+i*(sw+g),0,sw,sh,alpha(white,a));
            }
        }
        float listHeight=height-(250-reclaimed)*Rail.smooth(m/.82f);
        limit=Math.max(0,rail.bottom-listHeight);
        scroll=Math.max(0,Math.min(limit,scroll));
        if(n>.37f) {
            float alpha=Rail.smooth((n-.37f)/.63f);
            if(alpha<1)c.saveLayerAlpha(Rail.X-2,0,1187,height,(int)(alpha*255));else c.save();
            c.translate(0,(1-alpha)*32);
            float inserted=insertOffset*(1-Rail.smooth((now-insertAt)/430f));
            if(inserted>0)animated=true;
            rail.list(c,scroll+inserted,listHeight,(now-noticeStart)*.001f);
            c.restore();
        }else if(n==0 && notices.destination==0 && !rail.rows.isEmpty()){
            rail.rows.clear();rail.bottom=0;scroll=0;
        }
        if(m>.48f&&song!=null) {
            float appear=Rail.smooth((m-.48f)/.52f);
            if(appear<1)c.saveLayerAlpha(Rail.X-2,height-250,1187,height,(int)(appear*255));else c.save();
            c.translate(0,(1-appear)*96);
            rail.player(c,song,height,now,seeking?pendingSeek:song.playhead(now),
                (now-trackStart)*.001f,options,seeking?null:sound,pressure.get(now));
            c.restore();
            // Live input requests a frame per measurement. Synthetic motion
            // still uses the display clock, and static progress updates on ticks.
            animated|=(!rail.resting&&!song.paused()&&options.style!=3&&sound==null)||seeking;
        }else if(m==0&&music.destination==0) song=null;
        animated|=rail.moving;
        c.restore();
        // A black scrim darkens only this app; the system auto brightness stays intact.
        if(saver>0)c.drawColor(alpha(0xff000000,.47f*saver));
        if(quiet) animated=false;
    }
}
