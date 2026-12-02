package com.meamank.pixelsms.data.sms

import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.meamank.pixelsms.core.util.MessageClipboard
import kotlinx.coroutines.*

/** A focused activity is required for reliable clipboard access on modern Android. */
class OtpCopyActivity : ComponentActivity() {
    private var started = false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (intent.action != SmsNotificationActions.COPY_OTP || intent.data == null) finish()
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || started || isFinishing) return
        started = true
        val uri = intent.data ?: return finish()
        lifecycleScope.launch {
            val code = withContext(Dispatchers.IO) {
                try { SmsNotificationActions.readCode(contentResolver, uri) {
                    SmsAccessChecker(this@OtpCopyActivity).checkAccess().canReadMessages
                } } catch (_: Exception) { null }
            }
            if (code != null) {
                MessageClipboard.copy(this@OtpCopyActivity, "Verification code", code)
                Toast.makeText(this@OtpCopyActivity, "Code copied", Toast.LENGTH_SHORT).show()
            } else Toast.makeText(this@OtpCopyActivity, "Code unavailable. Open PixelSMS to check SMS access.", Toast.LENGTH_SHORT).show()
            // Remove the standalone transparent task as well as the activity so
            // no empty PixelSMS task is left behind in Recents.
            finishAndRemoveTask()
        }
    }
}
