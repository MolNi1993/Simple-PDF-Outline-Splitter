package io.github.outlinesplitter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Vordergrunddienst: Die Verarbeitung läuft weiter, wenn die App in den Hintergrund
 * geht, der Bildschirm ausgeht oder die App aus der Übersicht geschoben wird.
 */
class SplitService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotify = 0L

    /** Nur auf dem Hauptthread gelesen/geschrieben – Start und Ende sind damit sauber serialisiert. */
    private var jobRunning = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            SplitController.requestCancel()
            return START_NOT_STICKY
        }
        // Immer zuerst in den Vordergrund – sonst beendet Android die App nach startForegroundService().
        try {
            ServiceCompat.startForeground(
                this, NOTIF_PROGRESS, buildProgressNotification(SplitController.state.value.progress?.takeIf { jobRunning }),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
            )
        } catch (e: Exception) {
            DebugLog.e("Foreground service could not be started – processing continues anyway", e)
        }
        // Läuft bereits ein Durchgang, übernimmt dessen Abschluss den neuen Start (siehe onJobFinished).
        if (!jobRunning) launchJob()
        return START_NOT_STICKY
    }

    private fun launchJob() {
        jobRunning = true
        if (wakeLock == null) {
            wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pdfsplit:work")
                .apply { setReferenceCounted(false) }
        }
        wakeLock?.acquire(6 * 60 * 60 * 1000L)
        DebugLog.i("Background service: run started")
        scope.launch {
            try {
                SplitController.runAll(applicationContext) { p ->
                    val now = System.currentTimeMillis()
                    if (now - lastNotify > 700 || p.finishedAt != null) {
                        lastNotify = now
                        notifySafe(NOTIF_PROGRESS, buildProgressNotification(p))
                    }
                }
            } catch (t: Throwable) {
                DebugLog.e("Unexpected error in the service", t)
                SplitController.markStopped()
            } finally {
                postDoneNotification()
                main.post(::onJobFinished)
            }
        }
    }

    private fun onJobFinished() {
        jobRunning = false
        // Wurde in der Zwischenzeit erneut „Jetzt aufteilen“ gedrückt, direkt weitermachen.
        if (SplitController.state.value.running) {
            DebugLog.i("Background service: new run directly afterwards")
            launchJob()
            return
        }
        wakeLock?.let { if (it.isHeld) it.release() }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        DebugLog.i("Background service stopped")
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15: Zeitlimit für dataSync-Dienste erreicht – sofort aus dem Vordergrund gehen
        DebugLog.w("Background service time limit reached – cancelling")
        SplitController.requestCancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        wakeLock?.let { if (it.isHeld) it.release() }
        scope.cancel()
        super.onDestroy()
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun buildProgressNotification(p: RunProgress?): Notification {
        val cancelPi = PendingIntent.getBroadcast(
            this, 1, Intent(this, CancelReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pct = ((p?.fraction ?: 0f) * 100).toInt()
        val text = if (p == null) Txt.get(R.string.detail_preparing) else buildString {
            append(Txt.get(R.string.percent, pct)).append(" · ").append(Format.duration(p.elapsedMs()))
            p.remainingMs()?.let { append(" · ").append(Txt.get(R.string.notif_remaining, Format.duration(it))) }
        }
        val sub = p?.let { Txt.get(R.string.notif_file, it.fileIndex + 1, it.fileCount, it.fileName) }
        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_split)
            .setContentTitle(Txt.get(R.string.notif_running_title))
            .setContentText(text)
            .setSubText(sub)
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOfNotNull(text, sub, p?.detail).joinToString("\n")))
            .setProgress(100, pct, p == null)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent())
            .addAction(0, Txt.get(R.string.btn_cancel), cancelPi)
            .build()
    }

    private fun postDoneNotification() {
        val s = SplitController.state.value
        val res = s.results.values
        val ok = res.count { it.status == ResultStatus.OK }
        val failed = res.count { it.status == ResultStatus.FAILED }
        val parts = res.sumOf { it.parts.size }
        val dur = s.progress?.elapsedMs()?.let(Format::duration) ?: ""
        val title = when {
            s.lastRunCancelled -> Txt.get(R.string.notif_done_cancelled)
            failed > 0 -> Txt.get(R.string.notif_done_errors, failed)
            else -> Txt.get(R.string.notif_done_ok)
        }
        val text = Txt.get(R.string.notif_done_text, Txt.plural(R.plurals.parts_n, parts, parts), ok, res.size, dur)
        notifySafe(
            NOTIF_DONE,
            NotificationCompat.Builder(this, CHANNEL_DONE)
                .setSmallIcon(R.drawable.ic_stat_split)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(openAppIntent())
                .build()
        )
    }

    private fun notifySafe(id: Int, n: Notification) {
        try {
            NotificationManagerCompat.from(this).notify(id, n)
        } catch (_: SecurityException) {
            // Benachrichtigungen nicht erlaubt – Verarbeitung läuft trotzdem
        }
    }

    companion object {
        const val ACTION_CANCEL = "io.github.outlinesplitter.CANCEL"
        const val CHANNEL_PROGRESS = "progress"
        const val CHANNEL_DONE = "done"
        private const val NOTIF_PROGRESS = 1
        const val NOTIF_DONE = 2

        fun createChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_PROGRESS, Txt.get(R.string.channel_progress), NotificationManager.IMPORTANCE_LOW)
                    .apply { description = Txt.get(R.string.channel_progress_desc) }
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, Txt.get(R.string.channel_done), NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = Txt.get(R.string.channel_done_desc) }
            )
        }
    }
}

/** Empfängt „Abbrechen“ aus der Benachrichtigung. */
class CancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SplitController.requestCancel()
    }
}

object Format {
    fun duration(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        val loc = AppLanguage.locale
        return if (h > 0) String.format(loc, "%d:%02d:%02d", h, m, sec) else String.format(loc, "%d:%02d", m, sec)
    }

    fun size(bytes: Long): String {
        val loc = AppLanguage.locale
        return when {
            bytes < 0 -> Txt.get(R.string.size_unknown)
            bytes < 1024 -> String.format(loc, "%d B", bytes)
            bytes < 1024 * 1024 -> String.format(loc, "%.0f KB", bytes / 1024.0)
            else -> String.format(loc, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
