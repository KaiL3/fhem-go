package de.kail3.fhem.app.feature.settings

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.kail3.fhem.app.core.designsystem.component.SectionHeader
import de.kail3.fhem.app.core.designsystem.icon.FhemSymbols

/**
 * Settings (docs/05-ui-ux.md, 5.3.8). The first version has no options of its
 * own yet: instances and information about the app.
 */
@Composable
fun SettingsScreen(onManageInstances: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val version = remember(context) { versionOf(context) }
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        SectionHeader(stringResource(R.string.feature_settings_instances))
        ListItem(
            onClick = onManageInstances,
            leadingContent = { Icon(FhemSymbols.Edit, contentDescription = null) },
            trailingContent = { Icon(FhemSymbols.ChevronRight, contentDescription = null) },
            supportingContent = { Text(stringResource(R.string.feature_settings_instances_description)) },
        ) { Text(stringResource(R.string.feature_settings_manage_instances)) }

        SectionHeader(stringResource(R.string.feature_settings_about))
        ListItem(
            leadingContent = { Icon(FhemSymbols.Info, contentDescription = null) },
            supportingContent = { Text(version) },
        ) { Text(stringResource(R.string.feature_settings_version)) }
        ListItem(
            leadingContent = { Icon(FhemSymbols.Lock, contentDescription = null) },
            supportingContent = { Text(stringResource(R.string.feature_settings_license_text)) },
        ) { Text(stringResource(R.string.feature_settings_license)) }
        ListItem(
            supportingContent = { Text(stringResource(R.string.feature_settings_disclaimer)) },
        ) { Text(stringResource(R.string.feature_settings_fhem)) }
    }
}

private fun versionOf(context: Context): String =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
