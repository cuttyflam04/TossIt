package app.tossit.update

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.net.toUri
import app.tossit.MainActivity
import app.tossit.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Mise à jour intégrée : vérifie tous les 3 jours (JobScheduler, même app fermée) ou à la demande,
 * télécharge l'APK en arrière-plan, vérifie son empreinte, prévient, puis installe par PackageInstaller.
 * Internet ne sert qu'à ça : lire tossit-version.json et télécharger l'APK, sur le site de l'auteur.
 */
object Updates {
    private const val VERSION_URL = "https://aracho-dommum.pages.dev/tossit-version.json"
    private const val JOB_ID = 4201
    private const val CHANNEL = "updates"
    private const val NOTIFICATION_ID = 4201
    const val ACTION_INSTALL = "app.tossit.INSTALL_UPDATE"
    private const val TAG = "TossIt"

    sealed interface Result {
        data object UpToDate : Result
        data class Ready(val info: UpdateInfo) : Result
        data object Failed : Result
    }

    private fun prefs(context: Context) = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    fun autoEnabled(context: Context) = prefs(context).getBoolean("auto", true)

    fun setAuto(context: Context, on: Boolean) {
        prefs(context).edit { putBoolean("auto", on) }
        if (on) schedule(context) else context.getSystemService(JobScheduler::class.java).cancel(JOB_ID)
    }

    /** À chaque démarrage de l'app : s'assure que la vérification périodique est planifiée (une seule fois). */
    fun schedule(context: Context) {
        if (!autoEnabled(context)) return
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (scheduler.getPendingJob(JOB_ID) != null) return
        scheduler.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(context, UpdateJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(TimeUnit.DAYS.toMillis(3))
                .setPersisted(true) // survit au redémarrage du téléphone
                .build(),
        )
    }

    fun installedVersion(context: Context): Long = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode

    /** Lit la dernière version publiée ; si elle est plus récente, la télécharge et vérifie son empreinte. */
    suspend fun check(context: Context): Result = withContext(Dispatchers.IO) {
        try {
            val info = parseUpdateInfo(get(VERSION_URL).bufferedReader().use { it.readText() }) ?: return@withContext Result.Failed
            if (!info.isNewerThan(installedVersion(context))) {
                apkDir(context).deleteRecursively() // une ancienne mise à jour téléchargée n'a plus lieu d'être
                prefs(context).edit { remove("ready") }
                return@withContext Result.UpToDate
            }
            val apk = apkFile(context, info)
            if (!apk.exists() || sha256Hex(apk.inputStream()) != info.sha256) {
                apkDir(context).deleteRecursively()
                apkDir(context).mkdirs()
                val partial = File(apkDir(context), "partial")
                get(info.apkUrl).use { input -> partial.outputStream().use { input.copyTo(it) } }
                if (sha256Hex(partial.inputStream()) != info.sha256) {
                    partial.delete()
                    Log.w(TAG, "mise à jour : empreinte de l'APK incorrecte")
                    return@withContext Result.Failed
                }
                partial.renameTo(apk)
            }
            prefs(context).edit { putString("ready", infoJson(info)) }
            Result.Ready(info)
        } catch (e: Exception) {
            Log.w(TAG, "mise à jour : vérification impossible", e)
            Result.Failed
        }
    }

    /** Mise à jour téléchargée et toujours plus récente que la version installée, sinon null. */
    fun ready(context: Context): UpdateInfo? {
        val info = prefs(context).getString("ready", null)?.let(::parseUpdateInfo) ?: return null
        return info.takeIf { it.isNewerThan(installedVersion(context)) && apkFile(context, it).exists() }
    }

    fun notifyReady(context: Context, info: UpdateInfo) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.update_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setAction(ACTION_INSTALL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager.notify(
            NOTIFICATION_ID,
            android.app.Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.update_ready_title, info.versionName))
                .setContentText(info.notes(Locale.getDefault().language).lineSequence().firstOrNull().orEmpty())
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }

    /**
     * Installe la mise à jour prête. La première fois, Android demande d'autoriser TossIt à installer des applis :
     * on ouvre ce réglage, et l'utilisateur relance depuis la fenêtre de nouveautés.
     */
    fun install(activity: Activity, info: UpdateInfo) {
        if (!activity.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(activity, R.string.update_allow_install, Toast.LENGTH_LONG).show()
            activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${activity.packageName}".toUri()))
            return
        }
        activity.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        val installer = activity.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(activity.packageName)
            // Android 12+ : sans confirmation quand TossIt est l'installateur de sa propre version (dès la 2e mise à jour).
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            val apk = apkFile(activity, info)
            session.openWrite("tossit.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val done = PendingIntent.getBroadcast(
                activity, id, Intent(activity, InstallReceiver::class.java),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT, // le système y ajoute le résultat
            )
            session.commit(done.intentSender)
        }
    }

    private fun get(url: String) = (URL(url).openConnection() as HttpURLConnection).run {
        connectTimeout = 15_000
        readTimeout = 30_000
        useCaches = false
        if (responseCode != HttpURLConnection.HTTP_OK) error("HTTP $responseCode pour $url")
        inputStream
    }

    private fun apkDir(context: Context) = File(context.cacheDir, "updates")
    private fun apkFile(context: Context, info: UpdateInfo) = File(apkDir(context), "tossit-${info.versionCode}.apk")

    private fun infoJson(info: UpdateInfo) = org.json.JSONObject()
        .put("versionCode", info.versionCode).put("versionName", info.versionName)
        .put("apk", info.apkUrl).put("sha256", info.sha256)
        .put("notes", org.json.JSONObject().put("fr", info.notes("fr")).put("en", info.notes("en")))
        .toString()
}

/** Vérification périodique, lancée par Android. */
class UpdateJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = CoroutineScope(Dispatchers.IO).launch {
            val result = Updates.check(applicationContext)
            if (result is Updates.Result.Ready) Updates.notifyReady(applicationContext, result.info)
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true // réessayer plus tard
    }
}

/** Résultat de l'installation : Android peut demander une confirmation, qu'on affiche. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Unit // l'app redémarre sur la nouvelle version
            else -> {
                Log.w("TossIt", "mise à jour : échec ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                Toast.makeText(context, R.string.update_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
}
