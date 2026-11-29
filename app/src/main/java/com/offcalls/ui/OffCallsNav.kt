package com.offcalls.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.offcalls.data.AppData
import com.offcalls.ui.screens.onboarding.OnboardingCallScreeningScreen
import com.offcalls.ui.screens.onboarding.OnboardingNotificationScreen
import com.offcalls.ui.screens.onboarding.OnboardingWelcomeScreen
import com.offcalls.ui.screens.search.SearchRoute
import com.offcalls.ui.screens.settings.SettingsRoute

/** Single source of truth for app routes. */
object Routes {
    const val OnbWelcome = "onb/welcome"
    const val OnbCall    = "onb/call-screening"
    const val OnbNotif   = "onb/notification"
    const val Search     = "search"
    const val Settings   = "settings"
}

/**
 * NavHost wiring. First launch (no "onboarded" flag) starts at the welcome flow (PRD §4.1);
 * thereafter it starts at the Search 主入口 (§5.0.1). [startDestination] override is for tests.
 */
@Composable
fun OffCallsNavHost(startDestination: String? = null) {
    val nav = rememberNavController()
    val ctx = LocalContext.current
    val computedStart = remember { if (AppData.isOnboarded()) Routes.Search else Routes.OnbWelcome }
    val start = startDestination ?: computedStart

    val dial: (String) -> Unit = { phone ->
        // PRD §5.0.7: ACTION_DIAL (system dialer pre-filled), no CALL_PHONE permission.
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${phone.replace(" ", "")}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    }

    NavHost(navController = nav, startDestination = start) {
        composable(Routes.OnbWelcome) {
            OnboardingWelcomeScreen(onContinue = { nav.navigate(Routes.OnbCall) })
        }
        composable(Routes.OnbCall) {
            OnboardingCallScreeningScreen(
                onContinue = { nav.navigate(Routes.OnbNotif) },
                onLater    = { nav.navigate(Routes.OnbNotif) },
            )
        }
        composable(Routes.OnbNotif) {
            OnboardingNotificationScreen(
                onContinue = {
                    AppData.setOnboarded()   // PRD §4.1: don't show onboarding again next launch
                    nav.navigate(Routes.Search) {
                        popUpTo(Routes.OnbWelcome) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.Search) {
            SearchRoute(
                onOpenSettings = { nav.navigate(Routes.Settings) },
                onDial         = dial,
            )
        }
        composable(Routes.Settings) {
            SettingsRoute(onBack = { nav.popBackStack() })
        }
    }
}
