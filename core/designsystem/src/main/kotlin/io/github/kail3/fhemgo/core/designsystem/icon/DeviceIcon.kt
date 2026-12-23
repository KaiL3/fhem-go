package io.github.kail3.fhemgo.core.designsystem.icon

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.model.FhemIconImage
import kotlin.math.max
import kotlin.math.min

/** Loads FHEM icons by name; provided by the app, returns null by default. */
val LocalFhemIconLoader = compositionLocalOf<suspend (String) -> FhemIconImage?> { { null } }

/**
 * A FHEM icon ([name]) in the rule's [colorName], or [fallback] while it
 * loads or if the instance has no such icon.
 *
 * Dark parts of the icon take the tint, light parts the [background], so
 * FHEM's black-on-white icons work in light and dark themes.
 */
@Composable
fun DeviceIcon(
    name: String?,
    colorName: String?,
    fallback: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    background: Color = MaterialTheme.colorScheme.surface,
) {
    val loader = LocalFhemIconLoader.current
    val image by produceState<FhemIconImage?>(null, name) {
        value = name?.let { runCatching { loader(it) }.getOrNull() }
    }
    val color = fhemColor(colorName, background) ?: tint
    when (val loaded = image) {
        is FhemIconImage.Vector -> {
            val vector = remember(loaded, color, background) { loaded.toImageVector(color, background) }
            Image(vector, contentDescription, modifier)
        }
        is FhemIconImage.Raster -> {
            val bitmap = remember(loaded) {
                BitmapFactory.decodeByteArray(loaded.bytes, 0, loaded.bytes.size)?.asImageBitmap()
            }
            if (bitmap != null) Image(bitmap, contentDescription, modifier) else Icon(fallback, contentDescription, modifier, color)
        }
        null -> Icon(fallback, contentDescription, modifier, color)
    }
}

private fun FhemIconImage.Vector.toImageVector(tint: Color, background: Color): ImageVector {
    val size = 24f
    val scale = min(size / viewportWidth, size / viewportHeight)
    val builder = ImageVector.Builder(
        defaultWidth = (viewportWidth * scale).dp,
        defaultHeight = (viewportHeight * scale).dp,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
    )
    for (path in paths) {
        val nodes = runCatching { PathParser().parsePathString(path.pathData).toNodes() }.getOrNull() ?: continue
        builder.addPath(
            pathData = nodes,
            pathFillType = if (path.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
            fill = path.fill?.let { SolidColor(mapColor(it, tint, background)) },
            stroke = path.stroke?.let { SolidColor(mapColor(it, tint, background)) },
            strokeLineWidth = path.strokeWidth,
        )
    }
    return builder.build()
}

/** Icon colours: dark ones become the tint, light ones the background, others stay. */
private fun mapColor(argb: Int, tint: Color, background: Color): Color {
    val color = Color(argb)
    val luminance = color.luminance()
    val saturation = color.saturation()
    return when {
        saturation < 0.2f && luminance < 0.35f -> tint
        saturation < 0.2f && luminance > 0.8f -> background
        else -> color
    }
}

private fun Color.saturation(): Float {
    val maxChannel = max(red, max(green, blue))
    val minChannel = min(red, min(green, blue))
    return if (maxChannel == 0f) 0f else (maxChannel - minChannel) / maxChannel
}

/**
 * Colour of a `devStateIcon` rule (`@red`, `@darkorange`, hex without `#`).
 * A colour that would vanish on [background] is replaced by null, so the
 * normal tint applies; the state is shown as text anyway.
 */
fun fhemColor(name: String?, background: Color): Color? {
    if (name.isNullOrBlank()) return null
    val value = name.trim().lowercase().removePrefix("#")
    val color = CSS_COLORS[value] ?: value.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
        ?: return null
    val contrast = (max(color.luminance(), background.luminance()) + 0.05f) / (min(color.luminance(), background.luminance()) + 0.05f)
    return if (contrast < 1.6f) null else color
}

private val CSS_COLORS = mapOf(
    "black" to Color(0xFF000000), "white" to Color(0xFFFFFFFF), "red" to Color(0xFFE53935),
    "darkred" to Color(0xFFB71C1C), "green" to Color(0xFF2E7D32), "darkgreen" to Color(0xFF1B5E20),
    "lime" to Color(0xFF7CB342), "lightgreen" to Color(0xFF9CCC65), "blue" to Color(0xFF1E88E5),
    "darkblue" to Color(0xFF1565C0), "lightblue" to Color(0xFF4FC3F7), "yellow" to Color(0xFFFDD835),
    "gold" to Color(0xFFFFC107), "orange" to Color(0xFFFB8C00), "darkorange" to Color(0xFFF57C00),
    "pink" to Color(0xFFEC407A), "purple" to Color(0xFF8E24AA), "violet" to Color(0xFFAB47BC),
    "magenta" to Color(0xFFD81B60), "cyan" to Color(0xFF00ACC1), "turquoise" to Color(0xFF26A69A),
    "brown" to Color(0xFF6D4C41), "gray" to Color(0xFF9E9E9E), "grey" to Color(0xFF9E9E9E),
    "darkgray" to Color(0xFF757575), "darkgrey" to Color(0xFF757575), "lightgray" to Color(0xFFBDBDBD),
    "lightgrey" to Color(0xFFBDBDBD), "silver" to Color(0xFFBDBDBD),
)
