package dev.sisyphus.navify

internal enum class LoginPersistence { SAVE, SESSION_ONLY, RESTORE }

/** Applied only after successful authentication, under the ViewModel's vault lock. */
internal fun applyLoginPersistence(
    account: Account,
    mode: LoginPersistence,
    save: (Account) -> Unit,
    clear: () -> Unit,
): Account? = when (mode) {
    LoginPersistence.SAVE -> { save(account); account }
    LoginPersistence.SESSION_ONLY -> { clear(); null }
    LoginPersistence.RESTORE -> account
}
