package com.offcalls.ui.screens.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offcalls.util.OffLog
import com.offcalls.permission.Permissions
import com.offcalls.ui.components.Glyph
import com.offcalls.ui.theme.MonoFamily
import com.offcalls.ui.theme.OffCallsTheme
import com.offcalls.ui.theme.OffCallsTokens

/**
 * Onboarding flow (PRD §4.1).
 *   Welcome → Call screening role → Notification permission → Find page.
 *
 * Welcome page surfaces the "我们不做的事" promise; each permission step embeds a
 * system-dialog preview so the user knows what's coming.
 */

// ── A. Welcome ──────────────────────────────────────────
@Composable
fun OnboardingWelcomeScreen(onContinue: () -> Unit = {}) {
    Column(
        Modifier
            .fillMaxSize()
            .background(OffCallsTokens.Bg)
            // Edge-to-edge: keep content out of the status/navigation bars (the top=64 padding is
            // then measured below the status bar).
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp)
            .padding(top = 64.dp, bottom = 28.dp),
    ) {
        Glyph(size = 56.dp)
        Spacer(Modifier.height(220.dp))

        Text(
            text  = "来电时，\n知道是谁。",
            color = OffCallsTokens.Ink,
            style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 40.sp),
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text  = "OffCalls 把公司号码簿同步到本机，在内部同事的来电与拨出时显示姓名与组织。",
            color = OffCallsTokens.Ink2,
            style = TextStyle(fontSize = 15.sp, lineHeight = 24.sp),
        )

        Spacer(Modifier.height(28.dp))
        HorizontalDivider(color = OffCallsTokens.Line)
        Spacer(Modifier.height(18.dp))

        Text(
            text  = "我们不做的事",
            color = OffCallsTokens.Muted,
            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NotRow("不读取系统通讯录")
            NotRow("不拦截或标记骚扰电话")
            NotRow("不上传任何号码或行为")
        }

        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onContinue,
            colors  = ButtonDefaults.buttonColors(containerColor = OffCallsTokens.Ink, contentColor = OffCallsTokens.Card),
            shape   = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().height(44.dp),
        ) { Text("开始配置", style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)) }
        Spacer(Modifier.height(12.dp))
        Text(
            text  = "约 3 步 · 1 分钟",
            color = OffCallsTokens.Muted,
            style = TextStyle(fontSize = 12.sp),
            modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun NotRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(16.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(OffCallsTokens.Card2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Close, contentDescription = null, tint = OffCallsTokens.Muted, modifier = Modifier.size(10.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(text, color = OffCallsTokens.Ink2, style = TextStyle(fontSize = 14.sp))
    }
}

// ── B. ROLE_CALL_SCREENING ──────────────────────────────
@Composable
fun OnboardingCallScreeningScreen(onContinue: () -> Unit = {}, onLater: () -> Unit = {}) {
    val context = LocalContext.current
    // Launches the system "be a call-screening app" dialog; proceeds whatever the user picks
    // (PRD §4.6: refusal is a soft-degrade, not a dead end).
    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        OffLog.d("OffCalls/Onb", "role result code=${result.resultCode}, held=${Permissions.callScreeningHeld(context)}")
        onContinue()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(OffCallsTokens.Bg)
            // Edge-to-edge: status bar (top) + navigation bar (bottom) safe-area insets.
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepDots(step = 0, total = 2)
            Spacer(Modifier.weight(1f))
            Text("1 / 2", color = OffCallsTokens.Muted, style = TextStyle(fontFamily = MonoFamily, fontSize = 11.sp))
        }
        Spacer(Modifier.height(32.dp))

        Column(Modifier.padding(horizontal = 24.dp)) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(OffCallsTokens.Accent2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Call, contentDescription = null, tint = OffCallsTokens.Accent)
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text  = "授予 OffCalls\n来电筛查角色",
                color = OffCallsTokens.Ink,
                style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 32.sp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text  = buildString {
                    append("这是 Android 用于在响铃前介入来电的系统角色。OffCalls 仅读取号码后显示姓名，")
                    append("不拒接、不静音、不屏蔽。")
                },
                color = OffCallsTokens.Ink2,
                style = TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
            )
        }

        Spacer(Modifier.height(24.dp))

        // System-dialog preview
        Card(
            colors  = CardDefaults.cardColors(containerColor = Color.White),
            border  = BorderStroke(1.dp, OffCallsTokens.Line),
            shape   = RoundedCornerShape(14.dp),
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("系统弹窗预览", color = OffCallsTokens.Muted, style = TextStyle(fontSize = 12.sp))
                Spacer(Modifier.height(10.dp))
                Column(Modifier.padding(horizontal = 4.dp)) {
                    Text("是否允许 OffCalls 充当来电筛查应用？", color = OffCallsTokens.Ink, style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text  = "此应用可在响铃前读取来电号码，并将其匹配到本机已下载的号码簿。",
                        color = OffCallsTokens.Ink2,
                        style = TextStyle(fontSize = 13.sp, lineHeight = 20.sp),
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        OutlinedButton(onClick = {}, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, OffCallsTokens.Line)) {
                            Text("拒绝", color = OffCallsTokens.Ink, style = TextStyle(fontSize = 13.sp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {}, colors = ButtonDefaults.buttonColors(containerColor = OffCallsTokens.Ink), shape = RoundedCornerShape(10.dp)) {
                            Text("允许", style = TextStyle(fontSize = 13.sp))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f).heightIn(min = 80.dp))

        Column(Modifier.padding(24.dp)) {
            Button(
                onClick = {
                    val intent = Permissions.requestCallScreeningRoleIntent(context)
                    if (intent != null) roleLauncher.launch(intent) else onContinue()
                },
                colors  = ButtonDefaults.buttonColors(containerColor = OffCallsTokens.Ink, contentColor = OffCallsTokens.Card),
                shape   = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp),
            ) { Text("前往授权", style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)) }
            Spacer(Modifier.height(14.dp))
            TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) {
                Text("稍后", color = OffCallsTokens.Accent, style = TextStyle(fontSize = 14.sp))
            }
        }
    }
}

