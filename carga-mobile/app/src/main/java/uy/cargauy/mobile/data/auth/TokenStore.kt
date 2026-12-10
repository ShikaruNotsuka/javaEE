package uy.cargauy.mobile.data.auth

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Almacenamiento del token JWT que devuelve POST /api/auth/login (ver docs/auth.md).
 * Expone [isAuthenticated] de forma reactiva para que la navegación redirija automáticamente
 * al login si el token se borra (logout manual o respuesta HTTP 401 en AuthInterceptor).
 */
interface TokenStore {
    val isAuthenticated: StateFlow<Boolean>
    fun getToken(): String?
    fun getUserEmail(): String? = null
    fun saveToken(token: String)
    fun saveSession(token: String, email: String?) {
        saveToken(token)
    }
    fun clear()
}

/**
 * Implementación de producción (M2): cifra el token JWT con una clave AES-256-GCM
 * almacenada en el [KeyStore] nativo de Android ("AndroidKeyStore") y persiste el
 * texto cifrado + IV en [SharedPreferences].
 * Al cerrar y volver a abrir la app, la sesión del chofer se mantiene activa.
 */
class EncryptedTokenStore(context: Context) : TokenStore {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    private val _isAuthenticated = MutableStateFlow(!readDecrypted(KEY_TOKEN).isNullOrBlank())
    override val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    override fun getToken(): String? =
        readDecrypted(KEY_TOKEN)?.takeIf { it.isNotBlank() }

    override fun getUserEmail(): String? =
        prefs.getString(KEY_EMAIL, null)?.takeIf { it.isNotBlank() }

    override fun saveToken(token: String) {
        writeEncrypted(KEY_TOKEN, token)
        _isAuthenticated.value = token.isNotBlank()
    }

    override fun saveSession(token: String, email: String?) {
        writeEncrypted(KEY_TOKEN, token)
        prefs.edit().putString(KEY_EMAIL, email).apply()
        _isAuthenticated.value = token.isNotBlank()
    }

    override fun clear() {
        prefs.edit()
            .remove(KEY_TOKEN)
            .remove(KEY_EMAIL)
            .apply()
        _isAuthenticated.value = false
    }

    private fun writeEncrypted(key: String, plainText: String) {
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val encrypted = Base64.encodeToString(
                cipher.doFinal(plainText.toByteArray(Charsets.UTF_8)),
                Base64.NO_WRAP
            )
            prefs.edit().putString(key, "$iv:$encrypted").apply()
        } catch (_: Exception) {
            prefs.edit().remove(key).apply()
        }
    }

    private fun readDecrypted(key: String): String? {
        val raw = prefs.getString(key, null) ?: return null
        val parts = raw.split(":", limit = 2)
        if (parts.size != 2) return null
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            prefs.edit().remove(key).apply()
            null
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "cargauy_jwt_aes_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val PREFS_FILE = "carga_auth_keystore_prefs"
        const val KEY_TOKEN = "jwt_token_enc"
        const val KEY_EMAIL = "user_email"
    }
}

/**
 * Implementación en memoria para tests unitarios y previews de Compose.
 */
class InMemoryTokenStore(initialToken: String? = null) : TokenStore {
    @Volatile
    private var token: String? = initialToken

    @Volatile
    private var email: String? = null

    private val _isAuthenticated = MutableStateFlow(!initialToken.isNullOrBlank())
    override val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    override fun getToken(): String? = token

    override fun getUserEmail(): String? = email

    override fun saveToken(token: String) {
        this.token = token
        _isAuthenticated.value = token.isNotBlank()
    }

    override fun saveSession(token: String, email: String?) {
        this.token = token
        this.email = email
        _isAuthenticated.value = token.isNotBlank()
    }

    override fun clear() {
        token = null
        email = null
        _isAuthenticated.value = false
    }
}
