package com.offcalls.ui.screens.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.offcalls.data.*
import com.offcalls.permission.Permissions
import com.offcalls.ui.components.*
import com.offcalls.ui.screens.search.healthStatus
import com.offcalls.ui.theme.MonoFamily
import com.offcalls.ui.theme.OffCallsTheme
import com.offcalls.ui.theme.OffCallsTokens

/**
 * 设置页 (PRD §5.7) — the二级页 (back arrow + "设置"), reached from the find page's gear.
 * Layout mirrors `design/project/settings.jsx`: 健康度卡 + 隐私卡 + 两张 tier 卡 (直属/行业) + 关于卡.
 *
 * Split into [SettingsRoute] (stateful: binds the VM, owns the permission-fix launcher) and
 * [SettingsContent] (stateless renderer) so the `@Preview`s at the bottom can drive every状态
 * variant with hand-built [SettingsUiState]s — no live VM / AppData.
 */
/** Stateful entry point: binds [SettingsViewModel] + refreshes permission health on entry. */
@Composable
fun SettingsRoute(
    onBack: () -> Unit = {},
    vm: SettingsViewModel = viewModel(),
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.refreshHealth(Permissions.health(context)) }

    // One launcher for both system pages (role dialog / app-notification settings); on return,
    // re-read health so the card flips green without leaving the screen (PRD §4.6 / §5.7.1).
    val systemLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { vm.refreshHealth(Permissions.health(context)) }

    // READ_CONTACTS: the system dialog; once it's permanently denied the dialog no longer shows,
    // so a refusal without a rationale left goes to the app details page instead.
    val contactsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val activity = with(Permissions) { context.findActivity() }
        if (!granted && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_CONTACTS)
        ) {
            systemLauncher.launch(Permissions.appDetailsIntent(context))
        }
        vm.refreshHealth(Permissions.health(context))
    }

    // Fixes the most severe problem first — same order as healthStatus.
    val onFixPermissions: () -> Unit = {
        val h = Permissions.health(context)
        when {
            !h.callScreeningGranted ->
                Permissions.requestCallScreeningRoleIntent(context)?.let { systemLauncher.launch(it) }
            !h.notificationsGranted ->
                systemLauncher.launch(appNotificationSettingsIntent(context))
            h.channel != PermissionHealth.ChannelState.Ok ->
                systemLauncher.launch(Permissions.callChannelSettingsIntent(context))
            !h.contactsGranted ->
                contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            else -> {}
        }
    }

    SettingsContent(
        ui               = vm.ui,
        onBack           = onBack,
        onUrlChange      = vm::onUrlChange,
        onSync           = vm::sync,
        onClear          = vm::clear,
        onFixPermissions = onFixPermissions,
        onLockPrivacy    = vm::setLockPrivacy,
        onLockScreenSettings = { openLockScreenNotificationSettings(context) },
    )
}

/**
 * System 通知 page, which holds 「锁屏上的通知」 / 敏感内容 — there is no public intent for that row
 * itself. Falls back to the Settings home where a ROM lacks the page.
 */
private fun openLockScreenNotificationSettings(context: Context) {
    try {
        context.startActivity(Intent("android.settings.NOTIFICATION_SETTINGS"))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}

/** System "app notification settings" page for this app (works on all supported API levels). */
private fun appNotificationSettingsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

@Composable
fun SettingsContent(
    ui: SettingsUiState,
    onBack: () -> Unit = {},
    onUrlChange: (Tier, String) -> Unit = { _, _ -> },
    onSync: (Tier) -> Unit = {},
    onClear: (Tier) -> Unit = {},
    onFixPermissions: () -> Unit = {},
    onLockPrivacy: (Boolean) -> Unit = {},
    onLockScreenSettings: () -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(OffCallsTokens.Bg)
            // Edge-to-edge insets: status bar (top) + navigation bar (bottom) keep content in the
            // safe area; imePadding lifts the focused URL field above the soft keyboard.
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        OffCallsSubAppBar(title = "设置", onBack = onBack)
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HealthCard(ui.health, onFixPermissions)
            PrivacyCard(ui.lockPrivacy, onLockPrivacy, onLockScreenSettings)
            TierCard(ui.direct, onUrlChange, onSync, onClear)
            TierCard(ui.industry, onUrlChange, onSync, onClear)
            AboutCard()
        }
    }
}

