package com.meamank.pixelsms.data.sms

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

/** Small, non-backed-up receipt files; never stores a recipient or message body. */
internal class SmsSendAttemptStore(private val directory: File) {
    constructor(context: Context) : this(File(context.noBackupFilesDir, "sms_send_attempts"))

    fun create(attempt: SmsSendAttempt) = synchronized(lock) {
        require(attempt.partCount > 0)
        require(validToken(attempt.token))
        check(!file(attempt.token).exists() && !backupFile(attempt.token).exists()) {
            "SMS attempt already exists"
        }
        write(attempt)
    }

    fun recordResult(token: String, partIndex: Int, resultCode: Int): SmsSendAttempt? =
        synchronized(lock) {
            if (!validToken(token)) return@synchronized null
            val attempt = read(token) ?: return@synchronized null
            if (partIndex !in 0 until attempt.partCount) return@synchronized null
            val updated = attempt.recordResult(partIndex, resultCode)
            write(updated)
            updated
        }

    fun recordDelivery(token: String, partIndex: Int, status: Int): SmsSendAttempt? = synchronized(lock) {
        if (!validToken(token) || status < 0) return@synchronized null
        val attempt = read(token) ?: return@synchronized null
        if (!attempt.deliveryRequested || partIndex !in 0 until attempt.partCount) return@synchronized null
        attempt.recordDelivery(partIndex, status).also(::write)
    }

    fun all(): List<SmsSendAttempt> = synchronized(lock) {
        directory.listFiles().orEmpty()
            .map { it.name.removeSuffix(".bak") }
            .filter { it.endsWith(".json") && validToken(it.removeSuffix(".json")) }
            .distinct()
            .mapNotNull { read(it.removeSuffix(".json")) }
    }

    fun remove(token: String) = synchronized(lock) {
        if (validToken(token)) AtomicFile(file(token)).delete()
    }

    private fun read(token: String): SmsSendAttempt? {
        val atomicFile = AtomicFile(file(token))
        if (!file(token).exists() && !backupFile(token).exists()) return null
        val json = JSONObject(atomicFile.readFully().toString(Charsets.UTF_8))
        val partCount = json.getInt("partCount")
        require(partCount > 0)
        val results = json.getJSONObject("partResults")
        val partResults = results.keys().asSequence().associate { key ->
            val index = key.toInt()
            require(index in 0 until partCount)
            index to results.getInt(key)
        }
        val delivery = json.optJSONObject("deliveryResults") ?: JSONObject()
        val deliveryResults = delivery.keys().asSequence().associate { key ->
            val index = key.toInt(); require(index in 0 until partCount)
            index to delivery.getInt(key).also { require(it >= 0) }
        }
        return SmsSendAttempt(token, json.getLong("messageId"), partCount, partResults,
            json.optBoolean("deliveryRequested", false), deliveryResults,
            json.optLong("createdAtMillis", System.currentTimeMillis()))
    }

    private fun write(attempt: SmsSendAttempt) {
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Unable to create SMS receipt directory")
        }
        val results = JSONObject().apply {
            attempt.partResults.forEach { (index, code) -> put(index.toString(), code) }
        }
        val json = JSONObject().apply {
            put("messageId", attempt.messageId)
            put("partCount", attempt.partCount)
            put("partResults", results)
            put("deliveryRequested", attempt.deliveryRequested)
            put("createdAtMillis", attempt.createdAtMillis)
            put("deliveryResults", JSONObject().apply {
                attempt.deliveryResults.forEach { (index, status) -> put(index.toString(), status) }
            })
        }
        val atomicFile = AtomicFile(file(attempt.token))
        val output = atomicFile.startWrite()
        try {
            output.write(json.toString().toByteArray(Charsets.UTF_8))
            atomicFile.finishWrite(output)
        } catch (exception: Exception) {
            atomicFile.failWrite(output)
            throw exception
        }
    }

    private fun file(token: String) = File(directory, "$token.json")
    private fun backupFile(token: String) = File(directory, "$token.json.bak")

    private fun validToken(token: String): Boolean = runCatching {
        UUID.fromString(token).toString() == token
    }.getOrDefault(false)

    private companion object {
        val lock = Any()
    }
}
