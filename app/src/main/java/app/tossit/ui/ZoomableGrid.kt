package app.tossit.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

const val MIN_COLUMNS = 2
const val MAX_COLUMNS = 6

/**
 * Grille dont on change le nombre de colonnes en pinçant : écarter les doigts en retire une, les rapprocher
 * en ajoute une, bornée à [MIN_COLUMNS]..[MAX_COLUMNS]. Un seul doigt fait défiler normalement.
 */
@Composable
fun ZoomableGrid(
    columns: Int,
    onColumnsChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    minColumns: Int = MIN_COLUMNS,
    maxColumns: Int = MAX_COLUMNS,
    content: LazyGridScope.() -> Unit,
) {
    val latestColumns by rememberUpdatedState(columns)
    val latestOnChange by rememberUpdatedState(onColumnsChange)
    val latestMin by rememberUpdatedState(minColumns)
    val latestMax by rememberUpdatedState(maxColumns)
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = state,
        contentPadding = PaddingValues(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var zoom = 1f
                    do {
                        // Passe Initial : on prend le pincement avant que la grille ne le transforme en défilement.
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.count { it.pressed } >= 2) {
                            zoom *= event.calculateZoom()
                            val step = when {
                                zoom > 1.25f -> -1
                                zoom < 0.8f -> 1
                                else -> 0
                            }
                            if (step != 0) {
                                zoom = 1f
                                val next = (latestColumns + step).coerceIn(latestMin, latestMax)
                                if (next != latestColumns) latestOnChange(next)
                            }
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        content = content,
    )
}