// ── Health card ──────────────────────────────────────────
@Composable
private fun HealthCard(health: PermissionHealth, onFixPermissions: () -> Unit = {}) {
    val status = healthStatus(health)
    if (status == null) {
        Card(
            colors  = CardDefaults.cardColors(containerColor = OffCallsTokens.Card),
            border  = BorderStroke(1.dp, OffCallsTokens.Line),
            shape   = RoundedCornerShape(14.dp),
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color(0x242F7A4C)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = OffCallsTokens.Ok, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("已就绪", color = OffCallsTokens.Ink, style = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp))
                    Text("来电筛查 · 通知 · 通讯录 · 均正常", color = OffCallsTokens.Muted, style = TextStyle(fontSize = 12.sp))
                }
            }
        }
    } else {
        // Headline = the most severe problem (healthStatus, shared with the find-page banner);
        // the rows below list every check so all problems are visible at once (§4.6 / §8).
        val accent = if (status.kind == BannerKind.Warn) OffCallsTokens.Warn else OffCallsTokens.Err
        Card(
            colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.04f)),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
            shape  = RoundedCornerShape(14.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(status.title, color = accent, style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp))
                }
                Column(Modifier.padding(start = 32.dp, top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CheckRow("来电筛查角色", ok = health.callScreeningGranted, detail = if (health.callScreeningGranted) null else "未授权")
                    CheckRow("通知权限",   ok = health.canNotify, detail = if (health.canNotify) null else "已关闭")
                    if (health.canNotify) {
                        val headsUp = health.channel == PermissionHealth.ChannelState.Ok
                        CheckRow("悬浮通知", ok = headsUp, detail = if (headsUp) null else "已关闭")
                    }
                    CheckRow("识别已存联系人", ok = health.contactsGranted, detail = if (health.contactsGranted) null else "通讯录未授权")
                    if (!health.contactsGranted) {
                        Text(
                            "系统只把通讯录里存过的号码交给持有通讯录权限的 APP。OffCalls 不读取通讯录内容。",
                            color = OffCallsTokens.Muted,
                            style = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
                            modifier = Modifier.padding(start = 22.dp),
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 14.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Button(
                        onClick = onFixPermissions,
                        colors  = ButtonDefaults.buttonColors(containerColor = OffCallsTokens.Ink, contentColor = OffCallsTokens.Card),
                        shape   = RoundedCornerShape(10.dp),
                    ) {
                        // §8: 角色 / 通讯录缺失→"去授权"；通知（含渠道）关闭→"去开启"
                        val notifFix = health.callScreeningGranted &&
                            (!health.canNotify || health.channel != PermissionHealth.ChannelState.Ok)
                        Text(if (notifFix) "去开启" else "去授权")
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(label: String, ok: Boolean, detail: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector       = if (ok) Icons.Filled.Check else Icons.Filled.Close,
            contentDescription = null,
            tint               = if (ok) OffCallsTokens.Ok else OffCallsTokens.Err,
            modifier           = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(label, color = OffCallsTokens.Ink2, style = TextStyle(fontSize = 13.sp), modifier = Modifier.weight(1f))
        detail?.let {
            Text(it, color = if (ok) OffCallsTokens.Ok else OffCallsTokens.Err, style = TextStyle(fontSize = 12.sp))
        }
    }
}

// ── Privacy card ──────────────────────────────────────────
/**
 * 锁屏隐私模式 (PRD §5.7.1 / §5.3.2): one switch, whole row toggles. The lock screen shows the
 * redacted form only when the system hides sensitive content there, so "on" adds a pointer to it.
 */
@Composable
private fun PrivacyCard(on: Boolean, onChange: (Boolean) -> Unit, onSystemSettings: () -> Unit) {
    Card(
        onClick = { onChange(!on) },
        colors  = CardDefaults.cardColors(containerColor = OffCallsTokens.Card),
        border  = BorderStroke(1.dp, OffCallsTokens.Line),
        shape   = RoundedCornerShape(14.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("锁屏隐私模式", color = OffCallsTokens.Ink, style = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp))
                Text("锁屏时只显示单位，解锁后显示姓名", color = OffCallsTokens.Muted, style = TextStyle(fontSize = 12.sp))
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked         = on,
                onCheckedChange = onChange,
                colors          = SwitchDefaults.colors(
                    checkedThumbColor    = OffCallsTokens.Card,
                    checkedTrackColor    = OffCallsTokens.Ink,
                    uncheckedThumbColor  = OffCallsTokens.Muted,
                    uncheckedTrackColor  = OffCallsTokens.Card2,
                    uncheckedBorderColor = OffCallsTokens.Line,
                ),
            )
        }
        if (on) {
            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "需在系统「通知 › 锁屏上的通知」中隐藏敏感内容",
                    color    = OffCallsTokens.Muted,
                    style    = TextStyle(fontSize = 12.sp),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onSystemSettings) {
                    Text("去设置", color = OffCallsTokens.Accent, style = TextStyle(fontSize = 12.sp))
                }
            }
        }
    }
}

