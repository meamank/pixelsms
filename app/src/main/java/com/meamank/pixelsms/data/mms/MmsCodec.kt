package com.meamank.pixelsms.data.mms

import android.content.Context
import android.net.Uri
import com.meamank.pixelsms.mmslib.pdu.*
import java.io.IOException

internal object MmsCodec {
    const val MAX_DOWNLOAD_BYTES = 10 * 1024 * 1024

    fun decode(data: ByteArray, receivedAt: Long): GenericPdu {
        if (data.isEmpty() || data.size > MAX_DOWNLOAD_BYTES) throw IOException("Invalid MMS size")
        return try {
            PduParser(data, true, receivedAt / 1000).parse()
                ?: throw IOException("Invalid MMS PDU")
        } catch (exception: RuntimeException) {
            throw IOException("Malformed MMS PDU", exception)
        } catch (exception: AssertionError) {
            // The AOSP codec uses assertions for malformed/truncated input in debug builds.
            throw IOException("Malformed MMS PDU", exception)
        }
    }

    fun notice(push: MmsPush, pdu: NotificationInd): MmsNotice {
        val location = wireString(pdu.contentLocation) ?: throw IOException("Missing MMS location")
        val uri = Uri.parse(location)
        if (uri.scheme !in listOf("http", "https") || uri.host.isNullOrEmpty() ||
            uri.userInfo != null || uri.fragment != null || location.any { it.code <= 32 } ||
            location.length > 8192
        ) throw IOException("Invalid MMS location")
        val transaction = pdu.transactionId ?: throw IOException("Missing MMS transaction")
        if (transaction.isEmpty() || transaction.size > 1024) throw IOException("Invalid MMS transaction")
        if (pdu.messageSize < 0 || pdu.expiry < 0) throw IOException("Invalid MMS metadata")
        return MmsNotice(
            location, transaction, pdu.mmsVersion, address(pdu.from), pdu.subject,
            pdu.expiry, pdu.messageSize, push.subscriptionId, push.receivedTimestampMillis
        )
    }

    fun acknowledgement(context: Context, notice: MmsNotice): ByteArray =
        PduComposer(context, NotifyRespInd(
            notice.version, notice.transactionId, PduHeaders.STATUS_RETRIEVED
        ).apply { reportAllowed = PduHeaders.VALUE_NO }).make()
            ?: throw IOException("Unable to compose MMS acknowledgement")

    fun address(value: EncodedStringValue?): String? = value?.string
        ?.substringBefore("/TYPE=")?.trim()?.takeIf { it.isNotEmpty() && it != "insert-address-token" }

    // Provider byte-valued headers use ISO-8859-1, not the device's default character set.
    fun wireString(value: ByteArray?): String? = value?.toString(Charsets.ISO_8859_1)
}

internal data class MmsNotice(
    val location: String,
    val transactionId: ByteArray,
    val version: Int,
    val sender: String?,
    val subject: EncodedStringValue?,
    val expiresAtSeconds: Long,
    val messageSize: Long,
    val subscriptionId: Int,
    val receivedAt: Long
)
