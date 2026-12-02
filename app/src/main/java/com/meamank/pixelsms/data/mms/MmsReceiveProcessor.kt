package com.meamank.pixelsms.data.mms

import android.app.Activity
import android.net.Uri
import com.meamank.pixelsms.mmslib.pdu.*
import java.io.IOException
import java.util.UUID

/** One small, restartable state-machine step. No worker waits for a carrier callback. */
internal class MmsReceiveProcessor(
    private val pushes: MmsPushStore,
    private val states: MmsReceiveStateStore,
    private val inbox: MmsInboxStore,
    private val transport: MmsTransport,
    private val canReceive: () -> Boolean,
    private val notify: (String, Uri?, MmsNotice?, Boolean) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
    private val isBlocked: (String?) -> Boolean = { false },
) {
    /** True requests a retry while awaiting a transfer or another recoverable step. */
    fun process(id: String): Boolean {
        if (!canReceive()) return true
        val push = pushes.read(id) ?: return false
        var state = states.read(id)
        if (state.phase == MmsPhase.FAILED) return false
        if (state.phase == MmsPhase.DONE) { finish(id, state); return false }
        val pdu = try { MmsCodec.decode(push.data, push.receivedTimestampMillis) }
            catch (_: IOException) { return fail(id, state, null, "invalid-pdu") }
        if (pdu is DeliveryInd || pdu is ReadOrigInd) {
            inbox.saveReport(pdu, push.subscriptionId)
            states.write(id, state.copy(phase = MmsPhase.DONE))
            finish(id, state)
            return false
        }
        if (pdu !is NotificationInd) return fail(id, state, null, "unsupported-pdu")
        val notice = try { MmsCodec.notice(push, pdu) }
            catch (_: IOException) { return fail(id, state, null, "invalid-notification") }
        if (isBlocked(notice.sender)) {
            // Blocked senders are discarded without a provider row or notification.
            finish(id, state)
            return false
        }
        val uri = state.messageUri?.let(Uri::parse) ?: inbox.ensureNotification(notice)
        if (state.messageUri == null) {
            state = state.copy(messageUri = uri.toString())
            states.write(id, state)
            notify(id, uri, notice, false)
        }
        if (!canReceive()) return true
        // A crash after the provider commit must never write attachments or insert a row again.
        if (state.phase in listOf(MmsPhase.NEW, MmsPhase.DOWNLOADING) && inbox.isRetrieved(uri)) {
            val oldToken = state.token
            state = state.copy(phase = MmsPhase.STORED, token = null, result = null)
            states.write(id, state)
            oldToken?.let(transport::release)
        }
        if (state.phase in listOf(MmsPhase.NEW, MmsPhase.DOWNLOADING) && state.result != Activity.RESULT_OK) {
            if (notice.expiresAtSeconds <= now() / 1000) return fail(id, state, notice, "expired")
            if (notice.messageSize > MmsCodec.MAX_DOWNLOAD_BYTES) return fail(id, state, notice, "too-large")
        }
        if (notice.subscriptionId !in 0 until Int.MAX_VALUE) return fail(id, state, notice, "missing-sim")
        when (state.phase) {
            MmsPhase.NEW -> {
                if (state.downloads >= MAX_DOWNLOADS) return fail(id, state, notice, "download-failed")
                val next = state.copy(phase = MmsPhase.DOWNLOADING, token = UUID.randomUUID().toString(),
                    startedAt = now(), result = null, downloads = state.downloads + 1)
                states.write(id, next)
                try { transport.download(id, requireNotNull(next.token), notice) }
                catch (_: Exception) { states.recordResult(id, requireNotNull(next.token), TRANSFER_ERROR) }
                return true
            }
            MmsPhase.DOWNLOADING -> {
                if (state.result == Activity.RESULT_OK) {
                    val message = try { MmsCodec.decode(transport.readDownload(requireNotNull(state.token)), notice.receivedAt) }
                        catch (_: IOException) { return retryDownload(id, state, notice) }
                    if (message !is RetrieveConf || message.retrieveStatus !in listOf(0, PduHeaders.RETRIEVE_STATUS_OK)) {
                        return retryDownload(id, state, notice)
                    }
                    inbox.saveRetrieved(uri, notice, message)
                    states.write(id, state.copy(phase = MmsPhase.STORED, token = null, result = null))
                    transport.release(requireNotNull(state.token))
                    notify(id, uri, notice, true)
                    return true
                }
                if (state.result != null || now() - state.startedAt >= TRANSFER_TIMEOUT) {
                    return retryDownload(id, state, notice)
                }
                return true
            }
            MmsPhase.STORED -> {
                if (state.acknowledgements >= MAX_ACKS) return fail(id, state, notice, "acknowledgement-failed")
                val next = state.copy(phase = MmsPhase.ACKNOWLEDGING, token = UUID.randomUUID().toString(),
                    startedAt = now(), result = null, acknowledgements = state.acknowledgements + 1)
                states.write(id, next)
                try { transport.acknowledge(id, requireNotNull(next.token), notice) }
                catch (_: Exception) { states.recordResult(id, requireNotNull(next.token), TRANSFER_ERROR) }
                return true
            }
            MmsPhase.ACKNOWLEDGING -> {
                if (state.result == Activity.RESULT_OK) {
                    states.write(id, state.copy(phase = MmsPhase.DONE))
                    finish(id, state)
                    return false
                }
                if (state.result != null || now() - state.startedAt >= TRANSFER_TIMEOUT) {
                    states.write(id, state.copy(phase = MmsPhase.STORED, token = null, result = null))
                    state.token?.let(transport::release)
                }
                return true
            }
            else -> return false
        }
    }

    private fun retryDownload(id: String, state: MmsReceiveState, notice: MmsNotice): Boolean {
        if (state.downloads >= MAX_DOWNLOADS) return fail(id, state, notice, "download-failed")
        states.write(id, state.copy(phase = MmsPhase.NEW, token = null, result = null))
        state.token?.let(transport::release)
        return true
    }

    private fun fail(id: String, state: MmsReceiveState, notice: MmsNotice?, error: String): Boolean {
        states.write(id, state.copy(phase = MmsPhase.FAILED, token = null, result = null, error = error))
        state.token?.let(transport::release)
        val uri = state.messageUri?.let(Uri::parse)
        if (uri != null && !inbox.isRetrieved(uri)) {
            inbox.markDownloadFailed(uri)
            notify(id, uri, notice, false)
        } else if (uri == null) notify(id, null, notice, false)
        return false // Retain the raw envelope and reason for an explicit retry.
    }

    private fun finish(id: String, state: MmsReceiveState) {
        state.token?.let(transport::release)
        pushes.remove(id)
        states.remove(id)
    }

    companion object {
        const val TRANSFER_TIMEOUT = 10 * 60 * 1000L
        const val MAX_DOWNLOADS = 4
        const val MAX_ACKS = 3
        private const val TRANSFER_ERROR = 1
    }
}
