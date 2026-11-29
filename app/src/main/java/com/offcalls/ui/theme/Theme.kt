package com.offcalls.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val OffCallsLightScheme = lightColorScheme(
    primary             = OffCallsTokens.Ink,
    onPrimary           = OffCallsTokens.Card,
    secondary           = OffCallsTokens.Accent,
    onSecondary         = OffCallsTokens.Card,
    tertiary            = OffCallsTokens.Ok,
    background          = OffCallsTokens.Bg,
    onBackground        = OffCallsTokens.Ink,
    surface             = OffCallsTokens.Card,
    onSurface           = OffCallsTokens.Ink,
    surfaceVariant      = OffCallsTokens.Card2,
    // M3 containers (AlertDialog = High) default to lilac; keep every one on the warm card tone.
    surfaceContainerLowest  = OffCallsTokens.Card,
    surfaceContainerLow     = OffCallsTokens.Card,
    surfaceContainer        = OffCallsTokens.Card,
    surfaceContainerHigh    = OffCallsTokens.Card,
    surfaceContainerHighest = OffCallsTokens.Card,
    onSurfaceVariant    = OffCallsTokens.Ink2,
    outline             = OffCallsTokens.Line,
    outlineVariant      = OffCallsTokens.Line2,
    error               = OffCallsTokens.Err,
    onError             = OffCallsTokens.Card,
)

/**
 * App-wide theme. V1 only ships a light scheme (PRD §11 non-goals: no theme customisation).
 * Dark tokens exist for heads-up notification surfaces; consumed directly, not via MaterialTheme.
 */
@Composable
fun OffCallsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OffCallsLightScheme,
        typography  = OffCallsTypography,
        shapes      = OffCallsShapes,
        content     = content,
    )
}
