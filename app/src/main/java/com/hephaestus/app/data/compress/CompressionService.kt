package com.hephaestus.app.data.compress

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
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.hephaestus.app.MainActivity
import com.hephaestus.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Keeps the app alive while a batch compresses (the work itself runs in
 * [CompressionManager]) and shows its progress as a notification.
 */
class CompressionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel(this)
        ServiceCompat.startForeground(
            this,
            PROGRESS_ID,
            progressNotification(0, 0, null),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        // Keep the CPU on with the screen off; long videos can take a while.
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hephaestus:compression")
                .apply { acquire(MAX_RUN_MS) }
        }
        val manager = CompressionManager.get(this)
        scope.launch {
            combine(manager.items, manager.running) { items, running -> items to running }.collect { (items, running) ->
                if (running) {
                    val done = items.count { it.status != ItemStatus.QUEUED }
                    val current = items.firstOrNull { it.status == ItemStatus.QUEUED }?.name
                    notify(PROGRESS_ID, progressNotification(done, items.size, current))
                } else {
                    ServiceCompat.stopForeground(this@CompressionService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    if (items.isNotEmpty()) notify(DONE_ID, doneNotification(items.count { it.worthKeeping }))
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    /** Android 15+ limits how long this kind of service may run; keep what's finished. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        CompressionManager.get(this).cancel()
        stopSelf()
    }

    override fun onDestroy() {
        wakeLock?.takeIf { it.isHeld }?.release()
        scope.cancel()
        super.onDestroy()
    }

    private fun notify(id: Int, notification: android.app.Notification) {
        // Without notification permission (Android 13+) this is silently skipped; work continues.
        runCatching { NotificationManagerCompat.from(this).notify(id, notification) }
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun progressNotification(done: Int, total: Int, current: String?) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_hephaestus)
            .setContentTitle(if (total == 0) "Compressing…" else "Compressing $done of $total")
            .setContentText(current)
            .setProgress(total, done, total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp())
            .build()

    private fun doneNotification(ready: Int) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_hephaestus)
            .setContentTitle("Compression finished")
            .setContentText("$ready ready to review. Nothing is replaced until you approve.")
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build()

    companion object {
        private const val CHANNEL_ID = "compression"
        private const val PROGRESS_ID = 1
        private const val DONE_ID = 2
        private const val MAX_RUN_MS = 6 * 60 * 60 * 1000L

        private fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Compression", NotificationManager.IMPORTANCE_LOW),
            )
        }
    }
}
