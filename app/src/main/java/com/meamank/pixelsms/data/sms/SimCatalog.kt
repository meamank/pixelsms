package com.meamank.pixelsms.data.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

data class SimLine(
    val subscriptionId: Int,
    val slotIndex: Int,
    val label: String,
    val number: String?,
)

/** Optional phone/SIM metadata for Settings; never required for messaging. */
object SimCatalog {
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    fun read(context: Context): List<SimLine> {
        if (!hasPermission(context)) return emptyList()
        val subscriptions = try {
            context.getSystemService(SubscriptionManager::class.java)
                ?.activeSubscriptionInfoList
                .orEmpty()
        } catch (_: SecurityException) {
            return emptyList()
        }
        return subscriptions
            .sortedBy { it.simSlotIndex }
            .map { info ->
                val slot = info.simSlotIndex
                val name = info.displayName?.toString()?.trim()?.takeIf(String::isNotEmpty)
                val label = if (name != null) "SIM ${slot + 1} · $name" else "SIM ${slot + 1}"
                SimLine(
                    subscriptionId = info.subscriptionId,
                    slotIndex = slot,
                    label = label,
                    number = numberFor(context, info.subscriptionId),
                )
            }
    }

    fun labelFor(context: Context, subscriptionId: Int): String? =
        read(context).firstOrNull { it.subscriptionId == subscriptionId }?.label

    @Suppress("DEPRECATION")
    private fun numberFor(context: Context, subscriptionId: Int): String? = try {
        // The default SMS role grants READ_SMS, which is an accepted permission
        // for this legacy line-number API on current Android releases.
        context.getSystemService(TelephonyManager::class.java)
            ?.createForSubscriptionId(subscriptionId)
            ?.line1Number
            ?.trim()
            ?.takeIf(String::isNotEmpty)
    } catch (_: SecurityException) {
        null
    } catch (_: Exception) {
        null
    }
}
