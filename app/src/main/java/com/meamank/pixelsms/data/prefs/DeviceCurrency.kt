package com.meamank.pixelsms.data.prefs

import android.content.Context
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.meamank.pixelsms.domain.model.CurrencyCatalog
import java.util.Currency
import java.util.Locale

/**
 * The device's HOME currency - the fallback amounts are read in when a
 * message names no currency (see
 * [com.meamank.pixelsms.domain.parser.CurrencyDetector]). The SIM's country
 * decides first (the bank texting the user is in the SIM's market), then any
 * SIM, then the network, then the device locale; a device that can say none
 * keeps the app's historic rupee default.
 *
 * This is ClearSMS's `DeviceCurrency` ported without its sender-region
 * bootstrap: the region reads live here and need no runtime permission.
 * Read once per process, like ClearSMS: a SIM swap is a restart-level event
 * and the Settings override exists for everything else.
 */
object DeviceCurrency {
    fun detect(context: Context): String = resolve(detectRegion(context), Locale.getDefault())

    /** Pure resolution so the precedence is unit-testable without a device. */
    fun resolve(
        simRegion: String?,
        locale: Locale,
    ): String =
        currencyOfRegion(simRegion)
            ?: currencyOfRegion(locale.country.takeIf { it.isNotBlank() })
            ?: CurrencyCatalog.INR_CODE

    /** ISO 4217 code of an ISO 3166 region, or null for an unknown / currency-less region. */
    fun currencyOfRegion(region: String?): String? {
        if (region.isNullOrBlank() || region.length != 2) return null
        return try {
            Currency.getInstance(Locale("", region.uppercase()))?.currencyCode
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** ISO 3166-1 alpha-2 of the best-known telephony region, or null. */
    fun detectRegion(context: Context): String? {
        val telephony = context.getSystemService(TelephonyManager::class.java) ?: return null
        return try {
            val forSmsSim =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    SubscriptionManager
                        .getDefaultSmsSubscriptionId()
                        .takeIf { it != SubscriptionManager.INVALID_SUBSCRIPTION_ID }
                        ?.let { telephony.createForSubscriptionId(it).simCountryIso }
                } else {
                    null
                }
            sequenceOf(forSmsSim, telephony.simCountryIso, telephony.networkCountryIso)
                .firstOrNull { !it.isNullOrBlank() }
                ?.uppercase()
                ?.takeIf { it.length == 2 }
        } catch (_: Exception) {
            null
        }
    }
}
