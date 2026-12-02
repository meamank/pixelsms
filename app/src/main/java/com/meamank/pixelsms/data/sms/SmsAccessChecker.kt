package com.meamank.pixelsms.data.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

class SmsAccessChecker(context: Context) {
    private val applicationContext = context.applicationContext

    /** Checks the current system state without caching it or requesting access. */
    fun checkAccess(): SmsAccessState = SmsAccessState(
        isDefaultSmsApp = DefaultSmsAppChecker.isDefault(applicationContext),
        hasReadSmsPermission = hasPermission(Manifest.permission.READ_SMS),
        hasReceiveSmsPermission = hasPermission(Manifest.permission.RECEIVE_SMS),
        hasSendSmsPermission = hasPermission(Manifest.permission.SEND_SMS)
    )

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(applicationContext, permission) ==
            PackageManager.PERMISSION_GRANTED
}
