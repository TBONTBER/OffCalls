package com.offcalls

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.offcalls.data.AppData
import com.offcalls.ui.OffCallsNavHost
import com.offcalls.ui.theme.OffCallsTheme
import kotlinx.coroutines.launch

/**
 * The app's only Activity (single-Activity Compose architecture). It just hosts the Compose
 * navigation graph; all screens (find / settings / onboarding) live inside [OffCallsNavHost].
 * The来电识别 path runs entirely in [com.offcalls.service.OffCallsScreeningService] and does
 * NOT need this Activity to be alive (PRD §6.6 — system binds the service on demand).
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge() // draw under the status/nav bars; Compose handles insets
        // One-time IO start-up (meta read / first-run seed) off the main thread; publishes the repository.
        lifecycleScope.launch { AppData.ensureReady() }
        setContent {
            OffCallsTheme {
                OffCallsNavHost()
            }
        }
    }
}
