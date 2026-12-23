package io.github.kail3.fhemgo.feature.instances

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import io.github.kail3.fhemgo.core.data.session.LocalNetworkAccess

/**
 * Asks Android to let the app into the local network (docs/04-security.md,
 * 4.3). Once the user has turned the request down for good, Android no longer
 * shows it; [ask] then opens the app's settings, where the permission is
 * under "Nearby devices".
 */
@Stable
class LocalNetworkRequest internal constructor(
    private val request: () -> Unit,
    private val openSettings: () -> Unit,
    private val refused: MutableState<Boolean>,
) {
    /** True once [ask] leads to the settings instead of the request. */
    val opensSettings: Boolean get() = refused.value

    fun ask() = if (refused.value) openSettings() else request()
}

/** @param onResult called with the user's answer to the request; not after a trip to the settings. */
@Composable
fun rememberLocalNetworkRequest(onResult: (granted: Boolean) -> Unit): LocalNetworkRequest {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val refused = rememberSaveable { mutableStateOf(false) }
    val currentOnResult by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Without a reason to show, a refusal is final: the system will not ask again.
        val rationale = activity?.shouldShowRequestPermissionRationale(LocalNetworkAccess.PERMISSION)
        refused.value = !granted && rationale == false
        currentOnResult(granted)
    }
    return remember(launcher, context, refused) {
        LocalNetworkRequest(
            request = { launcher.launch(LocalNetworkAccess.PERMISSION) },
            openSettings = {
                val uri = Uri.fromParts("package", context.packageName, null)
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
            },
            refused = refused,
        )
    }
}
