package kr.smsm.sigak;

import android.media.session.PlaybackState;


final class Song {
    final String title,artist,source;
    final long duration,position,at,actions;
    final float speed;
    private final String album,mediaId;
    final long pausedSince;
    boolean paused(){return pausedSince>=0;}
    Song(String name,long length,long pos,long anchor,float rate,long allowed) {
        this(name,length,pos,anchor,rate,allowed,"","","","");
    }
    Song(String name,long length,long pos,long anchor,float rate,long allowed,
         String artist,String album,String mediaId,String source) {
        this.artist=artist;this.source=source;
        title=name; duration=Math.max(0,length);position=Math.max(0,pos);
        at=anchor;speed=rate;actions=allowed;pausedSince=-1;
        this.album=album;this.mediaId=mediaId;
    }
    // Keep the original identity, even when the player clears its metadata
    // or incorrectly continues to report a positive speed on pause.
    Song(Song track,long stoppedAt,long since,long allowed){
        title=track.title; artist=track.artist; source=track.source;
        album=track.album;mediaId=track.mediaId;
        duration=track.duration; position=Math.max(0,stoppedAt);
        pausedSince=since; at=since; speed=0; actions=allowed;
    }
    boolean sameTrack(Song other){
        return other!=null && title.equals(other.title) && album.equals(other.album)
                && mediaId.equals(other.mediaId) && duration/1000==other.duration/1000
                && artist.equals(other.artist) && source.equals(other.source);
    }
    long playhead(long time) {
        long t=position+(long)(Math.max(0,time-at)*speed);
        if(duration<=0)return Math.max(t,0);
        return Math.min(t,duration);
    }
    boolean can(long action){return (actions&action)!=0;}
    static final String[] TITLES={"Midnight Walk (Riverside Mix)","Slow Tide","밤 산책을 마치고 돌아오는 길"};
    static Song sample(int track,long pos,long now){
        int n=Math.floorMod(track,TITLES.length);
        return new Song(TITLES[n],new int[]{218000,184000,231000}[n],pos,now,1f,
          PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SKIP_TO_NEXT|
          PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_PAUSE);
    }
}
