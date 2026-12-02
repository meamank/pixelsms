package com.meamank.pixelsms.data.sms

import android.app.role.RoleManager
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Reads role state only; never changes defaults or accesses message contents. */
@RunWith(AndroidJUnit4::class)
class DefaultSmsAppCheckerDeviceTest {
    @Test fun onboardingAndBackendAgreeWithAndroidSmsRole() {
        if (Build.VERSION.SDK_INT < 29) return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val held = context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_SMS)
        assertEquals(held, DefaultSmsAppChecker.isDefault(context))
        assertEquals(held, SmsAccessChecker(context).checkAccess().isDefaultSmsApp)
    }
}
