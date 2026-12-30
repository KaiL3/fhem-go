package io.github.kail3.fhemgo.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.zIndex
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import io.github.kail3.fhemgo.core.model.DashboardTile
import io.github.kail3.fhemgo.core.model.DashboardTileId
import io.github.kail3.fhemgo.core.model.TileSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Moving tiles in the edit mode (DSH-02): after a long press, the tile
 * follows the finger, and the others make room as soon as its centre is over
 * one of them. The grid scrolls when the tile is dragged beyond its edge.
 */
@Stable
internal class TileDragState(private val grid: LazyGridState, private val scope: CoroutineScope) {

    /** The tile under the finger; null while none is dragged. */
    var dragged: DashboardTileId? by mutableStateOf(null)
        private set

    /**
     * The order on screen while a tile is dragged and after it is dropped,
     * until the dashboard comes back in its new order; null otherwise.
     */
    var order: List<DashboardTileId>? by mutableStateOf(null)
        private set

    /** Where the dragged tile was in the grid when the drag began, and how far the finger moved since. */
    private var start by mutableStateOf(Offset.Zero)
    private var moved by mutableStateOf(Offset.Zero)

    /** How far the dragged tile is drawn from its place in the grid. */
    val offset: Offset
        get() = draggedInfo()?.let { start + moved - it.offset.toOffset() } ?: Offset.Zero

    fun start(id: DashboardTileId, tiles: List<DashboardTileId>) {
        val info = info(id) ?: return
        dragged = id
        order = tiles
        start = info.offset.toOffset()
        moved = Offset.Zero
    }

    fun drag(delta: Offset) {
        moved += delta
        val id = dragged ?: return
        val current = order ?: return
        val info = draggedInfo() ?: return
        val topLeft = info.offset.toOffset() + offset
        val centre = topLeft + Offset(info.size.width / 2f, info.size.height / 2f)
        val target = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key != id.value && it.contains(centre) }
        if (target != null) {
            val to = current.indexOfFirst { it.value == target.key }
            // The grid keeps its first visible tile in place; without this it would scroll along with the move.
            if (info.index == grid.firstVisibleItemIndex || target.index == grid.firstVisibleItemIndex) {
                grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
            }
            order = current.moved(current.indexOf(id), to)
            return
        }
        val beyond = when {
            delta.y > 0 -> (topLeft.y + info.size.height - grid.layoutInfo.viewportEndOffset).coerceAtLeast(0f)
            delta.y < 0 -> (topLeft.y - grid.layoutInfo.viewportStartOffset).coerceAtMost(0f)
            else -> 0f
        }
        if (beyond != 0f) scope.launch { grid.scrollBy(beyond) }
    }

    /** Drops the tile; returns it and the order it was dropped in, or null if none was dragged. */
    fun drop(): Pair<DashboardTileId, List<DashboardTileId>>? {
        val id = dragged ?: return null
        dragged = null
        return order?.let { id to it }
    }

    /** Forgets the order on screen once the dashboard has its new order, or after a cancelled drag. */
    fun settle() {
        if (dragged == null) order = null
    }

    fun cancel() {
        dragged = null
        order = null
    }

    private fun draggedInfo(): LazyGridItemInfo? = dragged?.let(::info)

    private fun info(id: DashboardTileId): LazyGridItemInfo? =
        grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id.value }

    private fun LazyGridItemInfo.contains(point: Offset): Boolean =
        point.x >= offset.x && point.x < offset.x + size.width &&
            point.y >= offset.y && point.y < offset.y + size.height
}

/** Where a tile is among the tiles on screen, for the TalkBack actions. */
internal data class TilePlace(val index: Int, val count: Int)

/**
 * A tile in the edit mode (docs/05-ui-ux.md, 5.3.3): framed, with buttons
 * below it to change its size, to remove it and, with [onEdit], to change
 * what it does. Its controls do not react; a long press picks it up to move
 * it. TalkBack offers the same as actions, moving as earlier and later.
 */
