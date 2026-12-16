package com.ykwim.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The signed-in Google account: its YouTube Music cookie, encrypted with a key that never leaves the Keystore. */
object Account {
    data class Me(val name: String, val photo: String)

    private const val ALIAS = "ykwim-account"
    private lateinit var app: Context
    private val _cookie = MutableStateFlow<String?>(null)
    val cookie: StateFlow<String?> = _cookie
    private val _me = MutableStateFlow<Me?>(null)
    val me: StateFlow<Me?> = _me

    val signedIn get() = _cookie.value?.contains("SAPISID") == true

    fun init(context: Context) {
        app = context.applicationContext
        val sp = prefs()
        _cookie.value = sp.getString("c", null)?.let { runCatching { decrypt(it) }.getOrNull() }
        val n = sp.getString("name", null)
        if (n != null) _me.value = Me(n, sp.getString("photo", "") ?: "")
    }

    fun signIn(cookie: String) {
        _cookie.value = cookie
        prefs().edit().putString("c", encrypt(cookie)).apply()
    }

    fun setMe(me: Me) {
        _me.value = me
        prefs().edit().putString("name", me.name).putString("photo", me.photo).apply()
    }

    fun signOut() {
        _cookie.value = null; _me.value = null
        prefs().edit().clear().apply()
        android.webkit.CookieManager.getInstance().removeAllCookies(null)
    }

    private fun prefs() = app.getSharedPreferences("ykwim_account", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    internal fun encrypt(text: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val out = c.iv + c.doFinal(text.toByteArray())
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    internal fun decrypt(b64: String): String {
        val all = Base64.decode(b64, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all, 0, 12)) }
        return String(c.doFinal(all, 12, all.size - 12))
    }
}
