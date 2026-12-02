package com.meamank.pixelsms.data.sms

import android.Manifest
import android.app.Notification
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.meamank.pixelsms.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IncomingSmsNotifierTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun lockScreenVersionDoesNotExposeSenderOrBody() {
        val notification = IncomingSmsNotifier(context).buildNotification(
            messageUri = Uri.parse("content://sms/900000001"),
            address = "Sample sender",
            body = "Test verification code 123456",
            receivedTimestampMillis = 1_000L
        )

        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals("123456", notification.extras.getCharSequence(Notification.EXTRA_TITLE))
        assertEquals(
            "OTP from Sample sender",
            notification.extras.getCharSequence(Notification.EXTRA_TEXT)
        )

        val publicVersion = notification.publicVersion
        assertNotNull(publicVersion)
        assertEquals(
            context.getString(R.string.app_name),
            publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE)
        )
        assertEquals(
            context.getString(R.string.sms_notification_new_message),
            publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT)
        )
        assertNull(publicVersion.extras.getCharSequence(Notification.EXTRA_BIG_TEXT))

        assertNotNull(notification.contentIntent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            assertTrue(notification.contentIntent.isImmutable)
        }
    }

    @Test
    fun differentMessagesHaveDistinctTapIntents() {
        val notifier = IncomingSmsNotifier(context)
        val first = notifier.buildNotification(
            Uri.parse("content://sms/900000001"), "Sample", "First", 1_000L
        )
        val second = notifier.buildNotification(
            Uri.parse("content://sms/900000002"), "Sample", "Second", 2_000L
        )

        assertNotEquals(first.contentIntent, second.contentIntent)
        assertEquals(1_000L, first.`when`)
        assertEquals(2_000L, second.`when`)
    }

    @Test
    fun notificationOffersMarkReadDeleteAndCopyForOtp() {
        val notifier = IncomingSmsNotifier(context)
        val plain =
            notifier.buildNotification(
                Uri.parse("content://sms/900000010"), "Sample", "Hello", 1_000L,
            )
        assertEquals(
            listOf(
                context.getString(R.string.sms_notification_mark_read),
                context.getString(R.string.sms_notification_delete),
            ),
            plain.actions.map { it.title.toString() },
        )
        val otp =
            notifier.buildNotification(
                Uri.parse("content://sms/900000011"), "Sample", "OTP is 123456", 1_000L,
            )
        // OTP actions are custom buttons inside the heads-up/shade layout.
        assertTrue(otp.actions.isNullOrEmpty())
    }

    @Test
    fun deniedNotificationPermissionSkipsPosting() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        assumeTrue(
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
        )

        assertFalse(
            IncomingSmsNotifier(context).showIncomingMessage(
                Uri.parse("content://sms/900000003"), "Sample", "Not posted", 3_000L
            )
        )
    }
}
