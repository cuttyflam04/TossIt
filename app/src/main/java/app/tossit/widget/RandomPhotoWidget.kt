package app.tossit.widget

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import app.tossit.MainActivity
import app.tossit.R
import app.tossit.data.MediaItem
import app.tossit.data.MediaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Widget « au hasard » : n'importe quelle photo du téléphone. */
class RandomPhotoWidget : PhotoWidget() {
    override suspend fun candidates(repo: MediaRepository) = repo.photos()
}

/** Widget « favoris » : une photo parmi les favoris. */
class FavoritePhotoWidget : PhotoWidget() {
    override suspend fun candidates(repo: MediaRepository) = repo.favorites().filter { !it.isVideo }
}

/**
 * Widget photo, sans bibliothèque (AppWidgetProvider + RemoteViews).
 * - Une photo tirée au hasard parmi [candidates], renouvelée toutes les heures (updatePeriodMillis) et à la flèche.
 * - Voilée (floutée) par défaut ; l'œil la dévoile, et le voile revient seul après [REVEAL_MS].
 * - Toucher la photo l'ouvre dans TossIt (onglet Random, plein écran).
 * La photo affichée par chaque widget est gardée dans des SharedPreferences, pour la dévoiler sans en changer.
 */
abstract class PhotoWidget : AppWidgetProvider() {

    abstract suspend fun candidates(repo: MediaRepository): List<MediaItem>

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        background { ids.forEach { show(context, it, pickNew = true, revealed = false) } }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        when (intent.action) {
            ACTION_NEXT -> background { show(context, id, pickNew = true, revealed = false) }
            ACTION_VEIL -> background {
                val prefs = prefs(context)
                if (prefs.getBoolean("revealed_$id", false)) {
                    show(context, id, pickNew = false, revealed = false)
                } else {
                    val token = prefs.getInt("reveal_$id", 0) + 1 // un nouveau dévoilement annule l'ancien minuteur
                    prefs.edit { putInt("reveal_$id", token) }
                    show(context, id, pickNew = false, revealed = true)
                    // ponytail: le minuteur vit dans ce récepteur (goAsync, ~60 s permis) ; AlarmManager si ça ne suffit plus.
                    delay(REVEAL_MS)
                    if (prefs.getInt("reveal_$id", 0) == token && prefs.getBoolean("revealed_$id", false)) {
                        show(context, id, pickNew = false, revealed = false)
                    }
                }
            }
        }
    }

    /** Lecture de MediaStore et décodage hors du fil principal ; le récepteur reste vivant jusqu'à la fin. */
    private fun background(block: suspend () -> Unit) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                block()
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun show(context: Context, id: Int, pickNew: Boolean, revealed: Boolean) {
        val prefs = prefs(context)
        val repo = MediaRepository(context)
        val canRead = context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
        val previous = prefs.getLong("media_$id", -1L).takeIf { it >= 0 && !pickNew }?.let { repo.item(it) }
        val item = previous ?: if (canRead) candidates(repo).randomOrNull() else null
        prefs.edit {
            putLong("media_$id", item?.id ?: -1L)
            putBoolean("revealed_$id", revealed)
        }
        val bitmap = item?.let { repo.widgetBitmap(it, WIDGET_SIZE_PX) }
        AppWidgetManager.getInstance(context).updateAppWidget(id, views(context, id, item, bitmap, revealed))
    }

    private fun views(context: Context, id: Int, item: MediaItem?, bitmap: Bitmap?, revealed: Boolean): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_random_photo)
        views.setOnClickPendingIntent(R.id.widget_next, action(context, id, ACTION_NEXT))
        views.setOnClickPendingIntent(R.id.widget_veil, action(context, id, ACTION_VEIL))
        if (item == null || bitmap == null) {
            views.setViewVisibility(R.id.widget_photo, View.GONE)
            views.setViewVisibility(R.id.widget_veil, View.GONE)
            views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
            return views
        }
        views.setViewVisibility(R.id.widget_photo, View.VISIBLE)
        views.setViewVisibility(R.id.widget_veil, View.VISIBLE)
        views.setViewVisibility(R.id.widget_empty, View.GONE)
        views.setImageViewBitmap(R.id.widget_photo, if (revealed) bitmap else veiled(bitmap))
        views.setImageViewResource(R.id.widget_veil, if (revealed) R.drawable.widget_veil_hide else R.drawable.widget_veil_show)
        views.setContentDescription(R.id.widget_veil, context.getString(if (revealed) R.string.widget_hide else R.string.widget_show))
        views.setOnClickPendingIntent(
            R.id.widget_photo,
            PendingIntent.getActivity(
                context, id,
                Intent(context, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_MEDIA_ID, item.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        return views
    }

    private fun action(context: Context, id: Int, action: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        id * 2 + if (action == ACTION_NEXT) 0 else 1, // un PendingIntent distinct par widget et par bouton
        Intent(context, javaClass).setAction(action).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Flou par réduction puis agrandissement lissé : assez pour masquer, sans bibliothèque. */
    private fun veiled(bitmap: Bitmap): Bitmap {
        val tiny = Bitmap.createScaledBitmap(bitmap, maxOf(1, bitmap.width / 32), maxOf(1, bitmap.height / 32), true)
        return Bitmap.createScaledBitmap(tiny, bitmap.width, bitmap.height, true)
    }

    private fun prefs(context: Context) = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    override fun onDeleted(context: Context, ids: IntArray) {
        prefs(context).edit { ids.forEach { remove("media_$it"); remove("revealed_$it"); remove("reveal_$it") } }
    }

    private companion object {
        const val ACTION_NEXT = "app.tossit.widget.NEXT"
        const val ACTION_VEIL = "app.tossit.widget.VEIL"
        const val REVEAL_MS = 10_000L
        const val WIDGET_SIZE_PX = 600 // les widgets ont une limite de mémoire : une image réduite suffit
    }
}
