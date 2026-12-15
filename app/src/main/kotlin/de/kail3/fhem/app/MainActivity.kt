package de.kail3.fhem.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import de.kail3.fhem.app.core.data.session.SessionManager
import de.kail3.fhem.app.core.data.settings.AppSettings
import de.kail3.fhem.app.core.designsystem.theme.FhemTheme
import de.kail3.fhem.app.ui.FhemApp
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var sessions: SessionManager

    @Inject
    lateinit var settings: AppSettings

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
        sessions.resume()
    }

    override fun onStop() {
        sessions.pause()
        super.onStop()
    }
}
