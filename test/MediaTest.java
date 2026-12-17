package kr.smsm.sigak;

import android.app.Notification;
import android.content.Context;
import android.os.Process;
import android.service.notification.StatusBarNotification;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=37,qualifiers="ko-rKR-sw760dp-w1020dp-h770dp-land-xhdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MediaTest {
    static final String UI="com.android.systemui";
    static StatusBarNotification note(String owner,int id,String channel,String title,String body) {
        Context c=RuntimeEnvironment.getApplication();
        Notification n=new Notification.Builder(c,channel).setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title).setContentText(body).build();
        return new StatusBarNotification(owner,owner,id,null,42,42,0,n,
                Process.myUserHandle(),System.currentTimeMillis());
    }
    @Test public void systemPlayerWithoutSessionAndTransport() {
        try(org.robolectric.android.controller.ActivityController<ClockActivity> ctl=Robolectric.buildActivity(ClockActivity.class).setup()){
            Live live=ctl.get().live;
            assertNull(live.extract(note(UI,1,"MEDIA_CONTROLS","City Nights","Sample artist")));
            assertNull(live.extract(note(UI,2,"sys","미디어 출력","헤드폰")));
            assertNull(live.extract(note("android",3,"sys","Now playing","City Nights")));
            StatusBarNotification controls=note(UI,4,"SYS","Player","Song");
            controls.getNotification().actions=new Notification.Action[]{
                    new Notification.Action.Builder(0,"이전 곡",null).build(),
                    new Notification.Action.Builder(0,"일시중지",null).build()};
            assertNull(live.extract(controls));
        }
    }
    @Test public void styleOnlyAndRealMessages() {
        try(org.robolectric.android.controller.ActivityController<ClockActivity> ctl=Robolectric.buildActivity(ClockActivity.class).setup()){
            Live live=ctl.get().live;
            StatusBarNotification row=note("demo.player",8,"custom","City Nights","Sample artist");
            row.getNotification().extras.putString(Notification.EXTRA_TEMPLATE,
                    "android.app.Notification$DecoratedMediaCustomViewStyle");
            assertNull(live.extract(row));
            assertNotNull(live.extract(note(UI,9,"ALERTS","배터리가 부족합니다","15% 남음")));
            assertNotNull(live.extract(note(UI,10,"media_projection","화면 공유 중","공유 중지")));
            assertNotNull(live.extract(note("demo.chat",11,"messages","Now playing","일시중지")));
            assertNotNull(live.extract(note("demo.player",12,"news","새 앨범 발매","오늘 공개")));
        }
    }

    @Test public void oneUiOngoingCardInEveryVisibleFieldAndMetadata(){
        try(org.robolectric.android.controller.ActivityController<ClockActivity> ctl=Robolectric.buildActivity(ClockActivity.class).setup()){
            Live live=ctl.get().live;
            String label="MediaOngoingActivity";
            assertNull("title",live.extract(note(UI,31,"SYS",label,"")));
            assertNull("body",live.extract(note(UI,32,"SYS","시스템 UI",label)));
            assertNull("channel",live.extract(note(UI,33,"Media_Ongoing_Activity_channel","Music controls","Unknown")));
            for(String key:new String[]{Notification.EXTRA_SUB_TEXT, Notification.EXTRA_BIG_TEXT,
                    Notification.EXTRA_TITLE_BIG, Notification.EXTRA_SUMMARY_TEXT, Notification.EXTRA_TEMPLATE}){
                StatusBarNotification row=note(UI,34,"SYS","System UI","Unknown");
                row.getNotification().extras.putString(key,"oneui/MediaOngoingActivity:2");
                assertNull(key,live.extract(row));
            }
            StatusBarNotification lines=note("com.samsung.android.systemui",35,"SYS","재생","내용");
            lines.getNotification().extras.putCharSequenceArray(Notification.EXTRA_TEXT_LINES,
                    new CharSequence[]{"노래", "Media Ongoing Activity"});
            assertNull(live.extract(lines));
            StatusBarNotification ticker=note(UI,36,"SYS","제어","내용");
            ticker.getNotification().tickerText="MEDIA-ONGOING-ACTIVITY";
            assertNull(live.extract(ticker));
            StatusBarNotification tag=new StatusBarNotification("demo.player",UI,37,"MediaOngoingActivity:9",42,42,
                    0,note(UI,37,"SYS","제어","내용").getNotification(),Process.myUserHandle(),System.currentTimeMillis());
            assertNull(live.extract(tag));
            assertNotNull(live.extract(note("demo.chat",38,"messages","친구","MediaOngoingActivity")));
            assertNotNull(live.extract(note(UI,39,"BatteryOngoingActivity","과열 경고","충전을 중단했습니다.")));
        }
    }
}
