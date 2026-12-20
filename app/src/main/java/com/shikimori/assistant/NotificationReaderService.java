package com.shikimori.assistant;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;

/** Phase 1: read active notifications aloud on command. */
public class NotificationReaderService extends NotificationListenerService {
    private static NotificationReaderService instance;

    @Override public void onListenerConnected() { instance = this; }
    @Override public void onListenerDisconnected() { if (instance == this) instance = null; }

    public static boolean isRunning() { return instance != null; }

    /** Returns human-readable summaries, newest last. Empty if none/no access. */
    public static List<String> summaries() {
        List<String> out = new ArrayList<>();
        if (instance == null) return out;
        try {
            StatusBarNotification[] all = instance.getActiveNotifications();
            if (all == null) return out;
            for (StatusBarNotification sbn : all) {
                if (sbn.isOngoing()) continue;
                CharSequence title = sbn.getNotification().extras
                        .getCharSequence("android.title");
                CharSequence text = sbn.getNotification().extras
                        .getCharSequence("android.text");
                String app = sbn.getPackageName();
                int dot = app.lastIndexOf('.');
                if (dot >= 0) app = app.substring(dot + 1);
                StringBuilder sb = new StringBuilder(app);
                if (title != null) sb.append(": ").append(title);
                if (text != null) sb.append(" — ").append(text);
                out.add(sb.toString());
            }
        } catch (Exception ignored) { }
        return out;
    }
}
