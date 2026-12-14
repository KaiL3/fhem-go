package de.kail3.fhem.app.feature.dashboard

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.kail3.fhem.app.core.designsystem.component.PlaceholderScreen

/** Placeholder until the feature is implemented (see docs/07-roadmap.md). */
@Composable
fun DashboardScreen(modifier: Modifier = Modifier) {
    PlaceholderScreen(
        title = stringResource(R.string.feature_dashboard_title),
        description = stringResource(R.string.feature_dashboard_placeholder),
        modifier = modifier,
    )
}
