package com.meamank.pixelsms.data.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

object SimNames {
    fun read(context: Context): Map<Int, String> = try {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED)
            emptyMap()
        else context.getSystemService(SubscriptionManager::class.java).activeSubscriptionInfoList.orEmpty()
            .associate { it.subscriptionId to it.displayName.toString() }
    } catch (_: SecurityException) { emptyMap() }
    fun label(id: Int, names: Map<Int, String>): String? = names[id] ?: if (id >= 0) "SIM · $id" else null
}
