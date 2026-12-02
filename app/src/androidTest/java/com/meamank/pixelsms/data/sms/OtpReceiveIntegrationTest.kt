package com.meamank.pixelsms.data.sms

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.provider.Telephony
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.meamank.pixelsms.MainActivity
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Opt-in, emulator-only test. A single exact synthetic SMS is injected separately by the harness. */
@RunWith(AndroidJUnit4::class)
class OtpReceiveIntegrationTest {
    @Test fun incomingOtpCanBeCopiedThroughFocusedActivityAndDeletedThroughItsNotificationAction() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("otpIntegration") == "true" && Build.MODEL.startsWith("sdk_gphone"))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assertTrue(SmsAccessChecker(context).checkAccess().canReadMessages)
        val id = context.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf("_id"),
            "body = ? AND type = 1", arrayOf("PixelSMS emulator test OTP is 123456"), null)!!.use {
            assertEquals("Expected one synthetic OTP message", 1, it.count)
            it.moveToFirst(); it.getLong(0)
        }
        val uri = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, id)
        val foreground = instrumentation.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        instrumentation.waitForIdleSync()
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val previous = clipboard.primaryClip
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText("Test", "before-otp"))
            SmsNotificationActions.copyIntent(context, uri).send()
            val copyDeadline = SystemClock.elapsedRealtime() + 5000
            var copied = false
            do {
                instrumentation.waitForIdleSync()
                copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString() == "123456"
                if (!copied) SystemClock.sleep(100)
            } while (!copied && SystemClock.elapsedRealtime() < copyDeadline)
            assertTrue("The focused copy activity did not copy the OTP", copied)
            SmsNotificationActions.deleteIntent(context, uri).send()
            val deleteDeadline = SystemClock.elapsedRealtime() + 5000
            var remaining: Int
            do {
                remaining = context.contentResolver.query(uri, arrayOf("_id"), null, null, null)!!.use { it.count }
                if (remaining != 0) SystemClock.sleep(100)
            } while (remaining != 0 && SystemClock.elapsedRealtime() < deleteDeadline)
            assertEquals("The OTP notification action did not delete its SMS", 0, remaining)
        } finally {
            if (previous != null) clipboard.setPrimaryClip(previous)
            else if (Build.VERSION.SDK_INT >= 28) clipboard.clearPrimaryClip()
            instrumentation.runOnMainSync { foreground.finish() }
        }
    }
}
