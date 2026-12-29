package com.cadentelite.cadence.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.cadentelite.cadence.yt.Account
import com.cadentelite.cadence.yt.CookieSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The Google session. Cookies are encrypted with a key that never leaves the Android Keystore,
 * and the preference file is excluded from backups.
 */
class Session(context: Context) : CookieSource {
    private val prefs = context.getSharedPreferences("secure_session", Context.MODE_PRIVATE)

    @Volatile private var cached: String? = load()

    private val accountState = MutableStateFlow(
        if (cached == null) {
            null
        } else {
            Account(prefs.getString("name", "Google account")!!, prefs.getString("email", "")!!, prefs.getString("avatar", null), prefs.getString("handle", "").orEmpty())
        },
    )
    val account: StateFlow<Account?> = accountState

    override fun cookie(): String? = cached

    fun save(cookie: String) {
        cached = cookie
        runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val data = cipher.iv + cipher.doFinal(cookie.toByteArray())
            prefs.edit().putString("cookie", Base64.encodeToString(data, Base64.NO_WRAP)).apply()
        }
        if (accountState.value == null) accountState.value = Account("Google account", "", null)
    }

    fun setAccount(account: Account) {
        accountState.value = account
        prefs.edit().putString("name", account.name).putString("email", account.email)
            .putString("avatar", account.avatar).putString("handle", account.handle).apply()
    }

    fun signOut() {
        cached = null
        accountState.value = null
        prefs.edit().clear().apply()
    }

    private fun load(): String? = runCatching {
        val data = Base64.decode(prefs.getString("cookie", null) ?: return null, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        String(cipher.doFinal(data, 12, data.size - 12))
    }.getOrNull()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ALIAS = "cadence_session"
    }
}