// ── Tier card ─────────────────────────────────────────────
@Composable
private fun TierCard(
    state: TierState,
    onUrlChange: (Tier, String) -> Unit,
    onSync: (Tier) -> Unit,
    onClear: (Tier) -> Unit,
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    val tierName = if (state.tier == Tier.Direct) "直属层" else "行业层"

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空$tierName？") },
            text  = {
                Text(
                    "将删除本机已下载的该层号码簿" +
                        (if (state.records > 0) "（${"%,d".format(state.records)} 条）" else "") +
                        "。此操作不可撤销，但可重新同步恢复。",
                )
            },
            confirmButton = {
                TextButton(onClick = { showClearConfirm = false; onClear(state.tier) }) {
                    Text("清空", color = OffCallsTokens.Err)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            },
        )
    }

    Card(
        colors  = CardDefaults.cardColors(containerColor = OffCallsTokens.Card),
        border  = BorderStroke(1.dp, OffCallsTokens.Line),
        shape   = RoundedCornerShape(14.dp),
    ) {
        Column(Modifier.padding(18.dp)) {
            // Title row
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text  = tierName,
                    color = OffCallsTokens.Ink,
                    style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text  = if (state.tier == Tier.Direct) "· 本单位与下级单位" else "· 同行业组织",
                    color = OffCallsTokens.Muted,
                    style = TextStyle(fontSize = 12.sp),
                )
                Spacer(Modifier.weight(1f))
                if (state.records > 0) {
                    Tag(text = "${"%,d".format(state.records)} 条")
                }
            }

            Spacer(Modifier.height(14.dp))
            UrlField(url = state.url, error = state.urlError, enabled = state.syncing == null) {
                onUrlChange(state.tier, it)
            }

            Spacer(Modifier.height(14.dp))
            SyncActionRow(state = state, onSync = { onSync(state.tier) }, onClear = { showClearConfirm = true })

            if (state.syncing != null) {
                Spacer(Modifier.height(12.dp))
                if (state.syncTotal > 0) {
                    // v2 分片同步: determinate shard progress.
                    LinearProgressIndicator(
                        progress    = { state.syncDone.toFloat() / state.syncTotal },
                        color       = OffCallsTokens.Accent,
                        trackColor  = OffCallsTokens.Card2,
                        modifier    = Modifier.fillMaxWidth().height(4.dp),
                    )
                } else {
                    LinearProgressIndicator(
                        color       = OffCallsTokens.Accent,
                        trackColor  = OffCallsTokens.Card2,
                        modifier    = Modifier.fillMaxWidth().height(4.dp),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = OffCallsTokens.Line2)
            Spacer(Modifier.height(10.dp))
            StatusLine(state = state, onRetry = { onSync(state.tier) })
        }
    }
}

@Composable
private fun UrlField(url: String?, error: String?, enabled: Boolean, onUrlChange: (String) -> Unit) {
    Column {
        Text("号码簿 URL", color = OffCallsTokens.Muted, style = TextStyle(fontSize = 12.sp))
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (error != null) Color(0xFFFCEEEB) else Color.White)
                .border(
                    width = 1.dp,
                    color = if (error != null) OffCallsTokens.Err else OffCallsTokens.Line,
                    shape = RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            BasicTextField(
                value = url.orEmpty(),
                onValueChange = onUrlChange,
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(fontFamily = MonoFamily, fontSize = 13.sp, color = OffCallsTokens.Ink),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    if (url.isNullOrEmpty()) {
                        Text("https://", color = OffCallsTokens.Muted, style = TextStyle(fontFamily = MonoFamily, fontSize = 13.sp))
                    }
                    inner()
                },
            )
        }
        if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error, color = OffCallsTokens.Err, style = TextStyle(fontSize = 12.sp))
        }
    }
}

