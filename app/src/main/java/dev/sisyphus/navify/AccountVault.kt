package dev.sisyphus.navify

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/** App-private ciphertext, authenticated encryption, and a device-bound key. */
class AccountVault(context: Context) {
    private val preferences = context.getSharedPreferences("account-v1", Context.MODE_PRIVATE)
    private val alias = "navify.account.v1"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).build())
        }.generateKey()
    }

    fun save(account: Account) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val json = JSONObject().put("server", account.server).put("username", account.username).put("password", account.password)
        val bytes = cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        check(preferences.edit()
            .putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("ciphertext", Base64.encodeToString(bytes, Base64.NO_WRAP)).commit()) { "Could not save the encrypted login." }
    }

    fun load(): Account? {
        val iv = preferences.getString("iv", null) ?: return null
        val ciphertext = preferences.getString("ciphertext", null) ?: return null
        return try {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existingKey = store.getKey(alias, null) as? SecretKey ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, existingKey, GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            }
            val json = JSONObject(String(cipher.doFinal(Base64.decode(ciphertext, Base64.NO_WRAP)), Charsets.UTF_8))
            Account(json.getString("server"), json.getString("username"), json.getString("password"))
        } catch (_: Exception) {
            clear()
            null
        }
    }

    fun clear(): Boolean = revokeSavedCredentials(
        eraseCiphertext = { preferences.edit().clear().commit() },
        eraseKey = {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (store.containsAlias(alias)) store.deleteEntry(alias)
            check(!store.containsAlias(alias)) { "Could not revoke the saved login key." }
        },
    )
}
