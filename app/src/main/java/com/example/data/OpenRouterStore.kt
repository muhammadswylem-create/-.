package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.math.roundToInt

data class OpenRouterConfig(
    val model: String = "",
    val provider: String = "",
    val temperature: Float = 0.7f,
    val hasApiKey: Boolean = false,
    val lastStyleId: String? = null
) {
    val isReady: Boolean get() = model.isNotBlank() && hasApiKey
}

/**
 * Local-only OpenRouter settings store.
 *
 * Security guarantees:
 * - API key is encrypted with AES-256-GCM using a hardware-backed Android Keystore key
 *   before ever touching SharedPreferences.
 * - Zero default API key, zero logging, zero history of user texts.
 * - Model name keeps exact case and characters (no lowercasing or altering).
 */
class OpenRouterStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(readConfig())
    val config: StateFlow<OpenRouterConfig> = _config.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _config.value = readConfig()
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun readConfig(): OpenRouterConfig {
        val model = prefs.getString(KEY_MODEL, "").orEmpty()
        val provider = prefs.getString(KEY_PROVIDER, "").orEmpty()
        val temp = clampTemperature(prefs.getFloat(KEY_TEMPERATURE, DEFAULT_TEMPERATURE))
        val hasKey = !prefs.getString(KEY_ENCRYPTED_API_KEY, null).isNullOrEmpty() &&
            !prefs.getString(KEY_ENCRYPTED_IV, null).isNullOrEmpty()
        val lastStyleId = prefs.getString(KEY_LAST_STYLE_ID, null)?.takeIf { it.isNotBlank() }
        return OpenRouterConfig(
            model = model,
            provider = provider,
            temperature = temp,
            hasApiKey = hasKey,
            lastStyleId = lastStyleId
        )
    }

    /**
     * Reads and decrypts the personal API key only at request time.
     * Never cache it in logs or UI state strings exposed to error banners.
     */
    fun readApiKey(): String {
        val ctB64 = prefs.getString(KEY_ENCRYPTED_API_KEY, null) ?: return ""
        val ivB64 = prefs.getString(KEY_ENCRYPTED_IV, null) ?: return ""
        return try {
            val cipherBytes = Base64.decode(ctB64, Base64.NO_WRAP)
            val ivBytes = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, ivBytes))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    fun saveSettings(
        modelExact: String,
        providerExact: String,
        temperature: Float,
        apiKeyOrNull: String? // null = keep existing key; "" = clear key
    ) {
        val cleanTemp = clampTemperature(temperature)
        prefs.edit().apply {
            // Preserve exact model casing/characters; only trim accidental outer whitespace
            putString(KEY_MODEL, modelExact.trim())
            putString(KEY_PROVIDER, providerExact.trim())
            putFloat(KEY_TEMPERATURE, cleanTemp)
            if (apiKeyOrNull != null) {
                val trimmedKey = apiKeyOrNull.trim()
                if (trimmedKey.isEmpty()) {
                    remove(KEY_ENCRYPTED_API_KEY)
                    remove(KEY_ENCRYPTED_IV)
                } else {
                    val encrypted = encrypt(trimmedKey)
                    if (encrypted != null) {
                        putString(KEY_ENCRYPTED_API_KEY, encrypted.first)
                        putString(KEY_ENCRYPTED_IV, encrypted.second)
                    }
                }
            }
        }.apply()
        _config.value = readConfig()
    }

    fun clearApiKey() {
        prefs.edit()
            .remove(KEY_ENCRYPTED_API_KEY)
            .remove(KEY_ENCRYPTED_IV)
            .apply()
        _config.value = readConfig()
    }

    fun saveLastStyleId(styleId: String) {
        prefs.edit().putString(KEY_LAST_STYLE_ID, styleId).apply()
        _config.value = readConfig()
    }

    private fun encrypt(plainText: String): Pair<String, String>? {
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(cipherBytes, Base64.NO_WRAP) to
                Base64.encodeToString(iv, Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun close() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        const val DEFAULT_TEMPERATURE = 0.7f
        const val KEYS_URL = "https://openrouter.ai/keys"
        const val MODELS_URL = "https://openrouter.ai/models"

        private const val PREFS_NAME = "faseeh_openrouter_prefs"
        private const val KEY_MODEL = "or_model_exact"
        private const val KEY_PROVIDER = "or_provider_exact"
        private const val KEY_TEMPERATURE = "or_temperature"
        private const val KEY_ENCRYPTED_API_KEY = "or_api_key_ct"
        private const val KEY_ENCRYPTED_IV = "or_api_key_iv"
        private const val KEY_LAST_STYLE_ID = "or_last_style_id"

        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "faseeh_openrouter_aes_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        fun clampTemperature(raw: Float): Float {
            if (raw.isNaN() || raw.isInfinite()) return DEFAULT_TEMPERATURE
            val clamped = raw.coerceIn(0.0f, 2.0f)
            return ((clamped * 100f).roundToInt() / 100f)
        }

        fun temperatureToDouble(raw: Float): Double {
            val clamped = clampTemperature(raw)
            return String.format(Locale.US, "%.2f", clamped).toDouble()
        }

        fun formatTemperature(raw: Float): String {
            val value = temperatureToDouble(raw)
            val formatted = String.format(Locale.US, "%.2f", value)
            return if (formatted.endsWith("0")) formatted.dropLast(1) else formatted
        }
    }
}
