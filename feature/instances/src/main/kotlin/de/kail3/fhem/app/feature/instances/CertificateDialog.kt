package de.kail3.fhem.app.feature.instances

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import de.kail3.fhem.app.core.designsystem.icon.FhemSymbols
import de.kail3.fhem.app.core.model.CertificateInfo
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Command that prints the fingerprint of the certificate FHEMWEB creates for `attr <web> HTTPS 1`. */
private const val FINGERPRINT_COMMAND = "openssl x509 -in certs/server-cert.pem -noout -fingerprint -sha256"

/**
 * Asks whether to trust a server certificate that no authority vouches for
 * (SEC-03, docs/04-security.md 4.3). A [changed] certificate can also be an
 * attack, so trusting it needs a deliberate extra confirmation.
 */
@Composable
fun CertificateDialog(
    certificate: CertificateInfo,
    changed: Boolean,
    onTrust: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmed by rememberSaveable(certificate.pin) { mutableStateOf(!changed) }
    val locale = LocalConfiguration.current.locales[0]
    val dates = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).withZone(ZoneId.systemDefault())
    }
    val address = if (':' in certificate.host) "[${certificate.host}]:${certificate.port}" else "${certificate.host}:${certificate.port}"
    val validity = "${dates.format(certificate.notBefore)} – ${dates.format(certificate.notAfter)}"
    val expired = certificate.notAfter < Instant.now()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                if (changed) FhemSymbols.Warning else FhemSymbols.Lock,
                contentDescription = null,
                tint = if (changed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
            )
        },
        title = {
            Text(
                stringResource(
                    if (changed) R.string.feature_instances_certificate_changed_title else R.string.feature_instances_certificate_title,
                ),
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(
                        if (changed) R.string.feature_instances_certificate_changed_text else R.string.feature_instances_certificate_text,
                        address,
                    ),
                )
                CertificateField(stringResource(R.string.feature_instances_certificate_issued_to), certificate.subjectName)
                CertificateField(
                    stringResource(R.string.feature_instances_certificate_issued_by),
                    if (certificate.isSelfSigned) {
                        stringResource(R.string.feature_instances_certificate_self_signed)
                    } else {
                        certificate.issuerName
                    },
                )
                CertificateField(
                    stringResource(R.string.feature_instances_certificate_valid),
                    if (expired) stringResource(R.string.feature_instances_certificate_expired, validity) else validity,
                )
                CertificateField("SHA-256", certificate.fingerprint.split(':').chunked(8) { it.joinToString(":") }.joinToString("\n"), monospace = true)
                Text(stringResource(R.string.feature_instances_certificate_compare), style = MaterialTheme.typography.bodySmall)
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = MaterialTheme.shapes.small) {
                    SelectionContainer {
                        Text(
                            FINGERPRINT_COMMAND,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                        )
                    }
                }
                if (changed) {
                    Row(
                        Modifier.toggleable(value = confirmed, role = Role.Checkbox, onValueChange = { confirmed = it }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = confirmed, onCheckedChange = null)
                        Text(
                            stringResource(R.string.feature_instances_certificate_confirm_change),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onTrust,
                enabled = confirmed,
                colors = if (changed) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors(),
            ) { Text(stringResource(R.string.feature_instances_certificate_trust)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.feature_instances_cancel)) }
        },
    )
}

@Composable
private fun CertificateField(label: String, value: String, monospace: Boolean = false) {
    Row {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(112.dp),
        )
        SelectionContainer {
            Text(
                value,
                style = if (monospace) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                fontFamily = if (monospace) FontFamily.Monospace else null,
            )
        }
    }
}
