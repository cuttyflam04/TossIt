package app.tossit.ui

import android.provider.MediaStore
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.tossit.R

enum class Tab(@StringRes val label: Int, val icon: ImageVector) {
    RANDOM(R.string.tab_random, TossItIcons.Shuffle),
    FAVORITES(R.string.tab_favorites, TossItIcons.Heart),
    SLIDESHOW(R.string.tab_slideshow, TossItIcons.Play),
    COLLAGE(R.string.tab_collage, TossItIcons.Collage),
}

/** Logotype : « Toss » à l'encre du thème, « It » à l'accent. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleLarge) {
    val accent = MaterialTheme.colorScheme.primary
    Text(
        buildAnnotatedString {
            append("Toss")
            withStyle(SpanStyle(color = accent)) { append("It") }
        },
        style = style.copy(fontWeight = FontWeight.Black, letterSpacing = (-0.02).em),
        modifier = modifier,
    )
}

/**
 * Mode immersif : un écran met cette valeur à true pour masquer l'en-tête, les onglets et les barres système.
 * Fournie par [AppScaffold] ; passer par [HideChrome] pour qu'elle revienne à false en quittant l'écran.
 */
val LocalChromeHidden = staticCompositionLocalOf<MutableState<Boolean>> { mutableStateOf(false) }

/** Publie l'état immersif d'un écran tant qu'il est affiché. */
@Composable
fun HideChrome(hidden: Boolean) {
    val chrome = LocalChromeHidden.current
    DisposableEffect(hidden) {
        chrome.value = hidden
        onDispose { chrome.value = false }
    }
}

@Composable
fun AppScaffold(onOpenSettings: () -> Unit, onTabClick: () -> Unit = {}, content: @Composable (Tab) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.RANDOM) }
    val context = LocalContext.current
    val chrome = remember { mutableStateOf(false) }
    val hidden = chrome.value

    val activity = LocalActivity.current
    val view = LocalView.current
    LaunchedEffect(hidden) {
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) } ?: return@LaunchedEffect
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hidden) controller.hide(WindowInsetsCompat.Type.systemBars()) else controller.show(WindowInsetsCompat.Type.systemBars())
    }

    Scaffold(
        contentWindowInsets = if (hidden) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
        topBar = { if (!hidden) TopBar(onOpenSettings) },
        bottomBar = {
            if (!hidden) {
                BottomBar(tab, onSelect = {
                    tab = it
                    onTabClick()
                })
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (!hidden && !MediaStore.canManageMedia(context)) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        stringResource(R.string.manage_media_banner),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
            CompositionLocalProvider(LocalChromeHidden provides chrome) { content(tab) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopBar(onOpenSettings: () -> Unit) {
    TopAppBar(
        title = { Wordmark() },
        actions = {
            IconButton(onClick = onOpenSettings) { Icon(TossItIcons.Settings, contentDescription = stringResource(R.string.settings)) }
        },
    )
}

@Composable
private fun BottomBar(tab: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar {
        Tab.entries.forEach {
            val soon = it == Tab.COLLAGE
            NavigationBarItem(
                selected = tab == it,
                onClick = { onSelect(it) },
                enabled = !soon,
                icon = {
                    if (soon) {
                        BadgedBox(badge = { Badge { Text(stringResource(R.string.soon)) } }) {
                            Icon(it.icon, contentDescription = stringResource(R.string.collage_soon_description))
                        }
                    } else {
                        Icon(if (it == Tab.FAVORITES && tab == it) TossItIcons.HeartFilled else it.icon, contentDescription = null)
                    }
                },
                label = { Text(stringResource(it.label)) },
            )
        }
    }
}
