package com.meamank.pixelsms.data.mms

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.io.IOException

internal enum class MmsPhase { NEW, DOWNLOADING, STORED, ACKNOWLEDGING, DONE, FAILED }

/** Transfer receipts only. Message content stays in the spool until committed, then in Telephony. */
internal data class MmsReceiveState(
    val phase: MmsPhase = MmsPhase.NEW,
    val token: String? = null,
    val startedAt: Long = 0,
    val result: Int? = null,
    val downloads: Int = 0,
    val acknowledgements: Int = 0,
    val messageUri: String? = null,
    val error: String? = null
)

internal class MmsReceiveStateStore(context: Context) {
    private val directory = File(context.noBackupFilesDir, "mms_receipts")

    fun read(id: String): MmsReceiveState = synchronized(lock) {
        val file = file(id)
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) {
            return@synchronized MmsReceiveState()
        }
        val json = JSONObject(file.readFully().toString(Charsets.UTF_8))
        MmsReceiveState(
            phase = MmsPhase.valueOf(json.getString("phase")),
            token = json.optionalString("token"), startedAt = json.optLong("startedAt"),
            result = if (json.has("result")) json.getInt("result") else null,
            downloads = json.optInt("downloads"), acknowledgements = json.optInt("acks"),
            messageUri = json.optionalString("messageUri"), error = json.optionalString("error")
        )
    }

    fun write(id: String, state: MmsReceiveState) = synchronized(lock) {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create MMS receipts")
        val json = JSONObject().apply {
            put("phase", state.phase.name); put("token", state.token)
            put("startedAt", state.startedAt); put("result", state.result)
            put("downloads", state.downloads); put("acks", state.acknowledgements)
            put("messageUri", state.messageUri); put("error", state.error)
        }
        val file = file(id)
        val output = file.startWrite()
        try {
            output.write(json.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(output)
        } catch (exception: Exception) { file.failWrite(output); throw exception }
    }

    fun recordResult(id: String, token: String, result: Int): Boolean = synchronized(lock) {
        val state = read(id)
        if (state.token != token || state.result != null ||
            state.phase !in listOf(MmsPhase.DOWNLOADING, MmsPhase.ACKNOWLEDGING)
        ) return@synchronized false
        write(id, state.copy(result = result))
        true
    }

    fun remove(id: String) = synchronized(lock) { file(id).delete() }

    private fun file(id: String): AtomicFile {
        require(id.matches(Regex("[0-9a-f]{64}")))
        return AtomicFile(File(directory, "$id.json"))
    }

    private fun JSONObject.optionalString(key: String) =
        if (has(key) && !isNull(key)) getString(key) else null

    companion object { private val lock = Any() }
}
