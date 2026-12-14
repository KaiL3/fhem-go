package de.kail3.fhem.app.feature.rooms

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.kail3.fhem.app.core.designsystem.component.PlaceholderScreen

/** Placeholder until the feature is implemented (see docs/07-roadmap.md). */
@Composable
fun RoomsScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = stringResource(R.string.feature_rooms_title),
        description = stringResource(R.string.feature_rooms_placeholder),
        modifier = modifier,
    )
}
