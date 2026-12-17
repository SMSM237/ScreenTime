package kr.smsm.sigak;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.lang.ref.WeakReference;

/** Only signals changes. No notification text is retained by this service. */
public final class NoticeService extends NotificationListenerService {
    static WeakReference<Live> display=new WeakReference<>(null);
    static NoticeService connected;
    private void signal(){Live l=display.get();if(l!=null)l.scheduleList();}
    @Override public void onListenerConnected(){connected=this;signal();}
    @Override public void onNotificationPosted(StatusBarNotification posted){
        Live l=display.get();if(l!=null)l.onPost(posted.getKey());
    }
    @Override public void onNotificationRemoved(StatusBarNotification removed){
        Live l=display.get();if(l!=null)l.onRemove(removed.getKey());
    }
    @Override public void onListenerDisconnected(){if(connected==this)connected=null;signal();}
    @Override public void onDestroy(){if(connected==this)connected=null;signal();super.onDestroy();}
}
