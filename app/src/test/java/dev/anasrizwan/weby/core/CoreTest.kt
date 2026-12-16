package dev.anasrizwan.weby.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpTest {
    @Test fun extractsSixDigitCode() {
        assertEquals("483920", Otp.extract("483920 is your verification code for ACME. Don't share it."))
    }

    @Test fun prefersSixDigitsOverOtherNumbers() {
        assertEquals("120394", Otp.extract("Your OTP for payment of Rs 4500 is 120394. Valid 10 min."))
    }

    @Test fun ignoresMessagesWithoutKeyword() {
        assertNull(Otp.extract("Your order 123456 has shipped."))
    }

    @Test fun ignoresMessagesWithoutDigits() {
        assertNull(Otp.extract("Your verification code will arrive shortly."))
    }

    @Test fun supportsFourDigitPin() {
        assertEquals("7731", Otp.extract("Use PIN 7731 to sign in."))
    }
}

class VersionsTest {
    @Test fun parsesTags() {
        assertEquals(10203, Versions.codeOf("v1.2.3"))
        assertEquals(100, Versions.codeOf("0.1.0"))
        assertEquals(20000, Versions.codeOf("v2.0.0-beta1"))
    }

    @Test fun rejectsNonVersionTags() {
        assertNull(Versions.codeOf("nightly"))
    }

    @Test fun ordersCorrectly() {
        assertTrue(Versions.codeOf("v0.10.0")!! > Versions.codeOf("v0.9.9")!!)
        assertTrue(Versions.codeOf("v1.0.0")!! > Versions.codeOf("v0.99.99")!!)
    }
}

class DataKeyTest {
    @Test fun differentFormatsShareKey() {
        assertEquals(DataStore.key("+91 98765-43210"), DataStore.key("09876543210"))
    }

    @Test fun shortCodesKeepTheirName() {
        assertEquals("hdfc-bk", DataStore.key("HDFC-BK"))
    }
}

class CrashTraceTest {
    @Test fun traceHasClassNamesButNeverMessages() {
        val e = IllegalStateException("secret message from 9876543210", RuntimeException("inner secret"))
        val t = dev.anasrizwan.weby.crash.CrashReporter.formatTrace(e)
        assertTrue(t.contains("java.lang.IllegalStateException"))
        assertTrue(t.contains("Caused by: java.lang.RuntimeException"))
        assertTrue(!t.contains("secret"))
        assertTrue(!t.contains("9876543210"))
    }
}
