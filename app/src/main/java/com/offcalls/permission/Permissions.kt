package com.offcalls.permission

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.offcalls.util.OffLog
import androidx.core.app.NotificationManagerCompat
import com.offcalls.data.PermissionHealth
import com.offcalls.data.PermissionHealth.ChannelState
import com.offcalls.notify.CallNotificationHelper

/**
 * Reads + requests the permissions OffCalls needs (PRD §6.4):
 *   - `ROLE_CALL_SCREENING` (API 29+) — to identify calls
 *   - `POST_NOTIFICATIONS` (API 33+) — to show the heads-up (+ the 「来电识别」 channel's own state)
 *   - `READ_CONTACTS` — **held, never used**: Telecom skips a user-chosen screening app for numbers
 *     saved in 系统通讯录 unless it holds this (AOSP `CallScreeningServiceFilter` / `CallsManager`,
 *     both directions). No code queries the contacts provider — guarded by `NoContactsReadTest`.
 *
 * No other permissions are touched (no CALL_PHONE / READ_CALL_LOG).
 */
object Permissions {

    private const val TAG = "OffCalls/Perm"

    fun callScreeningHeld(context: Context): Boolean {
        val rm = context.getSystemService(RoleManager::class.java) ?: return false
        return rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) &&
            rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
    }

    fun notificationsEnabled(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** The 「来电识别」 channel alone; not created yet → Ok (it is created HIGH). */
    fun callChannel(context: Context): ChannelState {
        val ch = context.getSystemService(NotificationManager::class.java)
            ?.getNotificationChannel(CallNotificationHelper.CHANNEL_ID) ?: return ChannelState.Ok
        return when {
            ch.importance == NotificationManager.IMPORTANCE_NONE -> ChannelState.Off
            ch.importance < NotificationManager.IMPORTANCE_HIGH -> ChannelState.NoHeadsUp
            else -> ChannelState.Ok
        }
    }

    fun contactsGranted(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun health(context: Context): PermissionHealth =
        PermissionHealth(
            callScreeningGranted = callScreeningHeld(context),
            notificationsGranted = notificationsEnabled(context),
            channel = callChannel(context),
            contactsGranted = contactsGranted(context),
        ).also {
            OffLog.d(TAG, "health: callScreening=${it.callScreeningGranted}, notif=${it.notificationsGranted}, " +
                "channel=${it.channel}, contacts=${it.contactsGranted}")
        }

    /** System page of the 「来电识别」 channel (importance / 悬浮通知 live there, not on the app page). */
    fun callChannelSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, CallNotificationHelper.CHANNEL_ID)

    /** App details page — where a permanently denied runtime permission can still be granted. */
    fun appDetailsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    /**
     * Intent that opens the system "make OffCalls a call-screening app" dialog, or null if the
     * role isn't available on this device/ROM (then there's nothing to request).
     */
    fun requestCallScreeningRoleIntent(context: Context): Intent? {
        val rm = context.getSystemService(RoleManager::class.java) ?: return null
        if (!rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            OffLog.w(TAG, "ROLE_CALL_SCREENING unavailable on this device")
            return null
        }
        return rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
    }
}
