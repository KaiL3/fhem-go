package io.github.kail3.fhemgo.core.designsystem.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.model.TileType

/**
 * Line icons drawn for this app on a 24 × 24 grid with a 2 dp round stroke.
 * They are tinted like any other icon (the stroke colour is replaced).
 */
object FhemSymbols {
    val Add = symbol("add", "M12 5v14", "M5 12h14")
    val Remove = symbol("remove", "M5 12h14")
    val Close = symbol("close", "M6 6l12 12", "M18 6L6 18")
    val Check = symbol("check", "M5 12.5l4.5 4.5L19 7")
    val ChevronRight = symbol("chevron_right", "M9 6l6 6-6 6")
    val ExpandMore = symbol("expand_more", "M6 9l6 6 6-6")
    val ExpandLess = symbol("expand_less", "M6 15l6-6 6 6")
    val MoreVert = symbol("more_vert", "M12 5h0.01", "M12 12h0.01", "M12 19h0.01", strokeWidth = 3f)
    val Edit = symbol("edit", "M4 20h4L19 9l-4-4L4 16v4z", "M13.5 6.5l4 4")
    val Delete = symbol("delete", "M5 7h14", "M10 4h4", "M7 7l1 13h8l1-13", "M10 11v5", "M14 11v5")
    val Visibility = symbol(
        "visibility",
        "M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z",
        "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z",
    )
    val VisibilityOff = symbol(
        "visibility_off",
        "M2 12s3.6-7 10-7c2 0 3.7 0.7 5.1 1.6",
        "M22 12s-3.6 7-10 7c-2 0-3.7-0.7-5.1-1.6",
        "M3 3l18 18",
    )
    val Lightbulb = symbol(
        "lightbulb",
        "M9 18h6",
        "M10 21h4",
        "M12 3a6 6 0 0 0-3.8 10.6c0.5 0.5 0.8 1.2 0.8 1.9V16h6v-0.5c0-0.7 0.3-1.4 0.8-1.9A6 6 0 0 0 12 3z",
    )
    val Power = symbol("power", "M12 3v8", "M6.3 6.8a8 8 0 1 0 11.4 0")
    val Shutter = symbol("shutter", "M4 4h16", "M5 4v16", "M19 4v16", "M5 8h14", "M5 12h14", "M5 16h14")
    val Thermostat = symbol(
        "thermostat",
        "M10 14V5a2 2 0 0 1 4 0v9a4 4 0 1 1-4 0z",
        "M12 9v8",
    )
    val Sensor = symbol("sensor", "M4 17a8 8 0 1 1 16 0", "M12 17l4-5", "M12 17h0.01")
    val Door = symbol("door", "M6 21V4a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v17", "M3 21h18", "M14.5 12h0.01")
    val Play = symbol("play", "M8 5l11 7-11 7z")
    val Device = symbol("device", "M5 5h14v14H5z", "M9 9h6v6H9z")
    val Refresh = symbol("refresh", "M20 12a8 8 0 1 1-2.4-5.7", "M20 4v5h-5")
    val Offline = symbol("offline", "M5 12.5a10 10 0 0 1 9.5-2.8", "M8.5 16a5 5 0 0 1 5-1.2", "M12 19.5h0.01", "M3 3l18 18")
    val Warning = symbol("warning", "M12 3L2 20h20z", "M12 10v4", "M12 17h0.01")
    val Lock = symbol("lock", "M6 11h12v10H6z", "M8 11V7a4 4 0 0 1 8 0v4")
    val ArrowUp = symbol("arrow_up", "M12 19V5", "M6 11l6-6 6 6")
    val ArrowDown = symbol("arrow_down", "M12 5v14", "M6 13l6 6 6-6")
    val Stop = symbol("stop", "M7 7h10v10H7z")
    val Info = symbol("info", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M12 11v6", "M12 7.5h0.01")
    val Send = symbol("send", "M4 12l16-8-6 16-3-7z", "M11 13l9-9")
    val Clock = symbol("clock", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M12 7v5l3 2")
    val Chart = symbol("chart", "M4 4v16h16", "M7 15l4-5 3 3 5-6")
    val Room = symbol("room", "M4 21V10l8-6 8 6v11", "M9 21v-6h6v6")
    val Building = symbol("building", "M5 21V4h10v17", "M15 9h4v12", "M3 21h18", "M8.5 8h3", "M8.5 12h3", "M8.5 16h3")
    val Sun = symbol(
        "sun",
        "M12 7.5a4.5 4.5 0 1 0 0 9a4.5 4.5 0 1 0 0-9z",
        "M12 2v2", "M12 20v2", "M2 12h2", "M20 12h2",
        "M4.9 4.9l1.4 1.4", "M17.7 17.7l1.4 1.4", "M4.9 19.1l1.4-1.4", "M17.7 6.3l1.4-1.4",
    )
    val Tree = symbol("tree", "M12 3l5.5 7h-11z", "M12 8l6.5 9h-13z", "M12 17v4")

    /** Four tiles: arranges the tiles of a dashboard (DSH-02). */
    val Tiles = symbol(
        "tiles",
        "M4 4h6.5v6.5H4z", "M13.5 4H20v6.5h-6.5z", "M4 13.5h6.5V20H4z", "M13.5 13.5H20V20h-6.5z",
    )

    /** Arrows apart: makes a tile wider. */
    val Widen = symbol("widen", "M4 12h16", "M8 8l-4 4 4 4", "M16 8l4 4-4 4")

    /** Arrows together: makes a tile narrower. */
    val Narrow = symbol("narrow", "M3 12h6", "M15 12h6", "M6 9l3 3-3 3", "M18 9l-3 3 3 3")
    val ArrowLeft = symbol("arrow_left", "M19 12H5", "M11 6l-6 6 6 6")

    /** An arrow out of a tray: exports the configuration (INS-08). */
    val Upload = symbol("upload", "M12 15V4", "M7 9l5-5 5 5", "M4 15v4a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-4")

    /** An arrow into a tray: imports a configuration (INS-08). */
    val Download = symbol("download", "M12 4v11", "M7 10l5 5 5-5", "M4 15v4a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-4")
    val ArrowRight = symbol("arrow_right", "M5 12h14", "M13 6l6 6-6 6")

    /** Three tiles and a plus: adds a device to a dashboard (DSH-04). */
    val DashboardAdd = symbol(
        "dashboard_add",
        "M4 4h6.5v6.5H4z", "M13.5 4H20v6.5h-6.5z", "M4 13.5h6.5V20H4z", "M16.75 13.5v6.5", "M13.5 16.75H20",
    )

    /** The symbol shown for a device whose FHEM icon is unknown or cannot be loaded. */
    fun forTile(type: TileType): ImageVector = when (type) {
        TileType.Switch -> Power
        TileType.Dimmer -> Lightbulb
        TileType.Shutter -> Shutter
        TileType.Thermostat -> Thermostat
        TileType.Contact -> Door
        TileType.Sensor -> Sensor
        TileType.Scene -> Play
        TileType.Generic -> Device
    }

    private fun symbol(name: String, vararg paths: String, strokeWidth: Float = 2f): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        )
        for (path in paths) {
            builder.addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }
}