@Composable
internal fun LazyGridItemScope.EditableTile(
    tile: DashboardTile,
    label: String,
    place: TilePlace,
    drag: TileDragState,
    tiles: List<DashboardTileId>,
    onDrop: (DashboardTileId, List<DashboardTileId>) -> Unit,
    onMove: (Int) -> Unit,
    onResize: () -> Unit,
    onRemove: () -> Unit,
    onEdit: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val dragged = drag.dragged == tile.id
    val currentTiles by rememberUpdatedState(tiles)
    val currentDrop by rememberUpdatedState(onDrop)
    val shape = MaterialTheme.shapes.extraLarge
    val earlier = stringResource(R.string.feature_dashboard_move_earlier)
    val later = stringResource(R.string.feature_dashboard_move_later)
    val otherSize = tile.otherSize
    val resize = stringResource(
        when (otherSize) {
            TileSize.Small -> R.string.feature_dashboard_make_small
            TileSize.Wide -> R.string.feature_dashboard_make_wide
            TileSize.Large -> R.string.feature_dashboard_make_large
        },
    )
    val resizeIcon = when {
        otherSize == TileSize.Large -> FhemSymbols.ExpandMore
        tile.shownSize == TileSize.Large -> FhemSymbols.ExpandLess
        otherSize == TileSize.Wide -> FhemSymbols.Widen
        else -> FhemSymbols.Narrow
    }
    val edit = stringResource(R.string.feature_dashboard_edit_command)
    val remove = stringResource(R.string.feature_dashboard_remove)
    val size = stringResource(
        when (tile.shownSize) {
            TileSize.Small -> R.string.feature_dashboard_size_small
            TileSize.Wide -> R.string.feature_dashboard_size_wide
            TileSize.Large -> R.string.feature_dashboard_size_large
        },
    )
    val placement = if (dragged) {
        Modifier
            .zIndex(1f)
            .graphicsLayer {
                val offset = drag.offset
                translationX = offset.x
                translationY = offset.y
                shadowElevation = 8.dp.toPx()
                this.shape = shape
                scaleX = DRAGGED_SCALE
                scaleY = DRAGGED_SCALE
            }
    } else {
        Modifier.animateItem()
    }
    Box(
        placement
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
            .border(2.dp, MaterialTheme.colorScheme.primary, shape)
            .semantics {
                contentDescription = label
                stateDescription = size
                customActions = listOfNotNull(
                    action(earlier) { onMove(-1) }.takeIf { place.index > 0 },
                    action(later) { onMove(1) }.takeIf { place.index < place.count - 1 },
                    action(resize, onResize),
                    onEdit?.let { action(edit, it) },
                    action(remove, onRemove),
                )
            },
    ) {
        Column {
            Box(Modifier.clearAndSetSemantics {}) { content() }
            Spacer(Modifier.height(EDIT_BAR_HEIGHT))
        }
        // Lies on top of the tile, so that its controls get no touches, and picks it up on a long press.
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(tile.id, drag) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { drag.start(tile.id, currentTiles) },
                        onDrag = { change, delta ->
                            change.consume()
                            drag.drag(delta)
                        },
                        onDragEnd = { drag.drop()?.let { (id, order) -> currentDrop(id, order) } },
                        onDragCancel = { drag.cancel() },
                    )
                },
        )
        // Below the tile, so that the buttons hide nothing of it.
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(EDIT_BAR_HEIGHT)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EditButton(resizeIcon, resize, onResize)
            if (onEdit != null) EditButton(FhemSymbols.Edit, edit, onEdit)
            EditButton(FhemSymbols.Close, remove, onRemove)
        }
    }
}

private fun action(label: String, run: () -> Unit) = CustomAccessibilityAction(label) {
    run()
    true
}

@Composable
private fun EditButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
    }
}

/** The strip below a tile in the edit mode with its buttons. */
private val EDIT_BAR_HEIGHT = 48.dp

/** A picked-up tile grows a little, so that it looks lifted. */
private const val DRAGGED_SCALE = 1.03f
