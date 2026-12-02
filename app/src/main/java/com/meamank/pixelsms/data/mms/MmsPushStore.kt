package com.meamank.pixelsms.data.mms

import android.content.Context
import android.util.AtomicFile
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest

/** Temporary intake spool, excluded from backup. Call on an IO dispatcher.
 * Keep each envelope until its MMS has been committed to the Telephony provider.
 * This is not a second message database and must never be used as the inbox.
 */
internal class MmsPushStore(private val directory: File) {
    constructor(context: Context) : this(File(context.noBackupFilesDir, "mms_pushes"))

    /** Duplicate payloads on the same subscription retain their original receipt time. */
    fun enqueue(push: MmsPush): String = synchronized(lock) {
        push.validate()
        val id = identity(push)
        if (exists(id)) {
            read(id) // Verify existing data before reporting successful intake.
            return@synchronized id
        }
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Unable to create MMS intake directory")
        }
        val file = atomicFile(id)
        val output = file.startWrite()
        try {
            val stream = DataOutputStream(output)
            stream.writeInt(VERSION)
            stream.writeLong(push.receivedTimestampMillis)
            stream.writeInt(push.subscriptionId)
            stream.writeInt(push.transactionId)
            stream.writeInt(push.pduType)
            for (bytes in listOf(push.header, push.data)) {
                stream.writeInt(bytes.size)
                stream.write(bytes)
            }
            stream.flush()
            file.finishWrite(output)
        } catch (exception: Exception) {
            file.failWrite(output)
            throw exception
        }
        id
    }

    fun pendingIds(): List<String> = synchronized(lock) {
        directory.listFiles().orEmpty().map { it.name.removeSuffix(".bak") }
            .filter { it.endsWith(".push") }
            .map { it.removeSuffix(".push") }.filter { validId(it) }.distinct().sorted()
    }

    fun read(id: String): MmsPush? = synchronized(lock) {
        require(validId(id))
        if (!exists(id)) return@synchronized null
        DataInputStream(atomicFile(id).openRead()).use { stream ->
            if (stream.readInt() != VERSION) throw IOException("Unsupported MMS intake version")
            val receivedAt = stream.readLong()
            val subscriptionId = stream.readInt()
            val transactionId = stream.readInt()
            val pduType = stream.readInt()
            val header = readBytes(stream, MmsPush.MAX_HEADER_BYTES)
            val data = readBytes(stream, MmsPush.MAX_DATA_BYTES)
            if (stream.read() != -1) throw IOException("Unexpected MMS intake data")
            val push = MmsPush(transactionId, pduType, header, data, subscriptionId, receivedAt)
            try {
                push.validate()
                require(identity(push) == id)
            } catch (exception: IllegalArgumentException) {
                throw IOException("Invalid MMS intake record", exception)
            }
            push
        }
    }

    /** Only the downstream processor should remove a successfully committed item. */
    fun remove(id: String) = synchronized(lock) {
        require(validId(id))
        atomicFile(id).delete()
    }

    private fun readBytes(stream: DataInputStream, maximum: Int): ByteArray {
        val size = stream.readInt()
        if (size !in 0..maximum) throw IOException("Invalid MMS intake field size")
        return ByteArray(size).also { stream.readFully(it) }
    }

    private fun identity(push: MmsPush): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(ByteBuffer.allocate(4).putInt(push.subscriptionId).array())
        // WSP transaction IDs/headers can change on carrier redelivery; the MMS PDU is the identity.
        return digest.digest(push.data).joinToString("") { "%02x".format(it) }
    }

    private fun exists(id: String) =
        File(directory, "$id.push").exists() || File(directory, "$id.push.bak").exists()

    private fun atomicFile(id: String) = AtomicFile(File(directory, "$id.push"))
    private fun validId(id: String) = id.matches(Regex("[0-9a-f]{64}"))

    private companion object {
        const val VERSION = 1
        val lock = Any()
    }
}
