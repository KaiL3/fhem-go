package io.github.kail3.fhemgo.core.designsystem.device

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Colours of an active ("on") tile. Controls on it are drawn in the tile's
 * content colour instead of the primary colour: with some Dynamic Color
 * schemes (e.g. the monochrome one) the primary colour is almost the
 * container colour of an active tile and buttons would become unreadable.
 */
@Immutable
internal data class TileColors(val container: Color, val content: Color)

/** Null outside an active tile; controls then use the theme defaults. */
internal val LocalTileColors = compositionLocalOf<TileColors?> { null }

private const val DISABLED_ALPHA = 0.38f
private const val BORDER_ALPHA = 0.6f
private const val TRACK_ALPHA = 0.3f
private const val KEY_ALPHA = 0.12f

@Composable
internal fun outlinedButtonColors(): ButtonColors = LocalTileColors.current?.let { tile ->
    ButtonDefaults.outlinedButtonColors(
        contentColor = tile.content,
        disabledContentColor = tile.content.copy(alpha = DISABLED_ALPHA),
    )
} ?: ButtonDefaults.outlinedButtonColors()

@Composable
internal fun outlinedButtonBorder(enabled: Boolean): BorderStroke = LocalTileColors.current?.let { tile ->
    BorderStroke(1.dp, tile.content.copy(alpha = if (enabled) BORDER_ALPHA else DISABLED_ALPHA / 2))
} ?: ButtonDefaults.outlinedButtonBorder(enabled)

/** The button of the current state: inverted on an active tile, so it stands out. */
@Composable
internal fun selectedButtonColors(): ButtonColors = LocalTileColors.current?.let { tile ->
    ButtonDefaults.filledTonalButtonColors(
        containerColor = tile.content,
        contentColor = tile.container,
        disabledContainerColor = tile.content.copy(alpha = DISABLED_ALPHA / 3),
        disabledContentColor = tile.content.copy(alpha = DISABLED_ALPHA),
    )
} ?: ButtonDefaults.filledTonalButtonColors()

@Composable
internal fun tileSliderColors(): SliderColors = LocalTileColors.current?.let { tile ->
    SliderDefaults.colors(
        thumbColor = tile.content,
        activeTrackColor = tile.content,
        activeTickColor = tile.container,
        inactiveTrackColor = tile.content.copy(alpha = TRACK_ALPHA),
        inactiveTickColor = tile.content,
        disabledThumbColor = tile.content.copy(alpha = DISABLED_ALPHA),
        disabledActiveTrackColor = tile.content.copy(alpha = DISABLED_ALPHA),
        disabledInactiveTrackColor = tile.content.copy(alpha = DISABLED_ALPHA / 3),
    )
} ?: SliderDefaults.colors()

/** The same colours with invisible tick marks; the slider still snaps to its steps. */
internal fun SliderColors.withoutTicks(): SliderColors = copy(
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent,
    disabledActiveTickColor = Color.Transparent,
    disabledInactiveTickColor = Color.Transparent,
)

/** Icon keys: filled for the command of the current state, tonal otherwise; on an active tile in its colours. */
@Composable
internal fun iconKeyColors(selected: Boolean): IconButtonColors {
    val tile = LocalTileColors.current
    return when {
        tile == null && selected -> IconButtonDefaults.filledIconButtonColors()
        tile == null -> IconButtonDefaults.filledTonalIconButtonColors()
        selected -> IconButtonDefaults.filledIconButtonColors(
            containerColor = tile.content,
            contentColor = tile.container,
            disabledContainerColor = tile.content.copy(alpha = DISABLED_ALPHA / 3),
            disabledContentColor = tile.content.copy(alpha = DISABLED_ALPHA),
        )
        else -> IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = tile.content.copy(alpha = KEY_ALPHA),
            contentColor = tile.content,
            disabledContainerColor = tile.content.copy(alpha = KEY_ALPHA / 2),
            disabledContentColor = tile.content.copy(alpha = DISABLED_ALPHA),
        )
    }
}

/** On an active tile the track of a switch that is on takes the tile's content colour. */
@Composable
internal fun tileSwitchColors(): SwitchColors = LocalTileColors.current?.let { tile ->
    SwitchDefaults.colors(
        checkedThumbColor = tile.container,
        checkedTrackColor = tile.content,
        checkedBorderColor = Color.Transparent,
        checkedIconColor = tile.content,
        uncheckedThumbColor = tile.content.copy(alpha = BORDER_ALPHA),
        uncheckedTrackColor = Color.Transparent,
        uncheckedBorderColor = tile.content.copy(alpha = BORDER_ALPHA),
        uncheckedIconColor = tile.container,
        disabledCheckedThumbColor = tile.container,
        disabledCheckedTrackColor = tile.content.copy(alpha = DISABLED_ALPHA),
        disabledCheckedBorderColor = Color.Transparent,
        disabledCheckedIconColor = tile.content.copy(alpha = DISABLED_ALPHA),
        disabledUncheckedThumbColor = tile.content.copy(alpha = DISABLED_ALPHA),
        disabledUncheckedTrackColor = Color.Transparent,
        disabledUncheckedBorderColor = tile.content.copy(alpha = DISABLED_ALPHA / 2),
        disabledUncheckedIconColor = tile.container,
    )
} ?: SwitchDefaults.colors()

@Composable
internal fun segmentedColors(): SegmentedButtonColors = LocalTileColors.current?.let { tile ->
    SegmentedButtonDefaults.colors(
        activeContainerColor = tile.content,
        activeContentColor = tile.container,
        activeBorderColor = tile.content.copy(alpha = BORDER_ALPHA),
        inactiveContainerColor = Color.Transparent,
        inactiveContentColor = tile.content,
        inactiveBorderColor = tile.content.copy(alpha = BORDER_ALPHA),
        disabledActiveContainerColor = tile.content.copy(alpha = DISABLED_ALPHA / 3),
        disabledActiveContentColor = tile.content.copy(alpha = DISABLED_ALPHA),
        disabledActiveBorderColor = tile.content.copy(alpha = DISABLED_ALPHA / 2),
        disabledInactiveContainerColor = Color.Transparent,
        disabledInactiveContentColor = tile.content.copy(alpha = DISABLED_ALPHA),
        disabledInactiveBorderColor = tile.content.copy(alpha = DISABLED_ALPHA / 2),
    )
} ?: SegmentedButtonDefaults.colors()
