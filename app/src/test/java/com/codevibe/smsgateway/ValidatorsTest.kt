package com.codevibe.smsgateway

import com.codevibe.smsgateway.core.Validators
import com.codevibe.smsgateway.data.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidatorsTest {
    @Test fun e164() {
        assertTrue(Validators.isE164("+919876543210"))
        assertFalse(Validators.isE164("9876543210"))
        assertFalse(Validators.isE164("+0123456789"))
        assertFalse(Validators.isE164("+91 98765 43210"))
        assertFalse(Validators.isE164("+12345"))
    }

    @Test fun last4() {
        assertEquals("3210", Validators.last4("+919876543210"))
        assertEquals("--12", Validators.last4("12"))
    }

    @Test fun serverUrl() {
        assertEquals("https://example.com/", Validators.normalizeServerUrl(" https://example.com "))
        assertEquals("https://example.com/api/", Validators.normalizeServerUrl("https://example.com/api/"))
        assertNull(Validators.normalizeServerUrl("http://example.com"))
        assertNull(Validators.normalizeServerUrl("example.com"))
        assertNull(Validators.normalizeServerUrl("https://"))
    }

    @Test fun statusOnlyMovesForward() {
        assertTrue(Status.rank(Status.SENT) > Status.rank(Status.SENDING))
        assertTrue(Status.rank(Status.DELIVERED) > Status.rank(Status.SENT))
        assertEquals(Status.rank(Status.FAILED), Status.rank(Status.DELIVERED))
    }
}
