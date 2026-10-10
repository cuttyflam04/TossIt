package app.tossit.media

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.tossit.R
import app.tossit.data.MediaItem
import app.tossit.data.MediaRepository
import app.tossit.ui.TossItIcons

/** Média ouvert depuis le widget, en grand par-dessus l'app ; Retour ou ✕ pour fermer. */
@Composable
fun MediaPeek(mediaId: Long, onClose: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { MediaRepository(context) }
    val latestOnClose by rememberUpdatedState(onClose)
    val item by produceState<MediaItem?>(null, mediaId) { value = repo.item(mediaId) }
    BackHandler(onBack = onClose)
    // Photo disparue entre-temps (supprimée, déplacée) : on referme simplement.
    LaunchedEffect(mediaId) { if (repo.item(mediaId) == null) latestOnClose() }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        item?.let { MediaView(it, soundOn = false, modifier = Modifier.fillMaxSize()) }
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
            Icon(TossItIcons.Close, contentDescription = stringResource(R.string.close), tint = Color.White)
        }
    }
}
