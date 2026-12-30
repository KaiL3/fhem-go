package io.github.kail3.fhemgo.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.kail3.fhemgo.core.data.transfer.ConfigTransfer
import io.github.kail3.fhemgo.core.designsystem.component.maskPasswordForAccessibility
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols

/**
 * Asks for the export password twice and whether the FHEM passwords go into
 * the file (docs/05-ui-ux.md, 5.3.8; docs/04-security.md, 4.5). The password
 * is never saved in the instance step.
 */
@Composable
internal fun ExportDialog(onExport: (password: CharArray, includePasswords: Boolean) -> Unit, onDismiss: () -> Unit) {
    val password = remember { TextFieldState() }
    val repeat = remember { TextFieldState() }
    var includePasswords by rememberSaveable { mutableStateOf(true) }
    var showPassword by remember { mutableStateOf(false) }
    ClearOnDispose(password, repeat)
    val longEnough = password.text.length >= ConfigTransfer.MIN_PASSWORD_LENGTH
    val differs = repeat.text.isNotEmpty() && repeat.text.toString() != password.text.toString()
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(FhemSymbols.Upload, contentDescription = null) },
        title = { Text(stringResource(R.string.feature_settings_export)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.feature_settings_export_hint))
                PasswordField(
                    state = password,
                    label = stringResource(R.string.feature_settings_export_password),
                    visible = showPassword,
                    onToggleVisible = { showPassword = !showPassword },
                    supportingText = count(
                        R.plurals.feature_settings_export_password_hint,
                        ConfigTransfer.MIN_PASSWORD_LENGTH,
                    ),
                    isError = false,
                    newPassword = true,
                )
                PasswordField(
                    state = repeat,
                    label = stringResource(R.string.feature_settings_export_repeat),
                    visible = showPassword,
                    onToggleVisible = { showPassword = !showPassword },
                    supportingText = if (differs) stringResource(R.string.feature_settings_export_differs) else null,
                    isError = differs,
                    newPassword = true,
                )
                SwitchRow(
                    title = stringResource(R.string.feature_settings_export_include_passwords),
                    description = stringResource(R.string.feature_settings_export_include_passwords_description),
                    checked = includePasswords,
                    onCheckedChange = { includePasswords = it },
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = longEnough && repeat.text.toString() == password.text.toString(),
                onClick = { onExport(password.text.toCharArray(), includePasswords) },
            ) { Text(stringResource(R.string.feature_settings_export_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_settings_transfer_cancel)) }
        },
    )
}

/** The import dialog, the progress and the result or error of an export or import. */
@Composable
internal fun TransferDialogs(
    step: TransferStep,
    onImport: (password: CharArray, applySettings: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    when (step) {
        TransferStep.Idle -> Unit
        is TransferStep.ImportPassword -> ImportDialog(step.wrongPassword, step.applySettings, onImport, onDismiss)
        TransferStep.Working -> WorkingDialog()
        is TransferStep.Exported -> ResultDialog(
            title = stringResource(R.string.feature_settings_export_done),
            lines = listOf(
                count(R.plurals.feature_settings_export_done_instances, step.instances),
                count(R.plurals.feature_settings_export_done_passwords, step.passwords),
                stringResource(R.string.feature_settings_export_done_keep_safe),
            ),
            onDismiss = onDismiss,
        )
        is TransferStep.Imported -> ResultDialog(
            title = stringResource(R.string.feature_settings_import_done),
            lines = listOfNotNull(
                count(R.plurals.feature_settings_import_done_added, step.imported),
                if (step.skipped > 0) count(R.plurals.feature_settings_import_done_skipped, step.skipped) else null,
                if (step.settingsApplied) stringResource(R.string.feature_settings_import_done_settings) else null,
                stringResource(R.string.feature_settings_import_done_delete),
            ),
            onDismiss = onDismiss,
        )
        is TransferStep.Failed -> ResultDialog(
            title = stringResource(
                if (step.problem == TransferProblem.WriteFailed) {
                    R.string.feature_settings_export_failed
                } else {
                    R.string.feature_settings_import_failed
                },
            ),
            lines = listOf(stringResource(step.problem.message)),
            onDismiss = onDismiss,
            warning = true,
        )
    }
}

/** Asks for the password of the chosen file and whether to take over its app settings. */
@Composable
private fun ImportDialog(
    wrongPassword: Boolean,
    initialApplySettings: Boolean,
    onImport: (password: CharArray, applySettings: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val password = remember { TextFieldState() }
    var applySettings by rememberSaveable { mutableStateOf(initialApplySettings) }
    val wrongPasswordText = stringResource(R.string.feature_settings_import_wrong_password)
    var showPassword by remember { mutableStateOf(false) }
    ClearOnDispose(password)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(FhemSymbols.Download, contentDescription = null) },
        title = { Text(stringResource(R.string.feature_settings_import)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.feature_settings_import_hint))
                PasswordField(
                    state = password,
                    label = stringResource(R.string.feature_settings_export_password),
                    visible = showPassword,
                    onToggleVisible = { showPassword = !showPassword },
                    supportingText = wrongPasswordText.takeIf { wrongPassword },
                    isError = wrongPassword,
                    newPassword = false,
                )
                SwitchRow(
                    title = stringResource(R.string.feature_settings_import_apply_settings),
                    description = stringResource(R.string.feature_settings_import_apply_settings_description),
                    checked = applySettings,
                    onCheckedChange = { applySettings = it },
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = password.text.isNotEmpty(),
                onClick = {
                    onImport(password.text.toCharArray(), applySettings)
                    password.clearText()
                },
            ) { Text(stringResource(R.string.feature_settings_import_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_settings_transfer_cancel)) }
        },
    )
}

