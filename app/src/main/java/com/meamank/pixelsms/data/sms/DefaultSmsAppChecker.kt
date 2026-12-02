package com.meamank.pixelsms.data.sms

import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.provider.Telephony

/** Checks our own role directly on Android 10+, without package-visibility-dependent discovery. */
object DefaultSmsAppChecker {
    fun isDefault(context: Context): Boolean = check(
        useRoleManager = Build.VERSION.SDK_INT >= 29,
        roleHeld = {
            if (Build.VERSION.SDK_INT >= 29) {
                context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
            } else false
        },
        legacyDefaultMatches = { Telephony.Sms.getDefaultSmsPackage(context) == context.packageName }
    )

    internal fun check(
        useRoleManager: Boolean,
        roleHeld: () -> Boolean,
        legacyDefaultMatches: () -> Boolean
    ): Boolean = try {
        // Never let a stale legacy lookup override the role on a modern device.
        if (useRoleManager) roleHeld() else legacyDefaultMatches()
    } catch (_: SecurityException) {
        false
    }
}