@Composable
private fun SyncActionRow(state: TierState, onSync: () -> Unit, onClear: () -> Unit) {
    val canSync = !state.url.isNullOrEmpty() && state.urlError == null && state.syncing == null
    Row(verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick = onSync,
            enabled = canSync,
            colors  = ButtonDefaults.buttonColors(
                containerColor = OffCallsTokens.Ink,
                contentColor   = OffCallsTokens.Card,
                disabledContainerColor = Color(0xFFDCD7CB),
                disabledContentColor   = Color(0xFF8B867D),
            ),
            shape    = RoundedCornerShape(10.dp),
            modifier = Modifier.height(40.dp),
        ) {
            if (state.syncing != null) {
                CircularProgressIndicator(
                    color       = OffCallsTokens.Card,
                    strokeWidth = 2.dp,
                    modifier    = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(8.dp))
                val shards = if (state.syncTotal > 0) " ${state.syncDone}/${state.syncTotal}" else ""
                Text("同步中… ${state.syncing.label}$shards", style = TextStyle(fontSize = 14.sp))
            } else {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("立即同步", style = TextStyle(fontSize = 14.sp))
            }
        }
        Spacer(Modifier.width(10.dp))
        OutlinedButton(
            onClick = onClear,
            enabled = state.syncing == null,   // never clear under a running sync (see AppData.clear)
            shape   = RoundedCornerShape(10.dp),
            border  = BorderStroke(1.dp, OffCallsTokens.Line),
            colors  = ButtonDefaults.outlinedButtonColors(contentColor = OffCallsTokens.Muted),
            modifier = Modifier.height(40.dp),
        ) {
            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("清空本层", style = TextStyle(fontSize = 13.sp))
        }
    }
}

/**
 * The status line under each tier card (PRD §5.7.2). Branches are checked in priority order —
 * the first that applies wins:
 *   1. error      → 红「同步失败」+ 重试 + (partialWrite-aware) 旧数据/部分索引 sub-text
 *   2. note        → transient 「同步成功 · 共 N 条」/「已是最新」(cleared after ~5s by the VM)
 *   3. partial     → 琥珀「未完成 · 上次同步中断（N 条可匹配）」(process killed mid-sync)
 *   4. lastSync    → steady 「已同步 · 上次 … · 新增/删除」(+ 末7位冲突 warn when > 0)
 *   5. url empty   → 「尚未配置号码簿」
 *   6. else        → 「尚未同步」(URL set but never synced)
 */
@Composable
private fun StatusLine(state: TierState, onRetry: () -> Unit) {
    when {
        state.error != null -> {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tag(text = "同步失败", style = TagStyle.Err)
                    Spacer(Modifier.width(10.dp))
                    Text(state.error.text, color = OffCallsTokens.Err, style = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp))
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = onRetry,
                        shape   = RoundedCornerShape(8.dp),
                        border  = BorderStroke(1.dp, OffCallsTokens.Line),
                        colors  = ButtonDefaults.outlinedButtonColors(contentColor = OffCallsTokens.Ink2),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(32.dp),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("重试", style = TextStyle(fontSize = 12.sp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        // §5.8.5: a partial 分片同步 left mixed shards — don't claim the whole layer is old.
                        text  = if (state.partialWrite) "部分分片已更新（${"%,d".format(state.records)} 条可匹配），再次同步将续传"
                                else "旧数据保留（${"%,d".format(state.records)} 条仍可匹配）",
                        color = OffCallsTokens.Muted,
                        style = TextStyle(fontSize = 12.sp),
                    )
                }
            }
        }
        // Transient success / 304 note (PRD §5.7.2 瞬时态: "同步成功 · 共 N 条" / "已是最新").
        state.note != null -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Tag(text = "已同步", style = TagStyle.Ok)
                Spacer(Modifier.width(10.dp))
                Text(
                    text  = state.note + (state.lastSyncRelative?.let { " · 上次 $it" } ?: ""),
                    color = OffCallsTokens.Ok,
                    style = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp),
                )
            }
        }
        // A sync stopped mid-write with no error to show (the process was killed): the rows that
        // landed already identify calls; say so and invite the resume.
        state.partialWrite && state.syncing == null -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Tag(text = "未完成", style = TagStyle.Warn)
                Spacer(Modifier.width(10.dp))
                Text(
                    text  = "上次同步中断（${"%,d".format(state.records)} 条可匹配），再次同步将续传",
                    color = OffCallsTokens.Ink2,
                    style = TextStyle(fontSize = 13.sp),
                )
            }
        }
        state.lastSyncRelative != null -> {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tag(text = "已同步", style = TagStyle.Ok)
                    Spacer(Modifier.width(10.dp))
                    Text("上次 ${state.lastSyncRelative}", color = OffCallsTokens.Ink2, style = TextStyle(fontSize = 13.sp))
                    Spacer(Modifier.width(6.dp))
                    // PRD §5.7.2: 新增/删除 持续显示 (even 0/0 — confirms the last sync's delta).
                    Text("· 新增 ${state.added} · 删除 ${state.removed}", color = OffCallsTokens.Muted, style = TextStyle(fontSize = 12.sp))
                }
            }
        }
        state.url.isNullOrEmpty() -> {
            Text("尚未配置号码簿", color = OffCallsTokens.Muted, style = TextStyle(fontSize = 13.sp))
        }
        else -> {
            Text("尚未同步", color = OffCallsTokens.Muted, style = TextStyle(fontSize = 13.sp))
        }
    }
}

