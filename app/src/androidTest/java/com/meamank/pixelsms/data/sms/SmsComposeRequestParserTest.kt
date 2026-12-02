package com.meamank.pixelsms.data.sms

import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmsComposeRequestParserTest {
    @Test
    fun supportsSmsAndSmstoWithoutLosingLeadingPlus() {
        for (scheme in listOf("sms", "smsto", "mms", "mmsto")) {
            val parsed = SmsComposeRequestParser.parse(
                request("$scheme:+12025550123?body=Hello%20there")
            )
            assertEquals(SmsComposeRequest("+12025550123", "Hello there"), parsed)
        }
    }

    @Test
    fun decodesEncodedRecipientAndBody() {
        assertEquals(
            SmsComposeRequest("+12025550123", "One + two\nNext line"),
            SmsComposeRequestParser.parse(
                request("smsto:%2B12025550123?body=One%20%2B%20two%0ANext%20line")
            )
        )
    }

    @Test
    fun explicitBodyExtraTakesPrecedence() {
        assertEquals(
            SmsComposeRequest("+12025550123", "Extra body"),
            SmsComposeRequestParser.parse(
                request("smsto:+12025550123?body=URI%20body")
                    .putExtra("sms_body", "Extra body")
            )
        )
    }

    @Test
    fun acceptsEmptyRecipientForEditableDraft() {
        assertEquals(
            SmsComposeRequest("", "Draft"),
            SmsComposeRequestParser.parse(request("smsto:").putExtra("sms_body", "Draft"))
        )
    }

    @Test
    fun acceptsFormattedAndMultipleRecipients() {
        assertEquals(
            SmsComposeRequest("+1 (202) 555-0123;+12025550124", ""),
            SmsComposeRequestParser.parse(
                request("smsto:%2B1%20(202)%20555-0123;%2B12025550124")
            )
        )
    }

    @Test
    fun rejectsUnsupportedActionsAndSchemes() {
        assertNull(SmsComposeRequestParser.parse(request("https://example.com")))
        assertNull(SmsComposeRequestParser.parse(request("https://example.com")))
        assertNull(
            SmsComposeRequestParser.parse(request("smsto:+12025550123").setAction(Intent.ACTION_VIEW))
        )
    }

    @Test
    fun rejectsMalformedRecipient() {
        assertNull(SmsComposeRequestParser.parse(request("smsto://example.com")))
        assertNull(SmsComposeRequestParser.parse(request("smsto:%2B1202%0A5550123")))
        assertNull(SmsComposeRequestParser.parse(request("smsto:+12025550123;")))
    }

    @Test
    fun rejectsWrongExtraType() {
        assertNull(
            SmsComposeRequestParser.parse(request("smsto:+12025550123").putExtra("sms_body", 12))
        )
    }

    @Test
    fun rejectsAttachmentsAndOversizedOrNullContainingBodies() {
        assertNull(
            SmsComposeRequestParser.parse(
                request("smsto:+12025550123").putExtra(Intent.EXTRA_STREAM, "content://untrusted/file")
            )
        )
        assertNull(
            SmsComposeRequestParser.parse(
                request("smsto:+12025550123").putExtra("sms_body", "x".repeat(16_001))
            )
        )
        assertNull(
            SmsComposeRequestParser.parse(request("smsto:+12025550123?body=Bad%00text"))
        )
    }

    private fun request(uri: String) = Intent(Intent.ACTION_SENDTO, Uri.parse(uri))
}
