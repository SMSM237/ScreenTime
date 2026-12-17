package kr.smsm.sigak;

import android.media.session.PlaybackState;

final class Song {
    final String title;
    final long duration,position,at,actions;
    final float speed;
    final int seed;
    Song(String name,long length,long pos,long anchor,float rate,long allowed) {
        title=name; duration=Math.max(0,length);position=Math.max(0,pos);
        at=anchor;speed=rate;actions=allowed;
        seed=name.hashCode()^(int)(length/1000);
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
