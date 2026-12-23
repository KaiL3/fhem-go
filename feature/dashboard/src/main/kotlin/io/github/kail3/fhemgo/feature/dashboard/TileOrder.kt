package io.github.kail3.fhemgo.feature.dashboard

import io.github.kail3.fhemgo.core.model.DashboardTile
import io.github.kail3.fhemgo.core.model.DashboardTileId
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

/**
 * The index of [moved] among [all] tiles of the dashboard once the tiles on
 * screen are in the order [shown]. The screen shows only some kinds of tile;
 * the others keep their places.
 */
internal fun targetIndex(all: List<DashboardTileId>, shown: List<DashboardTileId>, moved: DashboardTileId): Int {
    val onScreen = shown.toSet()
    val next = shown.iterator()
    return all.map { if (it in onScreen && next.hasNext()) next.next() else it }.indexOf(moved)
}

/** The size the edit mode switches a device tile to: 1×1 becomes 2×1, everything else 1×1 (DSH-02). */
internal fun TileSize.toggled(): TileSize = if (this == TileSize.Small) TileSize.Wide else TileSize.Small
