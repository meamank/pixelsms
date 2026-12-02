package com.meamank.pixelsms.data.sms

import android.app.Notification
import android.content.*
import android.database.MatrixCursor
import android.net.Uri
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.meamank.pixelsms.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OtpNotificationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun otpHasCompactExpandedAndHeadsUpLayoutsAndPrivateLockScreen() {
        val notification = IncomingSmsNotifier(context).buildNotification(Uri.parse("content://sms/900000099"),
            "BANK-TEST", "495071 is OTP for your test login", 1000)
        assertEquals("495071", notification.extras.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals("OTP from BANK-TEST", notification.extras.getCharSequence(Notification.EXTRA_TEXT))
        assertNotNull(notification.contentView); assertNotNull(notification.bigContentView); assertNotNull(notification.headsUpContentView)
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertFalse(notification.publicVersion.extras.toString().contains("495071"))
        // OTP buttons live in the custom view so they render in the heads-up banner too.
        assertTrue(notification.actions.isNullOrEmpty())
        val uri = Uri.parse("content://sms/900000099")
        assertTrue(SmsNotificationActions.copyIntent(context, uri).isImmutable)
        assertTrue(SmsNotificationActions.markReadIntent(context, uri).isImmutable)
        assertTrue(SmsNotificationActions.deleteIntent(context, uri).isImmutable)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val view = notification.contentView.apply(context, FrameLayout(context))
            assertEquals("495071", view.findViewById<TextView>(R.id.otp_code).text.toString())
            assertNotNull(view.findViewById<View>(R.id.otp_copy))
            assertNotNull(view.findViewById<View>(R.id.otp_delete))
            val headsUp = notification.headsUpContentView.apply(context, FrameLayout(context))
            assertNotNull(headsUp.findViewById<View>(R.id.otp_copy))
            assertNotNull(headsUp.findViewById<View>(R.id.otp_delete))
        }
        val notifier = IncomingSmsNotifier(context)
        notifier.dismissMessage(uri)
        if (InstrumentationRegistry.getArguments().getString("otpPreview") == "true") {
            assertTrue(notifier.showIncomingMessage(uri, "BANK-TEST", "495071 is OTP for your test login", System.currentTimeMillis()))
            android.os.SystemClock.sleep(12_000)
        }
    }
    @Test fun actionsRejectOtherProvidersSentMessagesAndDeniedAccess() {
        val provider = FakeProvider(); val resolver = ContentResolver.wrap(provider)
        val uri = Uri.parse("content://sms/123")
        assertNull(SmsNotificationActions.readCode(resolver, uri) { false })
        assertNull(SmsNotificationActions.readCode(resolver, Uri.parse("content://evil/123")) { true })
        assertEquals(0, provider.queries)
        assertEquals("123456", SmsNotificationActions.readCode(resolver, uri) { true })

        // Delete works for ANY incoming SMS, not just an OTP message.
        provider.type = 2
        assertFalse(SmsNotificationActions.delete(resolver, uri) { true })
        provider.type = 1
        provider.body = "Account 123456 debited"
        assertTrue(SmsNotificationActions.delete(resolver, uri) { true })
        assertEquals(uri, provider.deleted)
        assertEquals("type = 1", provider.selection)

        // Mark as read touches only the incoming row.
        assertFalse(SmsNotificationActions.markRead(resolver, Uri.parse("content://evil/123")) { true })
        assertFalse(SmsNotificationActions.markRead(resolver, uri) { false })
        assertTrue(SmsNotificationActions.markRead(resolver, uri) { true })
        assertEquals("type = 1", provider.updatedSelection)
        assertEquals(1, provider.updatedValues?.getAsInteger("read"))
        assertEquals(1, provider.updatedValues?.getAsInteger("seen"))

        // MMS uses its inbox selection.
        assertTrue(SmsNotificationActions.delete(resolver, Uri.parse("content://mms/42")) { true })
        assertEquals("msg_box = 1", provider.selection)
    }
    @Test fun deliveryDecoderAcceptsStatusReportsAndRejectsMalformedPayloads() {
        // GSM SMS-STATUS-REPORT: SMSC, type, reference, recipient, two timestamps, status.
        val hex = "0002010b912120550521f3621170027400006211700274000000"
        val bytes = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        assertEquals(0, SmsDeliveredReceiver.decodeStatus(bytes, "3gpp"))
        bytes[bytes.lastIndex] = 32
        assertEquals(32, SmsDeliveredReceiver.decodeStatus(bytes, "3gpp"))
        bytes[bytes.lastIndex] = 64
        assertEquals(64, SmsDeliveredReceiver.decodeStatus(bytes, "3gpp"))
        assertNull(SmsDeliveredReceiver.decodeStatus(byteArrayOf(1, 2), "3gpp"))
        assertNull(SmsDeliveredReceiver.decodeStatus(bytes, "unrecognized"))
    }
    private class FakeProvider : ContentProvider() {
        var queries=0; var type=1; var body="OTP is 123456"; var deleted: Uri?=null; var selection: String?=null
        var updatedValues: ContentValues?=null; var updatedSelection: String?=null
        override fun onCreate()=true
        override fun getType(uri: Uri)="text/plain"
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): MatrixCursor {
            queries++
            val columns = projection?.toList() ?: listOf("body", "type")
            return MatrixCursor(columns.toTypedArray()).apply {
                addRow(columns.map { column -> if (column == "body") body else type }.toTypedArray())
            }
        }
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int { deleted=uri; this.selection=selection; return 1 }
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int {
            updatedValues=values; updatedSelection=selection; return 1
        }
        override fun insert(uri: Uri, values: ContentValues?): Uri?=null
    }
}
