package io.github.kail3.fhemgo.feature.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kail3.fhemgo.core.data.crash.CrashReport
import io.github.kail3.fhemgo.core.data.settings.ConnectionMode
import io.github.kail3.fhemgo.core.designsystem.component.SectionHeader
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Settings (docs/05-ui-ux.md, 5.3.8): instances, display options, connection
 * mode, export and import, crash reports and information about the app.
 * The app shows the dialogs of [onExport] and [onImport] ([ConfigTransferDialogs]).
 */
@Composable
fun SettingsScreen(
    onManageInstances: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val version = remember(context) { versionOf(context) }
    val showHidden by viewModel.showHiddenDevices.collectAsStateWithLifecycle()
    val appStyle by viewModel.appStyleControls.collectAsStateWithLifecycle()
    val dynamicColor by viewModel.dynamicColor.collectAsStateWithLifecycle()
    val axisPanels by viewModel.chartAxisPanels.collectAsStateWithLifecycle()
    val connectionMode by viewModel.connectionMode.collectAsStateWithLifecycle()
    val crashReports by viewModel.crashReports.collectAsStateWithLifecycle()
    var showCrashReports by rememberSaveable { mutableStateOf(false) }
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

        SectionHeader(stringResource(R.string.feature_settings_display))
        SwitchItem(
            title = stringResource(R.string.feature_settings_show_hidden),
            description = stringResource(R.string.feature_settings_show_hidden_description),
            checked = showHidden,
            onCheckedChange = viewModel::setShowHiddenDevices,
        )
        SwitchItem(
            title = stringResource(R.string.feature_settings_app_style),
            description = stringResource(R.string.feature_settings_app_style_description),
            checked = appStyle,
            onCheckedChange = viewModel::setAppStyleControls,
        )
        SwitchItem(
            title = stringResource(R.string.feature_settings_dynamic_color),
            description = stringResource(R.string.feature_settings_dynamic_color_description),
            checked = dynamicColor,
            onCheckedChange = viewModel::setDynamicColor,
        )
        SwitchItem(
            title = stringResource(R.string.feature_settings_axis_panels),
            description = stringResource(R.string.feature_settings_axis_panels_description),
            checked = axisPanels,
            onCheckedChange = viewModel::setChartAxisPanels,
        )

        SectionHeader(stringResource(R.string.feature_settings_connection))
        Column(Modifier.selectableGroup()) {
            for ((mode, title, description) in CONNECTION_MODES) {
                RadioItem(
                    title = stringResource(title),
                    description = stringResource(description),
                    selected = connectionMode == mode,
                    onClick = { viewModel.setConnectionMode(mode) },
                )
            }
        }

        SectionHeader(stringResource(R.string.feature_settings_transfer))
        ListItem(
            onClick = onExport,
            leadingContent = { Icon(FhemSymbols.Upload, contentDescription = null) },
            supportingContent = { Text(stringResource(R.string.feature_settings_export_description)) },
        ) { Text(stringResource(R.string.feature_settings_export)) }
        ListItem(
            onClick = onImport,
            leadingContent = { Icon(FhemSymbols.Download, contentDescription = null) },
            supportingContent = { Text(stringResource(R.string.feature_settings_import_description)) },
        ) { Text(stringResource(R.string.feature_settings_import)) }

        SectionHeader(stringResource(R.string.feature_settings_about))
        ListItem(
            leadingContent = { Icon(FhemSymbols.Info, contentDescription = null) },
            supportingContent = { Text(version) },
        ) { Text(stringResource(R.string.feature_settings_version)) }
        CrashReportsItem(crashReports, onClick = { showCrashReports = true })
        ListItem(
            leadingContent = { Icon(FhemSymbols.Lock, contentDescription = null) },
            supportingContent = { Text(stringResource(R.string.feature_settings_license_text)) },
        ) { Text(stringResource(R.string.feature_settings_license)) }
        ListItem(
            supportingContent = { Text(stringResource(R.string.feature_settings_disclaimer)) },
        ) { Text(stringResource(R.string.feature_settings_fhem)) }
    }

    if (showCrashReports && crashReports.isNotEmpty()) {
        val subject = stringResource(R.string.feature_settings_crash_reports_subject, context.applicationInfo.loadLabel(context.packageManager))
        CrashReportsDialog(
            reports = crashReports,
            onShare = { text -> shareText(context, subject, text) },
            onDelete = {
                viewModel.deleteCrashReports()
                showCrashReports = false
            },
            onDismiss = { showCrashReports = false },
        )
    }
}

/** Number and time of the kept crash reports; opens them if there are any. */
@Composable
private fun CrashReportsItem(reports: List<CrashReport>, onClick: () -> Unit) {
    val latest = reports.firstOrNull()
    val locale = LocalConfiguration.current.locales[0]
    val description = if (latest == null) {
        stringResource(R.string.feature_settings_crash_reports_none)
    } else {
        val time = remember(locale, latest.time) {
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(locale)
                .withZone(ZoneId.systemDefault())
                .format(latest.time)
        }
        pluralStringResource(R.plurals.feature_settings_crash_reports_count, reports.size, reports.size, time)
    }
    ListItem(
        modifier = Modifier.clickable(enabled = latest != null, onClick = onClick),
        leadingContent = { Icon(FhemSymbols.Warning, contentDescription = null) },
        trailingContent = latest?.let { { Icon(FhemSymbols.ChevronRight, contentDescription = null) } },
        supportingContent = { Text(description) },
    ) { Text(stringResource(R.string.feature_settings_crash_reports)) }
}

/** Shows the crash reports as text, so the user sees what they share (docs/04-security.md, 4.7). */
@Composable
private fun CrashReportsDialog(
    reports: List<CrashReport>,
    onShare: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val text = remember(reports) { reports.joinToString(REPORT_SEPARATOR) { it.text } }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(FhemSymbols.Warning, contentDescription = null) },
        title = { Text(stringResource(R.string.feature_settings_crash_reports)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.feature_settings_crash_reports_hint))
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = MaterialTheme.shapes.small) {
                    SelectionContainer {
                        Text(
                            text,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onShare(text) }) { Text(stringResource(R.string.feature_settings_crash_reports_share)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text(stringResource(R.string.feature_settings_crash_reports_delete)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_settings_crash_reports_close)) }
            }
        },
    )
}

/** Opens Android's share sheet; the user picks the app and the recipient. */
private fun shareText(context: Context, subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}

private const val REPORT_SEPARATOR = "\n\n----------\n\n"

private fun versionOf(context: Context): String =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

private val CONNECTION_MODES = listOf(
    Triple(ConnectionMode.Live, R.string.feature_settings_connection_live, R.string.feature_settings_connection_live_description),
    Triple(ConnectionMode.LiveOnUnmetered, R.string.feature_settings_connection_unmetered, R.string.feature_settings_connection_unmetered_description),
    Triple(ConnectionMode.Manual, R.string.feature_settings_connection_manual, R.string.feature_settings_connection_manual_description),
)

/** A list item with a radio button; the whole row selects it. */
@Composable
private fun RadioItem(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        leadingContent = { RadioButton(selected = selected, onClick = null) },
        supportingContent = { Text(description) },
    ) { Text(title) }
}

/** A list item with a switch; the whole row toggles it. */
@Composable
private fun SwitchItem(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        supportingContent = { Text(description) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    ) { Text(title) }
}
