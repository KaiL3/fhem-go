package io.github.kail3.fhemgo.feature.dashboard

import io.github.kail3.fhemgo.core.model.DashboardTile
import io.github.kail3.fhemgo.core.model.DashboardTileId
import io.github.kail3.fhemgo.core.model.TileContent
import io.github.kail3.fhemgo.core.model.TileSize

/** This list with the element at [from] moved to [to]; unchanged if either is out of range. */
internal fun <T> List<T>.moved(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/**
 * [tiles] in [order], the order on screen while a tile is dragged or until
 * its new place is stored. Tiles the order does not know come at the end;
 * tiles that are gone are left out. Without an order, [tiles] as they are.
 */
internal fun arranged(tiles: List<DashboardTile>, order: List<DashboardTileId>?): List<DashboardTile> {
    if (order == null) return tiles
    val byId = tiles.associateBy { it.id }
    val ordered = order.toSet()
    return order.mapNotNull { byId[it] } + tiles.filter { it.id !in ordered }
}

/** The sizes a tile can have, smallest first (DSH-02): a chart needs the width, all others need no second row. */
internal val TileContent.sizes: List<TileSize>
    get() = if (this is TileContent.Chart) CHART_SIZES else COMPACT_SIZES

/** The size on screen: the stored one, or the smallest if the content does not have it. */
internal val DashboardTile.shownSize: TileSize
    get() = size.takeIf { it in content.sizes } ?: content.sizes.first()

/** The size the edit mode switches the tile to: the other one of its two sizes. */
internal val DashboardTile.otherSize: TileSize
    get() = content.sizes.first { it != shownSize }

private val COMPACT_SIZES = listOf(TileSize.Small, TileSize.Wide)
private val CHART_SIZES = listOf(TileSize.Wide, TileSize.Large)
