package io.github.kail3.fhemgo.core.model

/** Stable identifier of a dashboard (UUID string). */
@JvmInline
value class DashboardId(val value: String)

/** Stable identifier of a tile on a dashboard (UUID string). */
@JvmInline
value class DashboardTileId(val value: String)

/**
 * A favourite dashboard of an instance (DSH-01): a page of tiles that the
 * user puts together in the app. It is stored only in the app; FHEM knows
 * nothing about it (docs/03-architecture.md, ADR-5).
 */
data class Dashboard(
    val id: DashboardId,
    val name: String,
    /** The start page of the instance (DSH-03); at most one dashboard per instance is. */
    val isStart: Boolean,
    /** In the user's order. */
    val tiles: List<DashboardTile>,
)

data class DashboardTile(
    val id: DashboardTileId,
    val content: TileContent,
    val size: TileSize,
)

/** What a tile shows (DSH-01). */
sealed interface TileContent {

    /** A device with its FHEMWEB presentation. */
    data class Device(val name: String) : TileContent

    /** A single reading of a device, shown large. */
    data class Reading(val device: String, val reading: String) : TileContent

    /** A plot, i.e. an SVG device of FHEM. */
    data class Chart(val plot: String) : TileContent

    /** A command the user defined, e.g. a scene; [label] can be empty, [confirm] asks before it is sent. */
    data class Command(val label: String, val command: String, val confirm: Boolean) : TileContent {
        /** What the tile shows: its name, without one the command. */
        val title: String get() = label.ifEmpty { command }
    }
}

/** Size of a tile in grid units (DSH-02); a phone shows two columns. */
enum class TileSize(val columns: Int, val rows: Int) {
    Small(1, 1),
    Wide(2, 1),
    Large(2, 2),
    ;

    companion object {
        /** The size with these units; [Small] for a combination this version does not know. */
        fun of(columns: Int, rows: Int): TileSize =
            entries.firstOrNull { it.columns == columns && it.rows == rows } ?: Small
    }
}
