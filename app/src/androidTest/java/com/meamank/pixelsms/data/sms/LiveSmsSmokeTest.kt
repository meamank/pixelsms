package com.meamank.pixelsms.data.sms

import android.provider.Telephony
import android.os.SystemClock
import com.meamank.pixelsms.data.messages.TelephonyMessageRepository
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.last
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Opt-in probe of our one explicitly authorized UI test SMS. Never sends or changes messages. */
@RunWith(AndroidJUnit4::class)
class LiveSmsSmokeTest {
    @Test fun authorizedUiTestSmsReachedSentState() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("verifyTestSms") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(SmsAccessChecker(context).checkAccess().canReadMessages)
        val cutoff = System.currentTimeMillis() - 30 * 60 * 1000
        val deadline = SystemClock.elapsedRealtime() + 15_000
        var sent = false
        var failed = false
        do {
            context.contentResolver.query(Telephony.Sms.CONTENT_URI, arrayOf("type"),
                "address = ? AND body = ? AND date >= ? AND type != 1",
                arrayOf("9798019866", "PixelSMS SMS sending verification test.", cutoff.toString()), "date DESC")!!.use {
                if (it.moveToFirst()) {
                    sent = it.getInt(0) == Telephony.Sms.MESSAGE_TYPE_SENT
                    failed = it.getInt(0) == Telephony.Sms.MESSAGE_TYPE_FAILED
                }
            }
            if (!sent && !failed) SystemClock.sleep(250)
        } while (!sent && !failed && SystemClock.elapsedRealtime() < deadline)
        assertFalse("The test SMS has a failed radio result", failed)
        assertTrue("The test SMS did not reach sent state", sent)
        val started = SystemClock.elapsedRealtime()
        val results = runBlocking {
            TelephonyMessageRepository(context).searchMessages("PixelSMS SMS sending verification test.").last()
        }
        assertTrue("The provider search did not find the authorized test SMS", results.any {
            it.snippet == "PixelSMS SMS sending verification test."
        })
        println("Native message search completed in ${SystemClock.elapsedRealtime() - started} ms")
    }
}
