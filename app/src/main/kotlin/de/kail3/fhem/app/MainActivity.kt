package de.kail3.fhem.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import de.kail3.fhem.app.core.designsystem.theme.FhemTheme
import de.kail3.fhem.app.ui.FhemApp

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FhemTheme {
                FhemApp()
            }
        }
    }
}
