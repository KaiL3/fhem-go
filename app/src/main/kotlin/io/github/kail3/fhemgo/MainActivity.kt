package io.github.kail3.fhemgo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.kail3.fhemgo.core.data.session.LocalNetworkAccess
import io.github.kail3.fhemgo.core.data.session.SessionManager
import io.github.kail3.fhemgo.core.data.settings.AppSettings
import io.github.kail3.fhemgo.core.designsystem.theme.FhemTheme
import io.github.kail3.fhemgo.ui.FhemApp
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var sessions: SessionManager

    @Inject
    lateinit var settings: AppSettings

    @Inject
    lateinit var localNetwork: LocalNetworkAccess

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
            FhemTheme(dynamicColor = dynamicColor) {
                FhemApp()
            }
        }
    }

    // The connection lives only while the app is visible (docs/03-architecture.md, 3.5);
    // the session manager closes it after a grace period, so a rotation does not reconnect.
    override fun onStart() {
        super.onStart()
        // The user may have allowed the local network in the settings meanwhile (docs/04-security.md, 4.3).
        localNetwork.refresh()
        sessions.resume()
    }

    override fun onStop() {
        sessions.pause()
        super.onStop()
    }
}