// ── C. Notification permission ──────────────────────────
@Composable
fun OnboardingNotificationScreen(onContinue: () -> Unit = {}) {
    // POST_NOTIFICATIONS is a runtime permission only on API 33+; below that it's granted at install.
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        OffLog.d("OffCalls/Onb", "POST_NOTIFICATIONS granted=$granted")
        onContinue()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(OffCallsTokens.Bg)
            // Edge-to-edge: status bar (top) + navigation bar (bottom) safe-area insets.
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepDots(step = 1, total = 2)
            Spacer(Modifier.weight(1f))
            Text("2 / 2", color = OffCallsTokens.Muted, style = TextStyle(fontFamily = MonoFamily, fontSize = 11.sp))
        }
        Spacer(Modifier.height(32.dp))

        Column(Modifier.padding(horizontal = 24.dp)) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(OffCallsTokens.Card2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Notifications, contentDescription = null, tint = OffCallsTokens.Ink)
            }
            Spacer(Modifier.height(22.dp))
            Text("允许显示通知", color = OffCallsTokens.Ink, style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 32.sp))
            Spacer(Modifier.height(14.dp))
            Text(
                text  = "来电匹配成功后，OffCalls 以悬浮通知告诉你\"是谁、在哪个部门\"。通知会在 60 秒后自动消失。",
                color = OffCallsTokens.Ink2,
                style = TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
            )
        }

        Spacer(Modifier.height(28.dp))

        // Mini heads-up preview
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text("预览", color = OffCallsTokens.Muted, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium))
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(OffCallsTokens.DarkCard)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(OffCallsTokens.Card),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("O", color = OffCallsTokens.Ink, style = TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.Bold, fontSize = 9.sp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("OffCalls · 现在", color = Color(0x99F2EFE9), style = TextStyle(fontSize = 12.sp))
                }
                Spacer(Modifier.height(4.dp))
                Text("Offcalls · 来电 · 张三", color = OffCallsTokens.DarkInk, style = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp))
                Text("示例科技 / 技术中台", color = Color(0xBFF2EFE9), style = TextStyle(fontSize = 13.sp))
            }
        }

        Spacer(Modifier.weight(1f).heightIn(min = 80.dp))

        Column(Modifier.padding(24.dp)) {
            Button(
                onClick  = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onContinue()
                    }
                },
                colors   = ButtonDefaults.buttonColors(containerColor = OffCallsTokens.Ink, contentColor = OffCallsTokens.Card),
                shape    = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp),
            ) { Text("开启通知", style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)) }
        }
    }
}

@Composable
private fun StepDots(step: Int, total: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(total) { i ->
            Box(
                Modifier
                    .height(6.dp)
                    .width(if (i == step) 22.dp else 6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (i <= step) OffCallsTokens.Ink else OffCallsTokens.Line),
            )
        }
    }
}

// ── Previews ─────────────────────────────────────────────
@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "A · 欢迎页")
@Composable private fun PreviewWelcome()      = OffCallsTheme { OnboardingWelcomeScreen() }

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "B · 来电筛查角色")
@Composable private fun PreviewCallScreening() = OffCallsTheme { OnboardingCallScreeningScreen() }

@Preview(showBackground = true, widthDp = 412, heightDp = 820, name = "C · 通知权限")
@Composable private fun PreviewNotification() = OffCallsTheme { OnboardingNotificationScreen() }
