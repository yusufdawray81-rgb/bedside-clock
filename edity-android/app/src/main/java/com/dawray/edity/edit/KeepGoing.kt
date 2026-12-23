package com.dawray.edity.edit

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.dawray.edity.R

/**
 * Keeps an edit or an export going while Edity isn't on screen: without this,
 * Android freezes or closes the app a little while after you leave it. Shows a
 * progress notification, and one when it's finished. It does no work itself.
 */
class KeepGoing : Service() {
    private var awake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        val shown = runCatching { ServiceCompat.startForeground(this, WORKING, working(this, title, 0f, ""), type) }.isSuccess
        up = true
        if (!shown || !running) {
            stopSelf()
            return START_NOT_STICKY
        }
        awake = awake ?: (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "edity:working").apply { setReferenceCounted(false); acquire(3 * 3600_000L) }
        return START_NOT_STICKY
    }

    /** Android's time limit for this kind of service (hours): bow out instead of being closed. */
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        up = false
        awake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        private const val WORKING = 1
        private const val DONE = 2
        private const val PROGRESS_CHANNEL = "working"
        private const val DONE_CHANNEL = "done"

        @Volatile private var running = false
        /** The service has shown its notification. Stopping it any sooner makes Android close the app. */
        @Volatile private var up = false
        @Volatile private var title = ""
        @Volatile private var last = 0L

        /** Call while Edity is on screen, before the slow work starts. */
        fun start(context: Context, title: String) {
            this.title = title
            running = true
            channels(context)
            manager(context).cancel(DONE)
            // If the phone says no, the work still runs; it's just safest with Edity open.
            runCatching { androidx.core.content.ContextCompat.startForegroundService(context, Intent(context, KeepGoing::class.java)) }
        }

        fun update(context: Context, progress: Float, line: String) {
            val now = System.currentTimeMillis()
            if (!running || now - last < 700) return
            last = now
            runCatching { manager(context).notify(WORKING, working(context, title, progress, line)) }
        }

        /** The work is over: takes the progress away and says how it went, unless Edity is on screen already. */
        fun finish(context: Context, title: String, line: String) {
            stop(context)
            if (onScreen()) return
            runCatching {
                manager(context).notify(
                    DONE,
                    NotificationCompat.Builder(context, DONE_CHANNEL).setSmallIcon(R.drawable.ic_working).setColor(GOLD)
                        .setContentTitle(title).setContentText(line).setStyle(NotificationCompat.BigTextStyle().bigText(line))
                        .setAutoCancel(true).setContentIntent(open(context)).build(),
                )
            }
        }

        fun stop(context: Context) {
            running = false
            if (up) runCatching { context.stopService(Intent(context, KeepGoing::class.java)) }
            if (up) manager(context).cancel(WORKING)
        }

        private fun working(context: Context, title: String, progress: Float, line: String): Notification =
            NotificationCompat.Builder(context, PROGRESS_CHANNEL).setSmallIcon(R.drawable.ic_working).setColor(GOLD)
                .setContentTitle(title).setContentText(line).setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
                .setProgress(100, (progress * 100).toInt(), progress <= 0f)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setContentIntent(open(context)).build()

        private fun open(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0, Intent(context, com.dawray.edity.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        private fun onScreen(): Boolean {
            val me = android.app.ActivityManager.RunningAppProcessInfo()
            android.app.ActivityManager.getMyMemoryState(me)
            return me.importance == android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        }

        private fun channels(context: Context) = manager(context).createNotificationChannels(
            listOf(
                NotificationChannel(PROGRESS_CHANNEL, "Editing and exporting", NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(DONE_CHANNEL, "Finished videos", NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )

        private fun manager(context: Context) = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        private const val GOLD = 0xFFF5B82E.toInt()
    }
}
