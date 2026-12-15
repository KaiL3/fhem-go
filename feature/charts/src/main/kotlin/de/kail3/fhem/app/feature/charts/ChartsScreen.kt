package de.kail3.fhem.app.feature.charts

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.kail3.fhem.app.core.designsystem.component.PlaceholderScreen

/** Placeholder until the feature is implemented (see docs/07-roadmap.md). */
@Composable
fun ChartsScreen(onOpenChart: (String) -> Unit, modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = stringResource(R.string.feature_charts_title),
        description = stringResource(R.string.feature_charts_placeholder),
        modifier = modifier,
    )
}

/** Placeholder for a single plot. */
@Composable
fun ChartScreen(name: String, modifier: Modifier = Modifier) {
    PlaceholderScreen(title = name, description = stringResource(R.string.feature_charts_placeholder), modifier = modifier)
}
