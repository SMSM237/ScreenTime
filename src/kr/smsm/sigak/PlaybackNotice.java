package kr.smsm.sigak;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import java.util.Locale;

/** Classify the duplicate card only in our local list. Never dismiss a system notification. */
final class PlaybackNotice {
    private PlaybackNotice() {}
    private static final String[] CARD_FIELDS={
        Notification.EXTRA_TITLE, Notification.EXTRA_TITLE_BIG, Notification.EXTRA_TEXT,
        Notification.EXTRA_BIG_TEXT, Notification.EXTRA_SUB_TEXT, Notification.EXTRA_SUMMARY_TEXT,
        Notification.EXTRA_INFO_TEXT, Notification.EXTRA_TEMPLATE, "androidx.core.app.extra.COMPAT_TEMPLATE"
    };

    // One UI can post "MediaOngoingActivity" with no media session, category,
    // actions or ongoing flag. The identifier may itself be the visible text.
    private static boolean ongoingMedia(CharSequence value) {
        if (value==null || value.length()<20) return false;
        String id=key(value).replace(".","").replace("\u200b","").replace("\t","");
        return id.contains("mediaongoingactivity") || id.contains("ongoingactivitymedia");
    }

    private static boolean ongoingCard(StatusBarNotification row) {
        Notification n=row.getNotification();
        if (ongoingMedia(n.getChannelId()) || ongoingMedia(row.getTag()) || ongoingMedia(n.getGroup())
                || ongoingMedia(row.getGroupKey()) || ongoingMedia(n.getShortcutId()) || ongoingMedia(n.category)
                || ongoingMedia(n.tickerText)) return true;
        for (String field:CARD_FIELDS)
            if (ongoingMedia(n.extras.getCharSequence(field))) return true;
        CharSequence[] lines=n.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (lines!=null) for (CharSequence line:lines) if (ongoingMedia(line)) return true;
        return false;
    }

    static boolean isPlayer(StatusBarNotification row, Song track, Song previous) {
        Notification n = row.getNotification();
        Bundle extras = n.extras;
        boolean system = fromSystemUi(row);
        if (system && ongoingCard(row)) return true;
        if (Notification.CATEGORY_TRANSPORT.equals(n.category)
                || extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
                || extras.containsKey("android.compactActions")
                || mediaStyle(extras.getString(Notification.EXTRA_TEMPLATE))
                || mediaStyle(extras.getString("androidx.core.app.extra.COMPAT_TEMPLATE"))) return true;

        // Protect conversations and alarms even if someone sends the current song title.
        if (Notification.CATEGORY_MESSAGE.equals(n.category) || Notification.CATEGORY_CALL.equals(n.category)
                || Notification.CATEGORY_ALARM.equals(n.category) || extras.containsKey(Notification.EXTRA_MESSAGES)) return false;

        String owner = row.getPackageName();
        boolean source = track != null && owner.equals(track.source);
        if (!system && !source) return false;
        if (mediaChannel(n.getChannelId()) || mediaChannel(row.getTag()) || mediaChannel(n.getGroup())) return true;
        int controls = 0;
        if (n.actions != null) for (Notification.Action action : n.actions) {
            if (action != null && playbackButton(key(action.title))) controls++;
        }
        if (controls >= 2 || (system && controls > 0)) return true;

        String title = key(extras.getCharSequence(Notification.EXTRA_TITLE));
        String body = key(extras.getCharSequence(Notification.EXTRA_TEXT));
        if (body.isEmpty()) body = key(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (body.isEmpty()) body = key(n.tickerText);
        if (system) {
            if (playerLabel(title) || playerLabel(body) || playerLabel(key(extras.getCharSequence(Notification.EXTRA_SUB_TEXT)))) return true;
            return matches(track,title,body) || matches(previous,title,body);
        }
        // Keep recommendations, downloads and messaging from the player itself.
        return matches(track,title,body) && (controls > 0 ||
                (!track.artist.isEmpty() && body.equals(key(track.artist))));
    }

    static boolean fromSystemUi(StatusBarNotification row) {
        return systemUi(row.getPackageName()) || systemUi(row.getOpPkg());
    }

    private static boolean systemUi(String p) {
        return "com.android.systemui".equals(p) || "com.samsung.android.systemui".equals(p)
                || (p!=null && (p.startsWith("com.android.systemui.") || p.startsWith("com.samsung.android.systemui.")))
                || "android".equals(p) || "com.samsung.android.app.aodservice".equals(p);
    }

    private static boolean mediaStyle(String s) {
        return s != null && (s.endsWith("MediaStyle") || s.endsWith("DecoratedMediaCustomViewStyle"));
    }

    private static boolean matches(Song song, String title, String body) {
        if (song == null) return false;
        String track = key(song.title);
        if (track.isEmpty()) return false;
        if (title.equals(track) || body.equals(track)) return true;
        String artist=key(song.artist);
        return (!artist.isEmpty() && (title.contains(artist) || body.contains(artist))
                && (title.contains(track) || body.contains(track))) ||
                (track.length() >= 4 && (title.contains(track) || body.contains(track)));
    }

    private static boolean mediaChannel(String value) {
        String id = key(value);
        return id.equals("media") || id.equals("music") || id.equals("playback")
                || id.equals("mediaplay") || id.contains("mediaplayer") || id.contains("mediaplayback")
                || id.contains("mediacontrol") || id.contains("mediasession") || id.contains("mediaoutput")
                || id.contains("mediaresumption") || id.contains("nowplaying") || ongoingMedia(id)
                || id.contains("nowbarmedia") || id.contains("nowbarmusic")
                || id.contains("musicplayer") || id.contains("musiccontrol") || id.contains("musicplayback");
    }

    private static boolean playerLabel(String text) {
        return text.equals("미디어") || text.equals("media") || text.equals("음악") || text.equals("music")
                || text.startsWith("미디어출력") || text.startsWith("미디어컨트롤") || text.startsWith("미디어제어")
                || text.startsWith("미디어플레이어") || text.startsWith("미디어재생") || text.startsWith("음악재생")
                || text.equals("재생중") || text.startsWith("현재재생중") || text.startsWith("노래재생중")
                || text.startsWith("nowplaying") || text.startsWith("mediaplayer") || text.startsWith("mediaoutput")
                || text.startsWith("mediacontrol") || text.startsWith("musicplayer") || text.startsWith("playingon");
    }

    private static boolean playbackButton(String text) {
        switch (text) {
            case "play": case "pause": case "play/pause": case "previous": case "next":
            case "previoustrack": case "nexttrack": case "skiptonext": case "skiptoprevious":
            case "재생": case "일시중지": case "일시정지": case "재생/일시중지": case "재생/일시정지":
            case "이전곡": case "다음곡": case "이전트랙": case "다음트랙": return true;
            default: return false;
        }
    }

    private static String key(CharSequence value) {
        return value == null ? "" : value.toString().toLowerCase(Locale.ROOT)
                .replace(" ", "").replace("_", "").replace("-", "").replace("\n", "").trim();
    }
}
