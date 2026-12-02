package com.meamank.pixelsms.data.mms

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import com.meamank.pixelsms.data.sms.DefaultSmsAppChecker
import androidx.core.content.ContextCompat
import java.io.IOException

internal interface MmsTransport {
    fun download(id: String, token: String, notice: MmsNotice)
    fun acknowledge(id: String, token: String, notice: MmsNotice)
    fun readDownload(token: String): ByteArray
    fun release(token: String)
}

internal class AndroidMmsTransport(private val context: Context) : MmsTransport {
    override fun download(id: String, token: String, notice: MmsNotice) {
        requireAccess()
        val manager = manager(notice.subscriptionId)
        val uri = prepare(token, byteArrayOf())
        val location = if (manager.carrierConfigValues.getBoolean(SmsManager.MMS_CONFIG_APPEND_TRANSACTION_ID) &&
            notice.location.endsWith("=")
        ) notice.location + Uri.encode(MmsCodec.wireString(notice.transactionId)) else notice.location
        manager.downloadMultimediaMessage(context, location, uri, null, callback(id, token))
    }

    override fun acknowledge(id: String, token: String, notice: MmsNotice) {
        requireAccess()
        val manager = manager(notice.subscriptionId)
        val uri = prepare(token, MmsCodec.acknowledgement(context, notice))
        val location = if (manager.carrierConfigValues.getBoolean(SmsManager.MMS_CONFIG_NOTIFY_WAP_MMSC_ENABLED)) {
            notice.location
        } else null
        manager.sendMultimediaMessage(context, uri, location, null, callback(id, token))
    }

    override fun readDownload(token: String): ByteArray {
        val file = MmsTransferProvider.transferFile(context, token)
        if (file.length() !in 1..MmsCodec.MAX_DOWNLOAD_BYTES.toLong()) throw IOException("Invalid downloaded MMS size")
        return file.inputStream().use { input ->
            val bytes = input.readNBytesCompat(MmsCodec.MAX_DOWNLOAD_BYTES + 1)
            if (bytes.size > MmsCodec.MAX_DOWNLOAD_BYTES) throw IOException("Oversized downloaded MMS")
            bytes
        }
    }

    override fun release(token: String) {
        context.revokeUriPermission(MmsTransferProvider.uri(context, token),
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        PendingIntent.getBroadcast(context, 0, Intent(context, MmsTransferResultReceiver::class.java).apply {
            action = MmsTransferResultReceiver.ACTION_RESULT
            data = Uri.Builder().scheme("pixelsms-mms").authority("result").appendPath(token).build()
        }, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.cancel()
        MmsTransferProvider.transferFile(context, token).delete()
    }

    private fun prepare(token: String, bytes: ByteArray): Uri {
        val file = MmsTransferProvider.transferFile(context, token)
        if (!file.parentFile!!.isDirectory && !file.parentFile!!.mkdirs()) throw IOException("Cannot create MMS transfer")
        file.outputStream().use { it.write(bytes); it.fd.sync() }
        return MmsTransferProvider.uri(context, token)
    }

    private fun callback(id: String, token: String): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, MmsTransferResultReceiver::class.java).apply {
            action = MmsTransferResultReceiver.ACTION_RESULT
            data = Uri.Builder().scheme("pixelsms-mms").authority("result").appendPath(token).build()
            putExtra("id", id)
        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    @Suppress("DEPRECATION")
    private fun manager(subscriptionId: Int): SmsManager {
        require(subscriptionId in 0 until Int.MAX_VALUE)
        return if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java)
            .createForSubscriptionId(subscriptionId) else SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
    }

    private fun requireAccess() {
        if (!MmsAccess.canReceive(context)) throw SecurityException("MMS access unavailable")
    }
}

internal object MmsAccess {
    fun canReceive(context: Context): Boolean =
        DefaultSmsAppChecker.isDefault(context) &&
            listOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_MMS, Manifest.permission.SEND_SMS)
                .all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    fun canSend(context: Context): Boolean = canReceive(context)
}

private fun java.io.InputStream.readNBytesCompat(maximum: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (output.size() < maximum) {
        val count = read(buffer, 0, minOf(buffer.size, maximum - output.size()))
        if (count < 0) break
        if (count == 0) throw IOException("MMS stream made no progress")
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}
