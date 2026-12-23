package io.github.kail3.fhemgo.feature.dashboard

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import io.github.kail3.fhemgo.core.designsystem.R as DesignR

/**
 * Asks for the name of a dashboard, for a new one or to rename one. [initial]
 * is selected, so that typing replaces it.
 */
@Composable
internal fun DashboardNameDialog(
    title: String,
    initial: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length)))
    }
    val name = dashboardName(text.text)
    val confirm = { if (name != null) onConfirm(name) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.text.length <= MAX_DASHBOARD_NAME_LENGTH) text = it },
                label = { Text(stringResource(R.string.feature_dashboard_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
            )
            LaunchedEffect(focus) { focus.requestFocus() }
        },
        confirmButton = {
            TextButton(onClick = { confirm() }, enabled = name != null) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(DesignR.string.designsystem_cancel)) }
        },
    )
}

/** Asks before a dashboard is deleted with its tiles; the devices in FHEM stay as they are. */
@Composable
internal fun DeleteDashboardDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_dashboard_delete_title)) },
        text = { Text(stringResource(R.string.feature_dashboard_delete_text, name)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.feature_dashboard_delete_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(DesignR.string.designsystem_cancel)) }
        },
    )
}

/** The name as entered, without spaces around it; null if nothing is left. */
internal fun dashboardName(input: String): String? = input.trim().takeIf { it.isNotEmpty() }

/** Enough for a name that still fits on a chip. */
internal const val MAX_DASHBOARD_NAME_LENGTH = 40