// ── About card (含 force-stop warn 块) ────────────────────
@Composable
private fun AboutCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = OffCallsTokens.Card),
        border = BorderStroke(1.dp, OffCallsTokens.Line),
        shape  = RoundedCornerShape(14.dp),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(size = 22.dp)
                Spacer(Modifier.width(10.dp))
                Text("OffCalls", style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp))
                Spacer(Modifier.width(8.dp))
                Text("v1.0.0 (1)", color = OffCallsTokens.Muted, style = TextStyle(fontFamily = MonoFamily, fontSize = 11.sp))
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text  = "所有号码簿数据仅保存在本机，卸载即清除。APP 不上传任何来电号码，不做埋点。",
                color = OffCallsTokens.Ink2,
                style = TextStyle(fontSize = 13.sp, lineHeight = 20.sp),
            )

            // Force-stop warn block (PRD §5.7.1 / §6.6)
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0x12B0791F))
                    .border(1.dp, Color(0x2EB0791F), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint               = OffCallsTokens.Warn,
                    modifier           = Modifier.size(14.dp).padding(top = 2.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text  = "若 APP 被系统设置中\"强制停止\"，部分手机会暂停来电识别，手动打开一次 APP 即可恢复。",
                    color = OffCallsTokens.Warn,
                    style = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
                )
            }
        }
    }
}

// ── Previews — hand-built states (no live VM / AppData) ──────────────
private fun previewState(
    health: PermissionHealth = PermissionHealth(callScreeningGranted = true, notificationsGranted = true),
    direct: TierState = MockDirectory.tierReady.first,
    industry: TierState = MockDirectory.tierReady.second,
    lockPrivacy: Boolean = false,
) = SettingsUiState(health, direct, industry, lockPrivacy)

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "A · 已就绪")
@Composable private fun PreviewSettingsReady() = OffCallsTheme { SettingsContent(previewState()) }

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "B · 同步中")
@Composable private fun PreviewSettingsSyncing() = OffCallsTheme {
    SettingsContent(previewState(direct = MockDirectory.tierReady.first.copy(syncing = SyncPhase.Parse)))
}

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "C · Schema 错")
@Composable private fun PreviewSettingsError() = OffCallsTheme {
    SettingsContent(previewState(direct = MockDirectory.tierReady.first.copy(
        error = SyncError(SyncError.Kind.Schema, "数据格式错误，请联系号码簿维护者"))))
}

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "D · URL 不合法")
@Composable private fun PreviewSettingsUrlError() = OffCallsTheme {
    SettingsContent(previewState(direct = TierState(
        tier = Tier.Direct, url = "http://contacts.example.cn/v1", urlError = "URL 必须以 https:// 开头")))
}

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "E · 来电筛查未授权")
@Composable private fun PreviewSettingsRoleMissing() = OffCallsTheme {
    SettingsContent(previewState(health = PermissionHealth(callScreeningGranted = false, notificationsGranted = true)))
}

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "F · 仅通知关闭")
@Composable private fun PreviewSettingsNotifMissing() = OffCallsTheme {
    SettingsContent(previewState(health = PermissionHealth(callScreeningGranted = true, notificationsGranted = false)))
}

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "G · 锁屏隐私开")
@Composable private fun PreviewSettingsLockPrivacy() = OffCallsTheme { SettingsContent(previewState(lockPrivacy = true)) }
