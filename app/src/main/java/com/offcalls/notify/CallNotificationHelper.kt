package com.offcalls.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.offcalls.data.Caller
import com.offcalls.util.OffLog
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * Builds + posts heads-up notifications per PRD §5.3 / §5.4 / §5.2.4.
 *
 *   - [build] one or several callers ([CallNotificationText]); `outgoing` flips the icon. Several
 *     organizations / callers collapse to one line and expand (BigTextStyle) — native
 *     collapse/expand, never two separate notifications
 *   - [buildRedacted] 锁屏隐私模式: 一级组织 only (see [LockScreenRedaction]), attached as the
 *     `publicVersion` of a PRIVATE notification — the system shows it on the lock screen
 *
 * Channel: importance HIGH (heads-up), VISIBILITY_PUBLIC, no vibration — unchanged by 隐私模式,
 * which works per notification. [post] is a no-op (logged) if POST_NOTIFICATIONS isn't granted.
 *
 * One slot: every call posts under [SLOT_ID], so a new call replaces the previous one and OffCalls
 * never has two notifications. With two, the system autogroups them, and the summary it generates
 * opens the app on tap — which §5.3 forbids (P4 C8).
 */
object CallNotificationHelper {

    private const val TAG = "OffCalls/Notify"

    const val CHANNEL_ID = "offcalls_call_v1"
    private const val SLOT_ID = 1
    private const val CHANNEL_NAME = "来电识别"
    private const val CHANNEL_DESC = "在响铃 / 拨出时显示对方姓名与组织"

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
                description = CHANNEL_DESC
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                enableVibration(false)
                setBypassDnd(false)
            }
            nm.createNotificationChannel(channel)
            OffLog.i(TAG, "channel '$CHANNEL_ID' created")
        }
    }

    /**
     * The call notification (PRD §5.3 inbound / §5.4 outbound) for one or several [callers]; all
     * wording comes from [CallNotificationText]. [outgoing] only flips the small icon. Several
     * organizations or callers expand natively (BigTextStyle) — still one notification. With
     * [publicVersion] (隐私模式 on) it turns PRIVATE and falls back to it wherever the system hides
     * sensitive content.
     */
    fun build(
        context: Context,
        callers: List<Caller>,
        outgoing: Boolean,
        publicVersion: NotificationCompat.Builder? = null,
    ): NotificationCompat.Builder {
        val builder = base(context, icon(outgoing))
            .setContentTitle(CallNotificationText.title(callers))
            .setContentText(CallNotificationText.body(callers))
        CallNotificationText.bigText(callers)?.let { builder.setStyle(NotificationCompat.BigTextStyle().bigText(it)) }
        return builder.withPublicVersion(publicVersion)
    }

    /**
     * 锁屏隐私模式 form: title = 一级组织 only, no body, no BigText — nothing that names a person or
     * counts them (PRD §5.3.2). Direction is still told apart by the small icon.
     */
    fun buildRedacted(context: Context, callers: List<Caller>, outgoing: Boolean): NotificationCompat.Builder =
        base(context, icon(outgoing))
            .setContentTitle(LockScreenRedaction.redactedTitle(callers))

    private fun icon(outgoing: Boolean): Int =
        if (outgoing) android.R.drawable.sym_call_outgoing else android.R.drawable.sym_call_incoming

    // Belt-and-braces for ROMs set to "hide sensitive content": the system shows [redacted] itself.
    private fun NotificationCompat.Builder.withPublicVersion(redacted: NotificationCompat.Builder?) =
        if (redacted == null) this
        else setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(redacted.build())

    private fun base(context: Context, smallIcon: Int): NotificationCompat.Builder =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(smallIcon)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            // No contentIntent: tap does nothing, no jump (§5.3 / §10); swipe or the 60s timeout
            // dismisses. A receiver-less broadcast would be a dead Intent (安卓开发规范 §4/§5).
            .setTimeoutAfter(LockScreenRedaction.LIFETIME_MS)   // auto-dismiss 60s (§5.3)

    /**
     * Post [builder] into the single slot, replacing any earlier call (it alerts again — no
     * onlyAlertOnce; repeat screening of the same call is deduped upstream, §5.3.3).
     * No-op + log if notifications are disabled/denied.
     */
    /**
     * @return true iff `notify()` was called and returned — handed to the system, which says nothing
     *   about it being shown (a blocked channel / DND can still hide it). False = skipped here.
     */
    fun post(context: Context, builder: NotificationCompat.Builder): Boolean {
        val nmc = NotificationManagerCompat.from(context)
        if (!nmc.areNotificationsEnabled()) {
            OffLog.w(TAG, "notifications disabled — skipping post (查找页仍可用)")
            return false
        }
        return try {
            nmc.notify(SLOT_ID, builder.build())
            OffLog.d(TAG, "posted notification")
            true
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted on API 33+ — heads-up simply won't show.
            OffLog.w(TAG, "POST_NOTIFICATIONS denied — skipping post")
            false
        }
    }
}
