package dev.sisyphus.navify

/** Destroy the decryption key even if removing its ciphertext fails. */
internal fun revokeSavedCredentials(eraseCiphertext: () -> Boolean, eraseKey: () -> Unit): Boolean {
    return try { eraseCiphertext() } finally { eraseKey() }
}
