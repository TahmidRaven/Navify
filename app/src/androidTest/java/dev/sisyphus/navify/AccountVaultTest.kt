package dev.sisyphus.navify

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Only run through the owned-emulator runner; never installs on a user's phone. */
@RunWith(AndroidJUnit4::class)
class AccountVaultTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val vault = AccountVault(context)
    private val account = Account("https://music.example.test", "test-user", "dummy-test-password")

    @Before fun reset() { vault.clear() }
    @After fun cleanup() { vault.clear() }

    @Test fun encryptedLoginSurvivesVaultRecreationAndLogoutRevokesIt() {
        vault.save(account)
        val stored = context.getSharedPreferences("account-v1", Context.MODE_PRIVATE).all.values.joinToString()
        assertFalse("Preferences must not contain plaintext credentials", stored.contains(account.password))
        assertFalse("Preferences must not contain plaintext account details", stored.contains(account.username))
        assertEquals(account, AccountVault(context).load())
        vault.clear()
        assertNull(AccountVault(context).load())
    }

    @Test fun sessionOnlyRevokesPreviouslySavedLogin() {
        vault.save(account)
        val retained = applyLoginPersistence(account, LoginPersistence.SESSION_ONLY, vault::save, { vault.clear(); Unit })
        assertNull(retained)
        assertNull(AccountVault(context).load())
    }
}
