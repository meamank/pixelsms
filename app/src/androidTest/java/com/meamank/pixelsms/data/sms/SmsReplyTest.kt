package com.meamank.pixelsms.data.sms

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.telephony.TelephonyManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** All positive send paths use an injected fake and never invoke SmsManager. */
@RunWith(AndroidJUnit4::class)
class SmsReplyTest {
    @Test
    @Suppress("DEPRECATION")
    fun serviceIsProtectedBySystemQuickReplyPermission() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = context.packageManager.getServiceInfo(
            ComponentName(context, RespondViaMessageService::class.java), 0
        )
        assertTrue(info.exported)
        assertEquals("android.permission.SEND_RESPOND_VIA_MESSAGE", info.permission)
    }

    @Test
    fun acceptsTextRepliesForAllDocumentedSchemes() {
        for (scheme in listOf("sms", "smsto", "mms", "mmsto")) {
            assertEquals(
                SmsReplyRequest(ADDRESS, BODY, null, false),
                SmsReplyRequestParser.parse(request("$scheme:$ADDRESS"))
            )
        }
    }

    @Test
    fun acceptsCharSequenceTextAndNumericSubscription() {
        val intent = request().putExtra(Intent.EXTRA_TEXT, StringBuilder(BODY) as CharSequence)
            .putExtra("subscription", 7L)
        assertEquals(SmsReplyRequest(ADDRESS, BODY, 7, false), SmsReplyRequestParser.parse(intent))
    }

    @Test
    fun rejectsWrongActionAndMultipleRecipients() {
        assertNull(SmsReplyRequestParser.parse(request().setAction(Intent.ACTION_SENDTO)))
        assertNull(SmsReplyRequestParser.parse(request("https://example.com")))
        assertNull(SmsReplyRequestParser.parse(request("smsto:$ADDRESS,+12025550124")))
        assertNull(SmsReplyRequestParser.parse(request("smsto:")))
    }

    @Test
    fun rejectsMissingOrBlankTextAndDoesNotUseUriBodyAsQuickReply() {
        assertNull(SmsReplyRequestParser.parse(request().apply { removeExtra(Intent.EXTRA_TEXT) }))
        assertNull(SmsReplyRequestParser.parse(request().putExtra(Intent.EXTRA_TEXT, "  ")))
        assertNull(
            SmsReplyRequestParser.parse(
                request("smsto:$ADDRESS?body=Unconfirmed").apply { removeExtra(Intent.EXTRA_TEXT) }
            )
        )
        assertNull(SmsReplyRequestParser.parse(request().putExtra(Intent.EXTRA_TEXT, 12)))
    }

    @Test
    fun rejectsMmsSubjectAttachmentsAndMalformedUiFlag() {
        assertNull(SmsReplyRequestParser.parse(request().putExtra(Intent.EXTRA_SUBJECT, "Subject")))
        assertNull(SmsReplyRequestParser.parse(request().putExtra(Intent.EXTRA_STREAM, "file")))
        assertNull(SmsReplyRequestParser.parse(request().putExtra("showUI", "true")))
    }

    @Test
    fun rejectsMalformedSubscriptionInsteadOfChoosingAnotherSim() {
        assertNull(SmsReplyRequestParser.parse(request().putExtra("subscription", "7")))
        assertNull(SmsReplyRequestParser.parse(request().putExtra("subscription", -2)))
        assertNull(SmsReplyRequestParser.parse(request().putExtra("subscription", Long.MAX_VALUE)))
        assertEquals(null, SmsReplyRequestParser.parse(request().putExtra("subscription", -1))?.subscriptionId)
    }

    @Test
    fun explicitSubscriptionWinsOverDefault() = runBlocking {
        var submittedSubscription = -1
        val processor = SmsReplyProcessor(
            defaultSubscriptionId = { error("Default SIM must not be read") },
            sendMessage = { address, body, subscriptionId ->
                assertEquals(ADDRESS, address)
                assertEquals(BODY, body)
                submittedSubscription = subscriptionId
                MESSAGE_URI
            }
        )
        val outcome = processor.process(SmsReplyRequest(ADDRESS, BODY, 7, false))
        assertEquals(7, submittedSubscription)
        assertEquals(SmsReplyOutcome.Submitted(MESSAGE_URI), outcome)
    }

    @Test
    fun fallsBackOnlyToConfiguredDefaultSubscription() = runBlocking {
        var submittedSubscription = -1
        val processor = SmsReplyProcessor(
            defaultSubscriptionId = { 8 },
            sendMessage = { _, _, subscriptionId ->
                submittedSubscription = subscriptionId
                MESSAGE_URI
            }
        )
        processor.process(SmsReplyRequest(ADDRESS, BODY, null, false))
        assertEquals(8, submittedSubscription)
    }

    @Test
    fun noDefaultSubscriptionDoesNotSubmit() {
        var submitted = false
        val processor = SmsReplyProcessor(
            defaultSubscriptionId = { -1 },
            sendMessage = { _, _, _ -> submitted = true; MESSAGE_URI }
        )
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { processor.process(SmsReplyRequest(ADDRESS, BODY, null, false)) }
        }
        assertFalse(submitted)
    }

    @Test
    fun showUiReturnsDraftWithoutChoosingSimOrSending() = runBlocking {
        val processor = SmsReplyProcessor(
            defaultSubscriptionId = { error("Must not select SIM for a draft") },
            sendMessage = { _, _, _ -> error("Must not send when UI was requested") }
        )
        assertEquals(
            SmsReplyOutcome.OpenDraft(SmsComposeRequest(ADDRESS, BODY)),
            processor.process(SmsReplyRequest(ADDRESS, BODY, null, true))
        )
    }

    @Test
    fun senderPermissionFailureIsNotReportedAsSubmitted() {
        val processor = SmsReplyProcessor(
            defaultSubscriptionId = { 1 },
            sendMessage = { _, _, _ -> throw SecurityException("Synthetic denied access") }
        )
        assertThrows(SecurityException::class.java) {
            runBlocking { processor.process(SmsReplyRequest(ADDRESS, BODY, null, false)) }
        }
    }

    private fun request(uri: String = "smsto:$ADDRESS") =
        Intent(TelephonyManager.ACTION_RESPOND_VIA_MESSAGE, Uri.parse(uri))
            .putExtra(Intent.EXTRA_TEXT, BODY)

    private companion object {
        const val ADDRESS = "+12025550123"
        const val BODY = "Synthetic quick reply"
        val MESSAGE_URI: Uri = Uri.parse("content://sms/900000001")
    }
}
