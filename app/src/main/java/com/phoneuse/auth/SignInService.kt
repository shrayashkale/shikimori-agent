package com.phoneuse.auth

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.phoneuse.R
import com.phoneuse.i18n.tr
import com.phoneuse.ui.MainActivity

/** Keep the local HTTP listener responsive while the user is approving in a browser. */
class SignInService : Service() {
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (PlanSignIn.state.value != SignInState.Waiting) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val title = tr("ChatGPT sign-in", "ChatGPT 로그인")
        val channel = "plan_sign_in"
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(channel, title, NotificationManager.IMPORTANCE_LOW))
        val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val notification = Notification.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_stat_phoneuse)
            .setContentTitle(title)
            .setContentText(tr("Waiting for browser approval", "브라우저 승인을 기다리고 있어요"))
            .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .build()
        try {
            startForeground(0x5011, notification)
            // Leave headroom before Android's short-service limit. The sign-in itself can still finish.
            handler.postDelayed({ stopSelf(startId) }, 150_000)
        } catch (_: RuntimeException) {
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) = stopSelf(startId)

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
