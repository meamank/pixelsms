package com.meamank.pixelsms.ui.messages

import org.junit.Assert.*
import org.junit.Test

class OtpExtractorTest {
    @Test fun extractsOnlyContextualCodes() {
        assertEquals("482916", OtpExtractor.extract("482916 is your verification code for Google Pay."))
        assertEquals("123456", OtpExtractor.extract("Your OTP is 123456. Do not share."))
        assertEquals("0042", OtpExtractor.extract("Security code: 0042"))
        assertEquals("662244", OtpExtractor.extract("662244 is your Amazon OTP. Valid for 5 minutes."))
        assertEquals("123456", OtpExtractor.extract("Use 123456 as your Amazon OTP."))
        assertEquals("123456", OtpExtractor.extract("Your Amazon OTP is 123456."))
        assertNull(OtpExtractor.extract("Rs.2450 spent on card 4821. Balance 47550."))
        assertNull(OtpExtractor.extract("Your account number is 12345678"))
        assertNull(OtpExtractor.extract("OTP is 1234567890123"))
    }
}
