package kr.smsm.sigak;

import android.graphics.*;
import android.graphics.drawable.*;
import android.content.res.ColorStateList;
import android.view.*;
import android.widget.*;
import android.util.TypedValue;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static android.view.Gravity.*;

final class SettingsPanel extends FrameLayout {
    final ClockActivity host;
    final Options prefs;
    final Face preview;
    final int TEXT=0xfff4f5f8,MUTED=0xffa3a9b1,SOFT=0xff16181b,LINE=0xff282b2f;
    float u=1;
    int tab=0,example=3;
    TextView[] modes,tabs,orientation,awake,delay;
    TextView previewTitle,hint;
    View[] chips,styles;
    TextView thickness,name,done,access,audio,expand,signalLabel;
    View signalMeter;
    private AudioPulse.Frame measured;
    private long reportAt;
    private Spectrum.State lastState;
    LinearLayout left,right,surface,design,connect,display;
    SeekBar bar;
    SettingsPanel(ClockActivity c,Options o){
        super(c);host=c;prefs=o;
        setClickable(true);
        preview=new Face(c,o);preview.compact(true);
        preview.setOnClickListener(v->host.sample(example));
        preview.setContentDescription("선택한 예시를 전체 화면에서 보기");
        setBackgroundColor(Color.BLACK);
        setVisibility(GONE);
    }
    int px(float a){return Math.round(a*u);}
    LinearLayout col(int gravity){
        LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.VERTICAL);l.setGravity(gravity);return l;
    }
    LinearLayout row(){
        LinearLayout l=new LinearLayout(host);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(CENTER_VERTICAL);return l;
    }
    GradientDrawable shape(int color,int border,float radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(px(radius));
        if(border!=0)d.setStroke(Math.max(1,px(2)),border);return d;
    }
    void attach(LinearLayout parent,View child,int w,int h,float weight){
        parent.addView(child,new LinearLayout.LayoutParams(w,h,weight));
    }
    void gap(LinearLayout l,int height){attach(l,new Space(host),1,px(height),0);}
    void space(LinearLayout l,int width){attach(l,new Space(host),px(width),1,0);}
    void add(LinearLayout l,View child,float h){attach(l,child,MATCH_PARENT,px(h),0);}
    TextView label(String s,float size,int color,int weight,int gravity){
        TextView t=new TextView(host);
        t.setText(s);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,size*u);t.setTextColor(color);
        t.setTypeface(Typeface.create(Typeface.create("sans-serif",0),weight,false));
        t.setLetterSpacing(-.022f);t.setIncludeFontPadding(false);
        t.setGravity(CENTER_VERTICAL|gravity);t.setMaxLines(1);t.setHorizontallyScrolling(false);
        return t;
    }
    void click(View v,OnClickListener listener) {
        v.setFocusable(true);v.setOnClickListener(listener);
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x31ffffff),null,shape(0xffffffff,0,15)));
    }
    interface Choice{void select(int id);}
    TextView[] segment(LinearLayout parent,String[] labels,Choice choose) {
        LinearLayout group=row();group.setBackground(shape(SOFT,0,20));
        group.setPadding(px(6),px(6),px(6),px(6));
        TextView[] result=new TextView[labels.length];
        for(int i=0;i<result.length;i++){
            int id=i;
            TextView t=label(labels[i],26,MUTED,600,CENTER);result[i]=t;
            click(t,v->{choose.select(id);refresh();});
            attach(group,t,0,MATCH_PARENT,1);
        }
        add(parent,group,76);
        return result;
    }
    void selected(TextView[] items,int id){
        for(int i=0;i<items.length;i++){
            boolean current=i==id;
            items[i].setSelected(current);
            items[i].setBackground(current?shape(0xff33373c,0,15):null);
            items[i].setTextColor(current?TEXT:MUTED);
        }
    }
    void open(int sample){
        example=sample;
        setVisibility(VISIBLE);
        if(surface==null||getWidth()!=host.root.getWidth()||getHeight()!=host.root.getHeight())
            rebuild(host.root.getWidth(),host.root.getHeight());
        preview.showDemo(example,false);refresh();
    }
    private int builtW,builtH;
    @Override protected void onMeasure(int ws,int hs){
        int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);
        if(w>0&&h>0&&(w!=builtW||h!=builtH))rebuild(w,h);
        super.onMeasure(ws,hs);
    }
    void rebuild(int w,int h){
        if(w<=0||h<=0)return;
        builtW=w;builtH=h;
        removeAllViews();
        if(preview.getParent()!=null)((ViewGroup)preview.getParent()).removeView(preview);
        u=Math.min(w/1224f,h/762f);
        int total=Math.min(w,px(1450));
        int height=Math.min(h,px(945));
        surface=row();
        surface.setGravity(CENTER);
        addView(surface,new FrameLayout.LayoutParams(total,height,CENTER));
        left=col(CENTER);right=col(CENTER);
        attach(surface,left,0,MATCH_PARENT,1.04f);
        View div=new View(host);div.setBackgroundColor(LINE);
        attach(surface,div,Math.max(1,px(1.4f)),height-px(100),0);
        attach(surface,right,0,MATCH_PARENT,1);
        left.setPadding(px(33),0,px(36),0);right.setPadding(px(42),0,px(42),0);
        LinearLayout head=row();
        previewTitle=label("미리보기",32,TEXT,700,LEFT);
        attach(head,previewTitle,0,MATCH_PARENT,1);
        expand=label("크게 보기  ↗",25,prefs.accent(),500,RIGHT);
        click(expand,v->host.sample(example));attach(head,expand,px(176),MATCH_PARENT,0);add(left,head,70);
        int ph=(int)Math.min(height-px(270),((total*.51-px(69))*h/w));
        gap(left,Math.max(36,(584-Math.round(ph/u))/2));
        attach(left,preview,MATCH_PARENT,ph,0);
        gap(left,Math.max(36,580-Math.round(ph/u)-(584-Math.round(ph/u))/2));
        modes=segment(left,new String[]{"시계","알림","음악","함께"},id->{example=id;preview.showDemo(id,true);});
        head=row();
        attach(head,label("상세 설정",40,TEXT,700,LEFT),0,MATCH_PARENT,1);
        done=label("완료",29,prefs.accent(),650,RIGHT);click(done,v->host.finishOptions());
        attach(head,done,px(104),MATCH_PARENT,0);add(right,head,70);
        gap(right,24);
        tabs=segment(right,new String[]{"디자인","화면","기기 연결"},id->tab=id);
        gap(right,28);
        design=col(TOP);connect=col(TOP);
        add(right,design,532);add(right,connect,532);
        display=col(TOP);add(right,display,532);
        designOptions();connectOptions();displayOptions();refresh();
    }
    void designOptions(){
        LinearLayout line=row();
        attach(line,label("숫자 굵기",29,TEXT,600,LEFT),0,MATCH_PARENT,1);
        thickness=label("",28,MUTED,500,RIGHT);attach(line,thickness,px(110),MATCH_PARENT,0);
        add(design,line,54);
        bar=new SeekBar(host);
        bar.setMax(100);bar.setProgress(prefs.weight);
        bar.setPadding(px(18),0,px(18),0);
        bar.setContentDescription("시계 숫자 굵기");
        bar.setSplitTrack(false);
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(0xff454b51));
        GradientDrawable thumb=shape(TEXT,0,20);thumb.setSize(px(36),px(36));
        bar.setThumb(thumb);bar.setThumbOffset(px(18));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar sb,int n,boolean fromUser){
                prefs.weight=n;thickness.setText(String.valueOf(n));preview.invalidate();
            }
            @Override public void onStartTrackingTouch(SeekBar sb){}
            @Override public void onStopTrackingTouch(SeekBar sb){prefs.save();}
        });
        add(design,bar,72);gap(design,29);
        line=row();
        attach(line,label("강조 색상",29,TEXT,600,LEFT),0,MATCH_PARENT,1);
        name=label("",25,MUTED,500,RIGHT);attach(line,name,px(155),MATCH_PARENT,0);
        add(design,line,54);gap(design,6);
        LinearLayout palette=row();chips=new View[Options.COLORS.length];
        for(int i=0;i<chips.length;i++){
            final int id=i;
            View swatch=new View(host){
                final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c){
                    float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)*.72f;
                    p.setColor(Options.COLORS[id]);p.setStyle(Paint.Style.FILL);c.drawCircle(x,y,r,p);
                    if(prefs.tint==id){
                        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.7f*u);c.drawCircle(x,y,r+5.8f*u,p);
                        p.setColor(0xff12171a);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(3.9f*u);
                        c.drawLine(x-r*.4f,y,x-r*.1f,y+r*.31f,p);c.drawLine(x-r*.1f,y+r*.31f,x+r*.44f,y-r*.32f,p);
                    }
                }
            };
            swatch.setContentDescription(Options.NAMES[i]);click(swatch,v->{prefs.tint=id;saveStyle();});
            attach(palette,swatch,0,MATCH_PARENT,1);chips[i]=swatch;
        }
        add(design,palette,82);gap(design,40);
        add(design,label("재생 막대 패턴",29,TEXT,600,LEFT),54);gap(design,13);
        LinearLayout picks=row();styles=new View[4];
        for(int i=0;i<4;i++){
            int id=i;
            if(i>0)space(picks,12);
            LinearLayout item=col(CENTER);
            View icon=new View(host){
                final Rhythm samples=new Rhythm();
                @Override protected void onDraw(Canvas c){
                    samples.icon(c,px(12),getHeight()*.5f,getWidth()-px(24),px(38),id,
                     id==prefs.style?prefs.accent():0xffbfc5cb);
                }
            };
            add(item,icon,56);
            add(item,label(Options.STYLES[i],24,TEXT,500,CENTER),42);
            item.setContentDescription(Options.STYLES[i]);click(item,v->{prefs.style=id;saveStyle();});
            attach(picks,item,0,MATCH_PARENT,1);styles[i]=item;
        }
        add(design,picks,119);
    }
    void saveStyle(){prefs.save();refresh();}
    void paragraph(String text){
        TextView body=label(text,24.5f,MUTED,400,LEFT);
        body.setSingleLine(false);body.setLineSpacing(px(5),1f);body.setMaxLines(3);
        add(connect,body,96);
    }
    boolean showingSaver(){return tab==1&&prefs.delayMillis()>0;}
    void displayOptions(){
        add(display,label("화면 방향",29,TEXT,600,LEFT),48);gap(display,8);
        orientation=segment(display,new String[]{"가로 자동","가로 고정","반대 가로"},id->{
            prefs.orientation=id;prefs.save();host.orient();
        });
        gap(display,23);
        add(display,label("화면 켜짐 유지",29,TEXT,600,LEFT),48);gap(display,8);
        awake=segment(display,new String[]{"기기 설정","충전 중","항상"},id->{
            prefs.keep=id;prefs.save();host.displayPolicy.reconcile();
        });
        gap(display,23);
        add(display,label("화면 보호 시작",29,TEXT,600,LEFT),48);gap(display,8);
        delay=segment(display,new String[]{"30초 후","1분 후","5분 후","15분 후","끄기"},id->{
            prefs.delay=id;prefs.save();host.displayPolicy.reconcile();
        });
        gap(display,8);
        hint=label("",23,MUTED,400,LEFT);hint.setMaxLines(2);hint.setLineSpacing(px(3),1);
        add(display,hint,78);
    }
    void connectOptions(){
        add(connect,label("휴대폰 알림과 재생 정보",29,TEXT,600,LEFT),48);
        paragraph("알림 접근을 허용하면 알림이 표시되고\n재생 중인 곡을 제어할 수 있습니다.");
        access=label("",26,TEXT,600,CENTER);access.setBackground(shape(SOFT,0,17));
        click(access,v->host.accessSettings());add(connect,access,76);
        gap(connect,21);
        add(connect,label("실제 소리에 반응",29,TEXT,600,LEFT),48);
        paragraph("휴대폰 출력의 박자와 강약을 감지합니다.\n마이크 권한 필요 · 소리 저장 안 함");
        audio=label("",26,TEXT,600,CENTER);
        click(audio,v->host.toggleAudio());add(connect,audio,76);
        gap(connect,10);
        LinearLayout status=row();
        signalLabel=label("",23,MUTED,500,LEFT);
        attach(status,signalLabel,0,MATCH_PARENT,1);
        signalMeter=new View(host){
            final Rhythm meter=new Rhythm();
            @Override protected void onDraw(Canvas c){
                int color=measured==null?0xff50555d:prefs.accent();
                meter.draw(c,0,getHeight()/2f,getWidth(),px(43),0,1,color,measured,true);
            }
        };
        attach(status,signalMeter,px(149),MATCH_PARENT,0);
        add(connect,status,59);
        lastState=null;
    }
    void analysisChanged(Spectrum.State state,AudioPulse.Frame frame){
        if(signalLabel==null)return;
        measured=frame;signalMeter.invalidate();
        long now=android.os.SystemClock.elapsedRealtime();
        if(lastState==state&&now<reportAt)return;
        reportAt=now+400;lastState=state;
        String text=state.label(frame==null?0:frame.bpm);
        if(!text.contentEquals(signalLabel.getText()))signalLabel.setText(text);
        signalLabel.setTextColor(frame==null?MUTED:prefs.accent());
    }
    void refresh(){
        if(surface==null||styles==null)return;
        selected(modes,example);selected(tabs,tab);
        connect.setVisibility(tab==2?VISIBLE:GONE);design.setVisibility(tab==0?VISIBLE:GONE);
        display.setVisibility(tab==1?VISIBLE:GONE);
        selected(orientation,prefs.orientation);selected(awake,prefs.keep);selected(delay,prefs.delay);
        previewTitle.setText(showingSaver()?"화면 보호 미리보기":"미리보기");
        boolean show=showingSaver();
        if(show!=preview.protectedNow())preview.protect(show,false);
        String keepHint=prefs.keep==Options.ALWAYS?"충전하지 않아도 시계 화면이 켜져 있습니다."
                :prefs.keep==Options.PLUGGED?"충전기를 빼면 기기 설정에 따라 화면이 꺼집니다."
                :"기기에 설정한 시간이 지나면 화면이 꺼집니다.";
        hint.setText(keepHint+"\n"+(show?"터치·새 알림 "+delay[prefs.delay].getText()+" 다시 보호합니다."
                :"오래 사용할 때는 화면 보호를 권장합니다."));
        thickness.setText(String.valueOf(prefs.weight));name.setText(Options.NAMES[prefs.tint]);
        done.setTextColor(prefs.accent());expand.setTextColor(prefs.accent());
        bar.setProgressTintList(ColorStateList.valueOf(prefs.accent()));
        for(int i=0;i<chips.length;i++){chips[i].setSelected(i==prefs.tint);chips[i].invalidate();}
        for(int i=0;i<styles.length;i++){
            boolean hit=prefs.style==i;
            styles[i].setSelected(hit);
            styles[i].setBackground(shape(hit?Face.alpha(prefs.accent(),.115f):SOFT,hit?prefs.accent():0,19));
            ((LinearLayout)styles[i]).getChildAt(0).invalidate();
        }
        if(tab==2){
            boolean enabled=host.hasAccess();
            access.setText(enabled?"연결됨  ·  접근 설정 열기":"알림 접근 허용하기");
            access.setTextColor(prefs.accent());
            audio.setText(prefs.react?"켜짐  ·  소리 반응 끄기":"소리 반응 켜기");
            audio.setContentDescription(prefs.react?"실제 소리에 반응 끄기":"실제 소리에 반응 켜기");
            audio.setBackground(shape(prefs.react?Face.alpha(prefs.accent(),.13f):SOFT,0,17));
            audio.setTextColor(prefs.react?prefs.accent():TEXT);
        }
        host.live.settingsChanged();
        preview.invalidate();
    }
}
