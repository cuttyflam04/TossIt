package app.tossit.widget

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.View
import android.widget.RemoteViews
import app.tossit.MainActivity
import app.tossit.R
import app.tossit.data.MediaRepository
import app.tossit.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Widget « photo au hasard » : une photo des favoris (à défaut, des dossiers sélectionnés dans Random),
 * renouvelée toutes les heures (updatePeriodMillis) et au toucher de la flèche. Toucher la photo l'ouvre dans TossIt.
 * Sans bibliothèque : AppWidgetProvider + RemoteViews.
 */
class RandomPhotoWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context, ids)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_NEXT) {
            refresh(context, AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, RandomPhotoWidget::class.java)))
        }
    }

    private fun refresh(context: Context, ids: IntArray) {
        if (ids.isEmpty()) return
        val pending = goAsync() // la lecture de MediaStore et le décodage se font hors du fil principal
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AppWidgetManager.getInstance(context).updateAppWidget(ids, build(context))
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun build(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_random_photo)
        views.setOnClickPendingIntent(
            R.id.widget_next,
            PendingIntent.getBroadcast(
                context, 0,
                Intent(context, RandomPhotoWidget::class.java).setAction(ACTION_NEXT),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        val item = if (context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED) {
            val repo = MediaRepository(context)
            repo.favorites().filter { !it.isVideo }
                .ifEmpty { repo.media(SettingsStore(context).selectedFolders.first(), videos = false) }
                .randomOrNull()
        } else {
            null
        }
        val bitmap = item?.let { MediaRepository(context).widgetBitmap(it, WIDGET_SIZE_PX) }
        if (item == null || bitmap == null) {
            views.setViewVisibility(R.id.widget_photo, View.GONE)
            views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
            return views
        }
        views.setViewVisibility(R.id.widget_photo, View.VISIBLE)
        views.setViewVisibility(R.id.widget_empty, View.GONE)
        views.setImageViewBitmap(R.id.widget_photo, bitmap)
        views.setOnClickPendingIntent(
            R.id.widget_photo,
            PendingIntent.getActivity(
                context, 1,
                Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_MEDIA_ID, item.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        return views
    }

    private companion object {
        const val ACTION_NEXT = "app.tossit.widget.NEXT"
        const val WIDGET_SIZE_PX = 600 // les widgets ont une limite de mémoire : une image réduite suffit
    }
}
