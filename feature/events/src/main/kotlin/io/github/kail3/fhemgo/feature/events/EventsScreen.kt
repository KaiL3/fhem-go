package io.github.kail3.fhemgo.feature.events

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.kail3.fhemgo.core.designsystem.component.PlaceholderScreen

/** Placeholder until the feature is implemented (see docs/07-roadmap.md). */
@Composable
fun EventsScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = stringResource(R.string.feature_events_title),
        description = stringResource(R.string.feature_events_placeholder),
        modifier = modifier,
    )
}
