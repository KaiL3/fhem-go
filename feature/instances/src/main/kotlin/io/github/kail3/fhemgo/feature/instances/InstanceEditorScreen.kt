package io.github.kail3.fhemgo.feature.instances

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kail3.fhemgo.core.data.session.ConnectionProblem
import io.github.kail3.fhemgo.core.data.session.ConnectionTestResult
import io.github.kail3.fhemgo.core.demo.DemoFhem
import io.github.kail3.fhemgo.core.designsystem.component.maskPasswordForAccessibility
import io.github.kail3.fhemgo.core.designsystem.icon.FhemSymbols
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Creates or edits an instance (INS-01, INS-02, SEC-04): address, login,
 * colour; the connection test shows the step that failed and why.
 *
 * The password lives only in this screen's state until it is saved; it is
 * not part of any saved state that survives the process.
 */
@Composable
fun InstanceEditorScreen(
    instanceId: String?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: InstancesViewModel = hiltViewModel(),
) {
    var draft by rememberSaveable(instanceId) { mutableStateOf<InstanceDraftState?>(null) }
    // Not saveable on purpose: the password must not end up in the saved instance state.
    val password = remember { TextFieldState() }
    var passwordChanged by remember { mutableStateOf(false) }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var testing by rememberSaveable { mutableStateOf(false) }
    var result by remember { mutableStateOf<ConnectionTestResult?>(null) }
    var certificateProblem by remember { mutableStateOf<ConnectionProblem?>(null) }
    var httpAccepted by rememberSaveable { mutableStateOf(false) }
    var saving by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val localNetworkBlocked by viewModel.localNetworkBlocked.collectAsStateWithLifecycle()
    // Asked once per visit, before the first test or save of a local address (docs/04-security.md, 4.3).
    var askedLocalNetwork by rememberSaveable { mutableStateOf(false) }
    var afterLocalNetwork by remember { mutableStateOf<(() -> Unit)?>(null) }
    val localNetworkRequest = rememberLocalNetworkRequest {
        viewModel.refreshLocalNetwork()
        afterLocalNetwork?.invoke()
        afterLocalNetwork = null
    }

    LaunchedEffect(instanceId) {
        if (draft == null) draft = InstanceDraftState.of(viewModel.draft(instanceId))
    }
    LaunchedEffect(password) {
        snapshotFlow { password.text.toString() }.drop(1).collect {
            passwordChanged = true
            result = null
        }
    }
    val current = draft ?: return
    val normalized = normalizeUrl(current.url)
    // The demo's requests never leave the app, so plain HTTP is no risk there.
    val insecure = normalized.startsWith("http://") && !isPrivateHost(hostAndPort(normalized)) && !DemoFhem.isDemoUrl(normalized)
    val canSave = current.url.isNotBlank() && !saving && (!insecure || httpAccepted)
    val local = isPrivateHost(hostAndPort(normalized)) && !DemoFhem.isDemoUrl(normalized)
    fun enteredPassword(): CharArray? = if (passwordChanged || !current.hasStoredPassword) password.text.toString().toCharArray() else null
    fun runTest(settings: InstanceDraftState) {
        testing = true
        result = null
        scope.launch {
            val outcome = viewModel.test(settings.toDraft(), enteredPassword())
            result = outcome
            testing = false
            // A certificate nobody vouches for is a question for the user, not a dead end (SEC-03).
            certificateProblem = (outcome as? ConnectionTestResult.Failure)?.problem?.takeIf { it.certificate != null }
        }
    }

    // Whatever the answer, the action goes ahead: a remote address works without the permission.
    fun withLocalNetwork(action: () -> Unit) {
        if (localNetworkBlocked && local && !askedLocalNetwork && !localNetworkRequest.opensSettings) {
            askedLocalNetwork = true
            afterLocalNetwork = action
            localNetworkRequest.ask()
        } else {
            action()
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = current.url,
            onValueChange = {
                draft = current.copy(url = it)
                result = null
            },
            label = { Text(stringResource(R.string.feature_instances_url)) },
            placeholder = { Text("192.168.1.10:8083/fhem") },
            supportingText = {
                Text(if (normalized.isNotEmpty() && normalized != current.url.trim()) normalized else stringResource(R.string.feature_instances_url_hint))
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        if (local && normalized.startsWith("http://")) {
            // Plain HTTP in the home network is allowed, with a notice (docs/04-security.md, 4.3).
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(FhemSymbols.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.feature_instances_http_local_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (insecure) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(FhemSymbols.Warning, null)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.feature_instances_http_warning), style = MaterialTheme.typography.bodyMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = httpAccepted, onCheckedChange = { httpAccepted = it })
                            Text(stringResource(R.string.feature_instances_http_accept), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        OutlinedTextField(
            value = current.username,
            onValueChange = {
                draft = current.copy(username = it)
                result = null
            },
            label = { Text(stringResource(R.string.feature_instances_username)) },
            supportingText = { Text(stringResource(R.string.feature_instances_username_hint)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentType = ContentType.Username },
        )
        if (current.username.isNotBlank()) {
            OutlinedSecureTextField(
                state = password,
                label = { Text(stringResource(R.string.feature_instances_password)) },
                placeholder = {
                    if (current.hasStoredPassword && !passwordChanged) Text(stringResource(R.string.feature_instances_password_stored))
                },
                textObfuscationMode = if (showPassword) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) FhemSymbols.VisibilityOff else FhemSymbols.Visibility,
                            stringResource(if (showPassword) R.string.feature_instances_hide_password else R.string.feature_instances_show_password),
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentType = ContentType.Password }
                    .maskPasswordForAccessibility(password, masked = !showPassword),
            )
        }
        // Offered for HTTPS only; still shown when on, so it can be switched off after the URL changed.
        if (normalized.startsWith("https://") || current.trustUserAuthorities) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = current.trustUserAuthorities,
                        role = Role.Switch,
                        onValueChange = {
                            draft = current.copy(trustUserAuthorities = it)
                            result = null
                        },
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.feature_instances_user_authorities), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.feature_instances_user_authorities_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(16.dp))
                Switch(checked = current.trustUserAuthorities, onCheckedChange = null)
            }
        }
        OutlinedTextField(
            value = current.name,
            onValueChange = { draft = current.copy(name = it) },
            label = { Text(stringResource(R.string.feature_instances_name)) },
            placeholder = { Text(hostOf(normalized)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.feature_instances_color), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            INSTANCE_COLORS.forEach { color ->
                val selected = color == current.color
                Box(
                    Modifier
                        .size(40.dp)
                        .background(Color(color), CircleShape)
                        .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                        .clickable { draft = current.copy(color = color) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) Icon(FhemSymbols.Check, null, tint = Color.White)
                }
            }
        }
        Text(stringResource(R.string.feature_instances_icon), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            INSTANCE_ICONS.forEach { icon ->
                val selected = icon == current.icon
                val label = instanceIconLabel(icon)
                Box(
                    Modifier
                        .size(48.dp)
                        .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                        .padding(4.dp)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { draft = current.copy(icon = icon) })
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    InstanceAvatar(name = current.name.ifBlank { hostOf(normalized) }, color = current.color, icon = icon)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = { withLocalNetwork { runTest(current) } },
                enabled = current.url.isNotBlank() && !testing,
            ) { Text(stringResource(R.string.feature_instances_test)) }
            Button(
                onClick = {
                    withLocalNetwork {
                        saving = true
                        scope.launch {
                            viewModel.save(current.toDraft(), enteredPassword())
                            password.clearText()
                            saving = false
                            onDone()
                        }
                    }
                },
                enabled = canSave,
            ) { Text(stringResource(R.string.feature_instances_save)) }
            if (testing || saving) CircularProgressIndicator(Modifier.size(24.dp))
        }
        result?.let {
            TestResult(
                result = it,
                onShowCertificate = { problem -> certificateProblem = problem },
                localNetworkOpensSettings = localNetworkRequest.opensSettings,
                onAllowLocalNetwork = {
                    // From the settings the user comes back on their own and tests again.
                    if (!localNetworkRequest.opensSettings) afterLocalNetwork = { runTest(current) }
                    localNetworkRequest.ask()
                },
            )
        }
        Spacer(Modifier.height(32.dp))
    }

    certificateProblem?.let { problem ->
        val certificate = problem.certificate ?: return@let
        CertificateDialog(
            certificate = certificate,
            changed = problem.kind == ConnectionProblem.Kind.CertificateChanged,
            onTrust = { viaAuthority ->
                certificateProblem = null
                val trusted = if (viaAuthority) current.copy(trustUserAuthorities = true) else current.withPins(listOf(certificate.pin))
                draft = trusted
                runTest(trusted)
            },
            onDismiss = { certificateProblem = null },
        )
    }
}

