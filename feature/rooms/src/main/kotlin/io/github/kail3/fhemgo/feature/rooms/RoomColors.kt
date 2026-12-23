package io.github.kail3.fhemgo.feature.rooms

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols

/** A colour offered for rooms (DEV-14), ARGB, with its name for screen readers. */
internal class RoomColor(val argb: Long, @param:StringRes val name: Int)

/** Fixed, like the instance colours: they stay the same with the system colours. */
internal val ROOM_COLORS = listOf(
    RoomColor(0xFF00897B, R.string.feature_rooms_color_teal),
    RoomColor(0xFF1E88E5, R.string.feature_rooms_color_blue),
    RoomColor(0xFF3949AB, R.string.feature_rooms_color_indigo),
    RoomColor(0xFF8E24AA, R.string.feature_rooms_color_purple),
    RoomColor(0xFFD81B60, R.string.feature_rooms_color_pink),
    RoomColor(0xFFE53935, R.string.feature_rooms_color_red),
    RoomColor(0xFFFB8C00, R.string.feature_rooms_color_orange),
    RoomColor(0xFFFFB300, R.string.feature_rooms_color_yellow),
    RoomColor(0xFF43A047, R.string.feature_rooms_color_green),
    RoomColor(0xFF6D4C41, R.string.feature_rooms_color_brown),
    RoomColor(0xFF546E7A, R.string.feature_rooms_color_grey),
)

/**
 * The card background for a room [color]: the colour mixed into the card
 * colour, so that the text keeps its contrast in light and dark themes.
 */
internal fun ColorScheme.roomContainer(color: Color): Color =
    lerp(surfaceContainerHighest, color, if (isDark()) 0.32f else 0.2f)

/** The icon colour on [roomContainer]: the room colour, a bit darker (light theme) or lighter (dark theme). */
internal fun ColorScheme.roomAccent(color: Color): Color =
    if (isDark()) lerp(color, Color.White, 0.3f) else lerp(color, Color.Black, 0.2f)

private fun ColorScheme.isDark(): Boolean = surface.luminance() < 0.5f

/** Picks the colour of [room]; a choice applies right away and closes the dialog. */
@Composable
internal fun RoomColorDialog(room: String, selected: Long?, onSelect: (Long?) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_rooms_color_title, room)) },
        text = {
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ROOM_COLORS.forEach { option ->
                        val isSelected = option.argb == selected
                        val label = stringResource(option.name)
                        Box(
                            Modifier
                                .size(40.dp)
                                .background(Color(option.argb), CircleShape)
                                .then(if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(option.argb) })
                                .semantics { contentDescription = label },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) Icon(FhemSymbols.Check, null, tint = Color.White)
                        }
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = selected == null, role = Role.RadioButton, onClick = { onSelect(null) })
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected == null, onClick = null)
                    Text(
                        stringResource(R.string.feature_rooms_color_none),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_rooms_color_cancel)) }
        },
    )
}
