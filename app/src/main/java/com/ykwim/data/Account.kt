package com.ykwim.data

import android.content.Context
import com.ykwim.plugins.get
import com.ykwim.plugins.text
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

/**
 * Sign-in, through plugins: a plugin with a "login" block (e.g. YouTube Music) opens its page
 * in a WebView and keeps the cookies in its password setting (encrypted here with a key that
 * never leaves the Keystore). [me] is the account name/photo from the plugin's `account`.
 */
object Account {
    data class Me(val name: String, val photo: String)

    private const val ALIAS = "ykwim-account"
    private lateinit var app: Context
    private val _cookie = MutableStateFlow<String?>(null)
    /** The main sign-in plugin's cookie, when signed in. */
    val cookie: StateFlow<String?> = _cookie
    private val _me = MutableStateFlow<Me?>(null)
    val me: StateFlow<Me?> = _me

    val signedIn get() = !_cookie.value.isNullOrBlank()

    fun init(context: Context) {
        app = context.applicationContext
        val sp = prefs()
        val n = sp.getString("name", null)
        if (n != null) _me.value = Me(n, sp.getString("photo", "") ?: "")
    }

    /** The first enabled plugin that signs in to an account (cookie logins; script logins are per plugin). */
    fun loginPlugin(): com.ykwim.plugins.Plugin? =
        com.ykwim.plugins.Plugins.plugins.value.firstOrNull { it.manifest.login?.isScript == false && com.ykwim.plugins.Plugins.isEnabled(it.id) }

    /** Re-read the cookie from the plugin's settings (after the plugin host starts or settings change). */
    fun sync() {
        val p = loginPlugin()
        _cookie.value = p?.let { it.settings()[it.manifest.login!!.setting] }?.ifBlank { null }
    }

    fun signIn(pluginId: String, cookie: String) {
        val p = com.ykwim.plugins.Plugins.find0(pluginId) ?: return
        com.ykwim.plugins.Plugins.setSetting(pluginId, p.manifest.login?.setting ?: "cookie", cookie)
        _cookie.value = cookie
    }

    fun setMe(me: Me?) {
        _me.value = me
        if (me == null) prefs().edit().remove("name").remove("photo").apply()
        else prefs().edit().putString("name", me.name).putString("photo", me.photo).apply()
    }

    /** Asks the plugins with `account` who is signed in. */
    suspend fun refreshMe() {
        val e = com.ykwim.plugins.Plugins.first(com.ykwim.plugins.Cap.ACCOUNT, "account", kotlinx.serialization.json.JsonObject(emptyMap()))?.second ?: return
        val name = e["name"].text()
        if (name.isNotBlank()) setMe(Me(name, e["avatar"].text().ifEmpty { e["photo"].text() }))
    }

    fun signOut() {
        loginPlugin()?.let { com.ykwim.plugins.Plugins.setSetting(it.id, it.manifest.login!!.setting, "") }
        _cookie.value = null; setMe(null)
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