@Composable
private fun TestResult(
    result: ConnectionTestResult,
    onShowCertificate: (ConnectionProblem) -> Unit,
    localNetworkOpensSettings: Boolean,
    onAllowLocalNetwork: () -> Unit,
) {
    val steps = ConnectionTestResult.Step.entries
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (result) {
                ConnectionTestResult.InvalidUrl -> StepLine(ok = false, text = stringResource(R.string.feature_instances_invalid_url))
                is ConnectionTestResult.Success -> {
                    steps.forEach { StepLine(ok = true, text = stepLabel(it)) }
                    Text(
                        pluralStringResource(R.plurals.feature_instances_test_success, result.deviceCount, result.deviceCount),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (!result.csrfToken) Text(stringResource(R.string.feature_instances_no_csrf), style = MaterialTheme.typography.bodySmall)
                    if (result.longPoll) Text(stringResource(R.string.feature_instances_long_poll), style = MaterialTheme.typography.bodySmall)
                }
                is ConnectionTestResult.Failure -> {
                    for (step in steps) {
                        when {
                            step.ordinal < result.step.ordinal -> StepLine(ok = true, text = stepLabel(step))
                            step == result.step -> {
                                StepLine(ok = false, text = stepLabel(step))
                                Text(problemText(result.problem), style = MaterialTheme.typography.bodyMedium)
                                result.problem.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                if (result.problem.certificate != null) {
                                    TextButton(onClick = { onShowCertificate(result.problem) }) {
                                        Text(stringResource(R.string.feature_instances_certificate_show))
                                    }
                                }
                                if (result.problem.kind == ConnectionProblem.Kind.LocalNetworkBlocked) {
                                    TextButton(onClick = onAllowLocalNetwork) {
                                        Text(stringResource(localNetworkActionLabel(localNetworkOpensSettings)))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepLine(ok: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) FhemSymbols.Check else FhemSymbols.Close,
            null,
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun stepLabel(step: ConnectionTestResult.Step): String = stringResource(
    when (step) {
        ConnectionTestResult.Step.Connect -> R.string.feature_instances_step_connect
        ConnectionTestResult.Step.Devices -> R.string.feature_instances_step_devices
        ConnectionTestResult.Step.Events -> R.string.feature_instances_step_events
    },
)

/** What went wrong and what helps, per kind of problem (INS-02). */
@Composable
fun problemText(problem: ConnectionProblem): String = stringResource(
    when (problem.kind) {
        ConnectionProblem.Kind.Unreachable -> R.string.feature_instances_problem_unreachable
        ConnectionProblem.Kind.Timeout -> R.string.feature_instances_problem_timeout
        ConnectionProblem.Kind.LocalNetworkBlocked -> R.string.feature_instances_problem_local_network
        ConnectionProblem.Kind.Certificate -> R.string.feature_instances_problem_certificate
        ConnectionProblem.Kind.CertificateChanged -> R.string.feature_instances_problem_certificate_changed
        ConnectionProblem.Kind.LoginRejected -> R.string.feature_instances_problem_login
        ConnectionProblem.Kind.WrongPath -> R.string.feature_instances_problem_path
        ConnectionProblem.Kind.HttpError -> R.string.feature_instances_problem_http
        ConnectionProblem.Kind.NotFhem -> R.string.feature_instances_problem_not_fhem
        ConnectionProblem.Kind.Other -> R.string.feature_instances_problem_other
    },
)

/** What the button for the local network does: ask, or open the settings once Android no longer asks. */
@StringRes
fun localNetworkActionLabel(opensSettings: Boolean): Int = if (opensSettings) {
    R.string.feature_instances_local_network_settings
} else {
    R.string.feature_instances_local_network_allow
}

private fun hostAndPort(url: String): String = url.substringAfter("://").substringBefore('/')

/** Saveable form state; the password is deliberately not part of it. */
private data class InstanceDraftState(
    val id: String?,
    val name: String,
    val url: String,
    val username: String,
    val color: Long,
    val icon: String,
    val hasStoredPassword: Boolean,
    /** Kept as an ArrayList so the state stays serializable. */
    val certificatePins: ArrayList<String>,
    val trustUserAuthorities: Boolean,
) : java.io.Serializable {
    fun toDraft() = InstanceDraft(id, name, url, username, color, icon, hasStoredPassword, certificatePins.toList(), trustUserAuthorities)

    fun withPins(pins: List<String>) = copy(certificatePins = ArrayList(pins))

    companion object {
        fun of(draft: InstanceDraft) = InstanceDraftState(
            draft.id, draft.name, draft.url, draft.username, draft.color, draft.icon, draft.hasStoredPassword,
            ArrayList(draft.certificatePins), draft.trustUserAuthorities,
        )
    }
}
