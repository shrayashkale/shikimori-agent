package com.shikimori.assistant;

import com.phoneuse.R;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fires reminder/alarm notifications set by voice. */
public class ReminderReceiver extends BroadcastReceiver {
    public static final String EXTRA_TEXT = "reminder_text";
    public static final String CHANNEL = "shikimori_reminders";

    @Override public void onReceive(Context ctx, Intent intent) {
        String text = intent.getStringExtra(EXTRA_TEXT);
        if (text == null) text = "Reminder, senpai!";
        NotificationManager nm = (NotificationManager)
                ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Shikimori reminders", NotificationManager.IMPORTANCE_HIGH));
        Notification n = new Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Shikimori 💗")
                .setContentText(text)
                .setAutoCancel(true)
                .build();
        nm.notify((int) (System.currentTimeMillis() % 100000), n);
        AssistantTts.get(ctx).speak("Senpai, reminder: " + text);
    }
}
