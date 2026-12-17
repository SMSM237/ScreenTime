package kr.smsm.sigak;

import android.app.Notification;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.*;
import android.service.notification.StatusBarNotification;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;

/** Foreground-only subscription. Resume only a session that this clock saw playing. */
final class Live implements Face.PlayActions {
    final ClockActivity screen;
    final Face face;
    final Handler main=new Handler(Looper.getMainLooper());
    final MediaSessionManager manager;
    final Map<MediaController,MediaController.Callback> observing=new LinkedHashMap<>();
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Spectrum spectrum;
    MediaController selected;
    private Song inspected;
    private boolean monitor;
    private MediaSession.Token recent;
    private long pauseStarted=-1;
    // Some devices keep their player card visible on pause or during a skip.
    private Song lastTrack,previousTrack;
    boolean started;
    int epoch;
    // Only live callbacks can mark a row as newly posted. Initial loading,
    // reconnects, age changes and removal callbacks are snapshot updates.
    private final Set<String> posted=new HashSet<>();
    private final Map<String,Long> pendingSystem=new HashMap<>();
    private final Map<String,Notice> previous=new HashMap<>();
    final MediaSessionManager.OnActiveSessionsChangedListener sessions=this::watch;
    final Runnable reload=this::refreshNotices;
    final Runnable choose=this::showTrack;
    final Runnable retry=()->{
        if(started)requestSessions();
    };
    Live(ClockActivity activity,Face display){
        screen=activity;face=display;face.actions=this;
        manager=activity.getSystemService(MediaSessionManager.class);
        spectrum=new Spectrum(activity,display);
    }
    void start(){
        if(started||!screen.hasAccess())return;
        started=true;epoch++;
        monitor=screen.options;
        if(!monitor){
            NoticeService.display=new WeakReference<>(this);
            if(NoticeService.connected==null){
                try{NoticeService.requestRebind(screen.listener());}catch(RuntimeException ignored){}
            }
            scheduleList();
        }
        if(manager==null)return;
        try{manager.addOnActiveSessionsChangedListener(sessions,screen.listener(),main);}
        catch(RuntimeException ignored){}
        requestSessions();
        main.postDelayed(retry,1100);
    }
    void requestSessions(){
        try{watch(manager.getActiveSessions(screen.listener()));}
        catch(RuntimeException unavailable){watch(null);}
    }
    void stop(){
        if(!started)return;
        if(NoticeService.display.get()==this)NoticeService.display.clear();
        started=false;epoch++;
        posted.clear();previous.clear();pendingSystem.clear();
        main.removeCallbacksAndMessages(null);
        if(manager!=null)try{manager.removeOnActiveSessionsChangedListener(sessions);}catch(RuntimeException ignored){}
        clearControllers();selected=null;inspected=lastTrack=previousTrack=null;
        spectrum.stop(Spectrum.State.OFF);
    }
    void dispose(){
        stop();worker.shutdownNow();spectrum.dispose();
    }
    void onPost(StatusBarNotification row){
        if(!started)return;
        String key=row.getKey();
        // A System UI card can precede its session. Give only new, untyped
        // system rows a short grace period before waking the clock.
        if(PlaybackNotice.fromSystemUi(row)&&!previous.containsKey(key)
                &&row.getNotification().category==null&&!row.isOngoing())
            pendingSystem.putIfAbsent(key,SystemClock.uptimeMillis()+450);
        posted.add(key);
        scheduleList();
    }
    void onRemove(String key){
        if(!started)return;
        posted.remove(key);previous.remove(key);pendingSystem.remove(key);
        scheduleList();
    }
    private void present(List<Notice> visible) {
        long now=SystemClock.uptimeMillis();
        pendingSystem.values().removeIf(until->until<=now);
        if(!pendingSystem.isEmpty()&&!visible.isEmpty())
            visible.removeIf(row->pendingSystem.containsKey(row.id));
        boolean arrived=false;
        for(Notice row:visible) {
            if(posted.contains(row.id)&&row.changedFrom(previous.get(row.id))){
                arrived=true;break;
            }
        }
        previous.clear();
        for(Notice row:visible)previous.put(row.id,row);
        posted.retainAll(pendingSystem.keySet());
        if(arrived)screen.displayPolicy.newNotice();
        face.setList(visible,SystemClock.elapsedRealtime(),true);
    }
    void scheduleList(){
        if(!started)return;
        epoch++;
        main.removeCallbacks(reload);
        main.postDelayed(reload,65);
    }
    void refreshNotices(){
        NoticeService service=NoticeService.connected;
        if(!started)return;
        int token=++epoch;
        if(service==null){pendingSystem.clear();present(Collections.emptyList());return;}
        final Song current=lastTrack,prior=previousTrack;
        worker.execute(()->{
            List<Notice> visible=new ArrayList<>();
            try{
                StatusBarNotification[] all=service.getActiveNotifications();
                if(all!=null){
                    Arrays.sort(all,(a,b)->Long.compare(b.getPostTime(),a.getPostTime()));
                    for(StatusBarNotification row:all){
                        try{
                            Notice n=extract(row,current,prior);
                            if(n!=null)visible.add(n);
                        } catch(RuntimeException badEntry){ /* One malformed extras bundle must not hide other apps. */ }
                    }
                }
            }catch(RuntimeException disconnected){visible.clear();}
            main.post(()->{
                if(started&&epoch==token&&face.demo<0) {
                    present(visible);
                    main.removeCallbacks(reload);
                    if(!pendingSystem.isEmpty())main.postAtTime(reload,Collections.min(pendingSystem.values()));
                    else if(!visible.isEmpty())main.postDelayed(reload,60000);
                }
            });
        });
    }
    private static String clean(CharSequence v){return v==null?"":v.toString().trim();}
    Notice extract(StatusBarNotification row){
        return extract(row,lastTrack,previousTrack);
    }
    private Notice extract(StatusBarNotification row,Song current,Song prior){
        Notification n=row.getNotification();
        if(row.isOngoing()||(n.flags&Notification.FLAG_GROUP_SUMMARY)!=0||
            PlaybackNotice.isPlayer(row,current,prior))return null;
        String app=row.getPackageName();
        PackageManager pm=screen.getPackageManager();Drawable icon=null;
        try{
            android.content.pm.ApplicationInfo info=pm.getApplicationInfo(app,0);
            app=clean(pm.getApplicationLabel(info)).replace('\n',' ');
            icon=pm.getApplicationIcon(info);
        }catch(PackageManager.NameNotFoundException|RuntimeException notVisible) {
            try{if(n.getSmallIcon()!=null)icon=n.getSmallIcon().loadDrawable(screen);}
            catch(RuntimeException ignored){}
        }
        if(app.isEmpty())app=row.getPackageName();
        String title=clean(n.extras.getCharSequence(Notification.EXTRA_TITLE));
        String body=clean(n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if(body.isEmpty())body=clean(n.extras.getCharSequence(Notification.EXTRA_TEXT));
        if(body.isEmpty()){
            CharSequence[] lines=n.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if(lines!=null)body=android.text.TextUtils.join("\n",lines);
        }
        if(!title.isEmpty()&&!title.equals(app)&&!body.startsWith(title)){
            body=body.isEmpty()?title:title+"\n"+body;
        }
        if(body.isEmpty())body=clean(n.tickerText);
        if(body.isEmpty())return null;
        long minutes=Math.max(0,(System.currentTimeMillis()-row.getPostTime())/60000);
        String age=minutes<1?"방금":minutes<60?minutes+"분":
                minutes<1440?minutes/60+"시간":minutes/1440+"일";
        long latest=0;
        // Identical consecutive replies in one conversation can reuse a key.
        if(n.extras.containsKey(Notification.EXTRA_MESSAGES)){
            try{
                Parcelable[] items=n.extras.getParcelableArray(Notification.EXTRA_MESSAGES);
                for(Notification.MessagingStyle.Message item:
                        Notification.MessagingStyle.Message.getMessagesFromBundleArray(items)){
                    latest=Math.max(latest,item.getTimestamp());
                }
            }catch(RuntimeException malformed){ /* Fall back to displayed text. */ }
        }
        return new Notice(row.getKey(),app,body,age,icon,0,latest);
    }
    void clearControllers(){
        for(Map.Entry<MediaController,MediaController.Callback> entry:observing.entrySet()){
            try{entry.getKey().unregisterCallback(entry.getValue());}catch(RuntimeException ignored){}
        }
        observing.clear();
    }
    void watch(List<MediaController> active){
        if(!started)return;
        clearControllers();
        if(active!=null)for(MediaController ctl:active){
            MediaController.Callback cb=new MediaController.Callback(){
                @Override public void onMetadataChanged(MediaMetadata meta){scheduleTrack();}
                @Override public void onPlaybackStateChanged(PlaybackState state){scheduleTrack();}
                @Override public void onAudioInfoChanged(MediaController.PlaybackInfo info){scheduleTrack();}
                @Override public void onSessionDestroyed(){
                    main.post(()->{
                        if(!started || observing.get(ctl)!=this)return;
                        observing.remove(ctl);
                        showTrack();
                    });
                }
            };
            try{ctl.registerCallback(cb,main);observing.put(ctl,cb);}catch(RuntimeException ignored){}
        }
        showTrack();
    }
    void scheduleTrack(){
        if(!started)return;
        main.removeCallbacks(choose);main.postDelayed(choose,45);
    }
    private Song describe(MediaController ctl,PlaybackState state,long now){
        MediaMetadata data=ctl.getMetadata();
        String title=data==null?"":clean(data.getText(MediaMetadata.METADATA_KEY_TITLE));
        if(title.isEmpty()&&data!=null)title=clean(data.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE));
        if(title.isEmpty()){
            if(state.getState()!=PlaybackState.STATE_PLAYING)return null;
            // Sessions are controllable even when the player withholds the title.
            try{
                PackageManager pm=screen.getPackageManager();
                title=clean(pm.getApplicationLabel(pm.getApplicationInfo(ctl.getPackageName(),0)));
            }catch(PackageManager.NameNotFoundException|RuntimeException ignored){}
            if(title.isEmpty())title="미디어 재생 중";
            if(data==null)data=new MediaMetadata.Builder().build();
        }
        long anchor=state.getLastPositionUpdateTime();
        String artist=clean(data.getText(MediaMetadata.METADATA_KEY_ARTIST));
        if(artist.isEmpty())artist=clean(data.getText(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE));
        return new Song(title.replace('\n',' '),data.getLong(MediaMetadata.METADATA_KEY_DURATION),
                state.getPosition(),anchor>0?anchor:now,state.getPlaybackSpeed(),state.getActions(),
                artist,clean(data.getText(MediaMetadata.METADATA_KEY_ALBUM)),
                clean(data.getText(MediaMetadata.METADATA_KEY_MEDIA_ID)),clean(ctl.getPackageName()));
    }
    void showTrack(){
        if(!started||(!monitor&&face.demo>=0))return;
        Song next=null;
        MediaController candidate=null;
        long now=SystemClock.elapsedRealtime();
        for(MediaController ctl:observing.keySet()) {
            try{
                PlaybackState state=ctl.getPlaybackState();
                if(state==null)continue;
                if(state.getState()==PlaybackState.STATE_PLAYING){
                    Song playing=describe(ctl,state,now);
                    if(playing==null)continue;
                    next=playing;candidate=ctl;
                    break; // A playing session always wins over the paused candidate.
                }
                if(state.getState()!=PlaybackState.STATE_PAUSED || recent==null
                        || !recent.equals(ctl.getSessionToken()))continue;
                Song info=describe(ctl,state,now);
                Song known=monitor?inspected:(face.song!=null?face.song:lastTrack);
                if(info==null)info=known;
                if(info==null)continue;
                long pos=state.getPosition();
                if(pos<0)pos=info.sameTrack(known)?known.playhead(now):0;
                next=new Song(info,pos,pauseStarted>=0?pauseStarted:now,state.getActions());
                candidate=ctl;
            }catch(RuntimeException unavailable){ /* A session can die between callbacks. */ }
        }
        selected=candidate;
        MediaSession.Token token=selected==null?null:selected.getSessionToken();
        if(!Objects.equals(recent,token))spectrum.reset();
        recent=token;
        pauseStarted=next==null?-1:next.pausedSince;
        applyTrack(next,now);
    }
    void applyTrack(Song next,long now){
        Song current=monitor?inspected:face.song;
        if(next!=null&&!next.sameTrack(lastTrack)){
            spectrum.reset();
            previousTrack=lastTrack;lastTrack=next;
            if(!monitor)scheduleList();
        }else if(next!=null&&current!=null&&Math.abs(next.playhead(now)-current.playhead(now))>1200){
            spectrum.reset();
        }
        if(monitor)inspected=next;
        else face.setSong(next,now,true);
        updateSpectrum();
    }
    // Only open audio while a local session is playing. The user may have
    // selected a TV or other device through the music app.
    private Spectrum.State blocked(){
        if(!screen.prefs.react)return Spectrum.State.OFF;
        if(!started)return Spectrum.State.ACCESS;
        if(!screen.audioAllowed())return Spectrum.State.PERMISSION;
        if(screen.prefs.style==3)return Spectrum.State.PLAIN;
        if(!monitor&&face.protectedNow())return Spectrum.State.PROTECTED;
        Song current=monitor?inspected:face.song;
        if(selected==null||current==null)return Spectrum.State.WAITING;
        if(current.paused())return Spectrum.State.PAUSED;
        try{
            MediaController.PlaybackInfo info=selected.getPlaybackInfo();
            if(info!=null&&info.getPlaybackType()==MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE)
                return Spectrum.State.REMOTE;
        }catch(RuntimeException unavailable){return Spectrum.State.UNAVAILABLE;}
        return null;
    }
    void updateSpectrum(){
        Spectrum.State reason=blocked();
        if(reason==null)spectrum.start();
        else spectrum.stop(reason);
    }
    void settingsChanged(){
        if(!screen.options)return;
        if(screen.running&&screen.panel.tab==2&&screen.prefs.react&&screen.hasAccess()){
            start();
            updateSpectrum();
        }else{
            stop();
            spectrum.stop(screen.prefs.react?Spectrum.State.ACCESS:Spectrum.State.OFF);
        }
    }
    @Override public void transport(int index){
        if(selected==null||face.song==null)return;
        try{
            MediaController.TransportControls controls=selected.getTransportControls();
            if(index<0&&face.song.can(PlaybackState.ACTION_SKIP_TO_PREVIOUS))controls.skipToPrevious();
            if(index==0){
                if(face.song.paused())controls.play();
                else controls.pause();
            }
            if(index>0&&face.song.can(PlaybackState.ACTION_SKIP_TO_NEXT))controls.skipToNext();
        }catch(RuntimeException ignored){scheduleTrack();}
    }
    @Override public void seek(long position){
        if(selected!=null&&face.song!=null&&face.song.can(PlaybackState.ACTION_SEEK_TO))
            try{selected.getTransportControls().seekTo(position);spectrum.reset();}catch(RuntimeException ignored){scheduleTrack();}
    }
}
