package app.tossit.data

import android.app.Activity
import android.app.PendingIntent
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Exécute une requête MediaStore protégée ; true si acceptée. */
typealias RequestRunner = suspend (PendingIntent) -> Boolean

/**
 * Lance les requêtes protégées de MediaStore (corbeille, favori, écriture), une à la fois.
 * Avec MANAGE_MEDIA elles aboutissent sans fenêtre ; sinon Android demande confirmation.
 * À créer dans chaque onCreate, avant setContent.
 *
 * L'attente vit au niveau du processus, pas de l'activité : si l'écran est recréé (rotation, thème, langue)
 * pendant que la fenêtre de confirmation est ouverte, Android redonne le résultat à la nouvelle activité,
 * qui complète la même attente. Sinon le ViewModel attendrait pour toujours en gardant son verrou.
 */
class MediaRequestLauncher(activity: ComponentActivity) {
    private val launcher = activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        pending?.complete(it.resultCode == Activity.RESULT_OK)
    }

    /** true si Android a accepté la requête. */
    suspend fun run(pi: PendingIntent): Boolean = mutex.withLock {
        val result = CompletableDeferred<Boolean>()
        pending = result
        launcher.launch(IntentSenderRequest.Builder(pi).build())
        result.await().also { pending = null }
    }

    private companion object {
        val mutex = Mutex()
        @Volatile var pending: CompletableDeferred<Boolean>? = null
    }
}
