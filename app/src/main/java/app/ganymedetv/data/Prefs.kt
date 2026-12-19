package app.ganymedetv.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Server address, user name, session cookie and the password.
 * The password is encrypted with a key that never leaves the Android keystore,
 * so the app can sign in again by itself when the Ganymede session expires
 * (after 7 days without use, or 30 days in all).
 */
/** What the API client needs to remember. */
interface SessionStore {
    var serverUrl: String
    var username: String
    var password: String
    var session: String
}

class Prefs(context: Context, private val secrets: Secrets = KeystoreSecrets()) : SessionStore {
    private val sp = context.getSharedPreferences("ganymede", Context.MODE_PRIVATE)

    override var serverUrl: String
        get() = sp.getString("server", "") ?: ""
        set(v) = sp.edit().putString("server", v.trim().trimEnd('/')).apply()

    override var username: String
        get() = sp.getString("user", "") ?: ""
        set(v) = sp.edit().putString("user", v).apply()

    override var session: String
        get() = sp.getString("session", "") ?: ""
        set(v) = sp.edit().putString("session", v).apply()

    override var password: String
        get() = sp.getString("pass", null)?.let { runCatching { secrets.decrypt(it) }.getOrNull() } ?: ""
        set(v) = sp.edit().putString("pass", secrets.encrypt(v)).apply()

    var chatVisible: Boolean
        get() = sp.getBoolean("chat_visible", true)
        set(v) = sp.edit().putBoolean("chat_visible", v).apply()

    val isConfigured: Boolean get() = serverUrl.isNotBlank() && username.isNotBlank()

    fun logout() {
        sp.edit().remove("session").remove("pass").apply()
    }

}

interface Secrets {
    fun encrypt(plain: String): String
    fun decrypt(enc: String): String
}

/** AES-GCM with a key generated inside the Android keystore. */
class KeystoreSecrets : Secrets {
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

    override fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.iv + c.doFinal(plain.toByteArray())
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    override fun decrypt(enc: String): String {
        val raw = Base64.decode(enc, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
        return String(c.doFinal(raw, 12, raw.size - 12))
    }

    private companion object {
        const val ALIAS = "ganymede_credentials"
    }
}
