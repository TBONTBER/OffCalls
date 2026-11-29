package com.offcalls.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offcalls.ui.theme.MonoFamily
import com.offcalls.ui.theme.OffCallsTokens

/**
 * Two variants matching `design-v3/project/search.jsx` & `settings.jsx`:
 *   - Home (查找页, v3): search field + gear on one row, no brand wordmark
 *   - Sub  (设置页): back arrow + title + version
 *
 * Keeps gear / back wiring at the call site; this component is presentational.
 *
 * `OffCallsHomeAppBar` is kept (delegates to the new bar) for source compatibility
 * with the old API surface — `SearchScreen` now uses `FindTopBar` directly.
 */

@Composable
fun OffCallsHomeAppBar(
    versionTag: String = "v1.0 · 本机",
    onOpenSettings: () -> Unit = {},
) {
    FindTopBar(
        value         = "",
        onValueChange = {},
        enabled       = true,
        onOpenSettings = onOpenSettings,
    )
}

@Composable
fun OffCallsSubAppBar(
    title: String,
    versionTag: String = "v1.0 · 本机",
    onBack: () -> Unit = {},
) {
    Row(
        modifier          = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = OffCallsTokens.Ink)
        }
        Spacer(Modifier.width(4.dp))
        Text(title, style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp), color = OffCallsTokens.Ink)
        Spacer(Modifier.weight(1f))
        Text(
            text  = versionTag,
            color = OffCallsTokens.Muted,
            style = TextStyle(fontFamily = MonoFamily, fontSize = 11.sp),
            maxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
    }
}
