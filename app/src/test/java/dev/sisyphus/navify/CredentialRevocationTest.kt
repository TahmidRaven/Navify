package dev.sisyphus.navify

import org.junit.Assert.*
import org.junit.Test

class CredentialRevocationTest {
    @Test fun `failed preference commits still destroy the decryption key`() {
        var destroyed = false
        val removed = revokeSavedCredentials({ false }, { destroyed = true })
        assertFalse(removed)
        assertTrue(destroyed)
    }

    @Test fun `key is destroyed even if preference erasure throws`() {
        var destroyed = false
        try {
            revokeSavedCredentials({ throw IllegalStateException("write failed") }, { destroyed = true })
            fail("Expected failed storage cleanup")
        } catch (_: IllegalStateException) { }
        assertTrue(destroyed)
    }

    @Test fun `key revocation failures cannot be reported as a successful logout`() {
        try {
            revokeSavedCredentials({ true }, { throw IllegalStateException("key deletion failed") })
            fail("Expected revocation error")
        } catch (error: IllegalStateException) { assertEquals("key deletion failed", error.message) }
    }
}
