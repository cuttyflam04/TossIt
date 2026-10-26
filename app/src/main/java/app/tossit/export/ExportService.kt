package app.tossit.export

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import android.widget.Toast
import app.tossit.R
import app.tossit.slideshow.SlideTransition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Fabrique la vidéo de l'atelier au premier plan : elle continue app fermée ou écran éteint.
 * Notification de progression (avec Annuler), puis « Vidéo prête » avec Ouvrir et Partager. Un export à la fois.
 */
class ExportService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var work: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            work?.cancel()
            return START_NOT_STICKY
        }
        if (work?.isActive == true) {
            Toast.makeText(this, R.string.export_busy, Toast.LENGTH_SHORT).show()
            return START_NOT_STICKY
        }
        val job = intent?.toJob() ?: run { stopSelf(); return START_NOT_STICKY }
        summary = videoSummary(this, job.ids.size, job.ids.size * job.photoSeconds)
        channels()
        val type = if (Build.VERSION.SDK_INT >= 35) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        startForeground(PROGRESS_ID, progress(0f), type)
        val wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TossIt:export").apply { acquire(MAX_VIDEO_MS * 3) }
        work = scope.launch {
            var shown = -1
            val result = try {
                val result = VideoExporter(applicationContext).export(job) { p ->
                    val percent = (p * 100).toInt()
                    if (percent != shown) { shown = percent; notify(PROGRESS_ID, progress(p)) }
                }
                VideoReady.store(applicationContext, VideoReady.Video(result.uri, job.ids.size, job.ids.size * job.photoSeconds, result.musicFailed))
                done(result.uri, result.musicFailed)
            } catch (e: CancellationException) {
                null // annulée : pas de notification de résultat
            } catch (e: Exception) {
                Log.e("TossIt", "export vidéo", e)
                failed()
            }
            if (wake.isHeld) wake.release()
            stopForeground(STOP_FOREGROUND_REMOVE)
            result?.let { notify(RESULT_ID, it) }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** « 12 photos · 1 min », pour les notifications de cette vidéo. */
    private var summary = ""

    /** Progression discrète (sans son), résultat visible (il s'affiche en haut de l'écran). */
    private fun channels() = getSystemService(NotificationManager::class.java).createNotificationChannels(
        listOf(
            NotificationChannel(CHANNEL, getString(R.string.export_channel), NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(CHANNEL_DONE, getString(R.string.export_channel_done), NotificationManager.IMPORTANCE_HIGH),
        ),
    )

    private fun notify(id: Int, notification: Notification) {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            getSystemService(NotificationManager::class.java).notify(id, notification)
        }
    }

    private fun progress(p: Float): Notification = Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(BRAND)
        .setColorized(true) // notification de premier plan : fond à la couleur de TossIt
        .setContentTitle(getString(R.string.export_progress))
        .setContentText(getString(R.string.export_progress_text, summary, (p * 100).toInt()))
        .setProgress(100, (p * 100).toInt(), p == 0f)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .addAction(
            Notification.Action.Builder(
                null, getString(R.string.cancel),
                PendingIntent.getService(this, 1, Intent(this, ExportService::class.java).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE),
            ).build(),
        )
        .build()

    private fun done(uri: Uri, musicFailed: Boolean): Notification {
        val open = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val share = Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            null,
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val text = summary + " · " + getString(if (musicFailed) R.string.export_done_no_music else R.string.export_done_tap)
        val thumb = VideoReady.thumbnail(this, uri)
        return Notification.Builder(this, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(BRAND)
            .setContentTitle(getString(R.string.export_done))
            .setContentText(text)
            .apply {
                if (thumb != null) {
                    setLargeIcon(thumb)
                    // Dépliée : la première image de la vidéo en grand.
                    setStyle(Notification.BigPictureStyle().bigPicture(thumb).bigLargeIcon(null as android.graphics.Bitmap?).setSummaryText(text))
                } else {
                    setStyle(Notification.BigTextStyle().bigText(text))
                }
            }
            .setContentIntent(PendingIntent.getActivity(this, 2, open, PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.export_open), PendingIntent.getActivity(this, 3, open, PendingIntent.FLAG_IMMUTABLE)).build())
            .addAction(Notification.Action.Builder(null, getString(R.string.share), PendingIntent.getActivity(this, 4, share, PendingIntent.FLAG_IMMUTABLE)).build())
            .build()
    }

    private fun failed() = Notification.Builder(this, CHANNEL_DONE)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(BRAND)
        .setContentTitle(getString(R.string.export_failed))
        .setContentText(getString(R.string.export_failed_text))
        .setStyle(Notification.BigTextStyle().bigText(getString(R.string.export_failed_text)))
        .setAutoCancel(true)
        .build()

    companion object {
        private const val CHANNEL = "export"
        private const val CHANNEL_DONE = "export_done"
        private const val BRAND = 0xFFFF6A00.toInt()
        private const val PROGRESS_ID = 4301
        private const val RESULT_ID = 4302
        private const val ACTION_CANCEL = "app.tossit.EXPORT_CANCEL"

        /** Lance la fabrication de la vidéo en arrière-plan. */
        fun start(context: Context, job: ExportJob) {
            context.startForegroundService(
                Intent(context, ExportService::class.java)
                    .putExtra("ids", job.ids.toLongArray())
                    .putExtra("transition", job.transition.name)
                    .putExtra("slowMotion", job.slowMotion)
                    .putExtra("photoSeconds", job.photoSeconds)
                    .putExtra("music", job.music?.toString())
                    .putExtra("musicStartMs", job.musicStartMs)
                    .putExtra("composedSeed", job.composedSeed ?: Long.MIN_VALUE),
            )
        }

        private fun Intent.toJob(): ExportJob? {
            val ids = getLongArrayExtra("ids")?.toList()?.takeIf { it.isNotEmpty() } ?: return null
            return ExportJob(
                ids = ids,
                transition = runCatching { SlideTransition.valueOf(getStringExtra("transition")!!) }.getOrDefault(SlideTransition.RANDOM),
                slowMotion = getBooleanExtra("slowMotion", true),
                photoSeconds = getIntExtra("photoSeconds", 5),
                music = getStringExtra("music")?.let(Uri::parse),
                musicStartMs = getLongExtra("musicStartMs", 0),
                composedSeed = getLongExtra("composedSeed", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE },
            )
        }
    }
}
