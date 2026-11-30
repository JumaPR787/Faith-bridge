package com.faithbridge.v2

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.faithbridge.v2.data.settings.SettingsRepository
import com.faithbridge.v2.domain.model.ThemeMode
import com.faithbridge.v2.ui.navigation.FaithBridgeNavHost
import com.faithbridge.v2.ui.theme.FaithBridgeTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Única actividad. Extiende AppCompatActivity para el idioma por app (español/inglés)
 * en Android 8–12; la interfaz completa es Jetpack Compose.
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val themeFlow = settingsRepository.settings.map { it.display.themeMode }
        setContent {
            val themeMode by themeFlow.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            FaithBridgeTheme(themeMode = themeMode) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    FaithBridgeNavHost()
                }
            }
        }
    }
}
