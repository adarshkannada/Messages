package org.fossify.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpHelperTest {

    @Test
    fun standardOtp_isDetected() {
        assertEquals("482910", findOtpMatch("Your OTP is 482910. Do not share it with anyone.")?.code)
    }

    @Test
    fun googleFormatOtp_isDetected() {
        assertEquals("123456", findOtpMatch("G-123456 is your Google verification code.")?.code)
    }

    @Test
    fun decimalAmount_isNotDetectedAsOtp() {
        assertNull(findOtpMatch("Rs.1234.56 spent on your card ending 1234."))
    }

    @Test
    fun promoCodeOrBlank_returnsNull() {
        assertNull(findOtpMatch(""))
        assertNull(findOtpMatch("Use promo code 5050 to get 20% off your order!"))
    }
}
