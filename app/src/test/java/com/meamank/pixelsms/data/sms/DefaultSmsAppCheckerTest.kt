package com.meamank.pixelsms.data.sms

import org.junit.Assert.*
import org.junit.Test

class DefaultSmsAppCheckerTest {
    @Test fun grantedRoleWorksWhenLegacyLookupCannotSeeThePackage() {
        assertTrue(DefaultSmsAppChecker.check(true, { true }, { error("Legacy discovery must not run") }))
    }
    @Test fun staleLegacyPackageCannotAuthorizeAnAppWithoutTheRole() {
        assertFalse(DefaultSmsAppChecker.check(true, { false }, { true }))
    }
    @Test fun legacyDevicesUseDefaultPackageComparison() {
        assertTrue(DefaultSmsAppChecker.check(false, { error("Role API is unavailable") }, { true }))
        assertFalse(DefaultSmsAppChecker.check(false, { error("Role API is unavailable") }, { false }))
    }
    @Test fun deniedRoleQueryFailsClosedWithoutLegacyFallback() {
        assertFalse(DefaultSmsAppChecker.check(true, { throw SecurityException() }, { true }))
    }
}