/** Deriving the key takes a few seconds; the dialog cannot be closed meanwhile. */
@Composable
private fun WorkingDialog() {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        confirmButton = {},
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CircularProgressIndicator()
                Text(stringResource(R.string.feature_settings_transfer_working))
            }
        },
    )
}

@Composable
private fun ResultDialog(title: String, lines: List<String>, onDismiss: () -> Unit, warning: Boolean = false) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(if (warning) FhemSymbols.Warning else FhemSymbols.Check, contentDescription = null) },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                lines.forEach { Text(it) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_settings_transfer_ok)) }
        },
    )
}

@Composable
private fun PasswordField(
    state: TextFieldState,
    label: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    supportingText: String?,
    isError: Boolean,
    newPassword: Boolean,
) {
    OutlinedSecureTextField(
        state = state,
        label = { Text(label) },
        supportingText = supportingText?.let { { Text(it) } },
        isError = isError,
        textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        trailingIcon = {
            IconButton(onClick = onToggleVisible) {
                Icon(
                    if (visible) FhemSymbols.VisibilityOff else FhemSymbols.Visibility,
                    stringResource(
                        if (visible) {
                            R.string.feature_settings_transfer_hide_password
                        } else {
                            R.string.feature_settings_transfer_show_password
                        },
                    ),
                )
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentType = if (newPassword) ContentType.NewPassword else ContentType.Password }
            .maskPasswordForAccessibility(state, masked = !visible),
    )
}

/** A row with a switch; the whole row toggles it. */
@Composable
private fun SwitchRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Empties the password fields when the dialog closes, so their text does not linger. */
@Composable
private fun ClearOnDispose(vararg states: TextFieldState) {
    DisposableEffect(Unit) {
        onDispose { states.forEach { it.clearText() } }
    }
}

private fun CharSequence.toCharArray(): CharArray = CharArray(length) { this[it] }

@Composable
private fun count(plural: Int, count: Int): String = pluralStringResource(plural, count, count)

private val TransferProblem.message: Int
    get() = when (this) {
        TransferProblem.NotAnExport -> R.string.feature_settings_import_not_an_export
        TransferProblem.NewerVersion -> R.string.feature_settings_import_newer_version
        TransferProblem.TooLarge -> R.string.feature_settings_import_too_large
        TransferProblem.Damaged -> R.string.feature_settings_import_damaged
        TransferProblem.ReadFailed -> R.string.feature_settings_import_read_failed
        TransferProblem.WriteFailed -> R.string.feature_settings_export_write_failed
    }
