package dev.sisyphus.navify

import org.junit.Assert.*
import org.junit.Test

class LoginPersistenceTest {
    private val account = Account("https://music.example.test", "test-user", "dummy-test-password")

    @Test fun `saving is explicit and keeps the account for reconnect`() {
        var stored: Account? = null
        val saved = applyLoginPersistence(account, LoginPersistence.SAVE, { stored = it }, { fail("Must not clear") })
        assertEquals(account, stored)
        assertEquals(account, saved)
    }

    @Test fun `session only clears any old saved login and retains nothing`() {
        var cleared = false
        val saved = applyLoginPersistence(account, LoginPersistence.SESSION_ONLY,
            { fail("Session-only must not save") }, { cleared = true })
        assertTrue(cleared)
        assertNull(saved)
    }

    @Test fun `restoring never writes or erases the vault`() {
        assertEquals(account, applyLoginPersistence(account, LoginPersistence.RESTORE,
            { fail("Restore must not save") }, { fail("Restore must not clear") }))
    }

    @Test fun `storage failures cannot be reported as a saved login`() {
        try {
            applyLoginPersistence(account, LoginPersistence.SAVE,
                { throw IllegalStateException("storage unavailable") }, {})
            fail("Expected storage error")
        } catch (_: IllegalStateException) { }
    }

    @Test fun `session only fails closed if revoking old login fails`() {
        try {
            applyLoginPersistence(account, LoginPersistence.SESSION_ONLY, {},
                { throw IllegalStateException("key revocation failed") })
            fail("Expected revocation error")
        } catch (_: IllegalStateException) { }
    }
}
