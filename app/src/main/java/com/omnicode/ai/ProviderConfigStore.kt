package com.omnicode.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ProviderConfig(
    val providerName: String = "OmniRoute",
    val baseUrl: String = "http://127.0.0.1:20128/v1",
    val apiKey: String = "",
    val model: String = ""
)

object ProviderConfigStore {

    private const val PREFS = "omnicode_provider"
    private const val DATA_KEY = "encrypted_config"
    private const val KEY_ALIAS = "omnicode_provider_key"

    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun getSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)

        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )

        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or
                    KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(
                    KeyProperties.ENCRYPTION_PADDING_NONE
                )
                .setKeySize(256)
                .build()
        )

        return generator.generateKey()
    }

    fun save(context: Context, config: ProviderConfig) {
        require(config.providerName.isNotBlank()) {
            "Provider name is required."
        }
        require(config.baseUrl.startsWith("http://") ||
                config.baseUrl.startsWith("https://")) {
            "Provider URL must use HTTP or HTTPS."
        }
        require(config.model.isNotBlank()) {
            "Model name is required."
        }

        val json = JSONObject()
            .put("providerName", config.providerName)
            .put("baseUrl", config.baseUrl.trimEnd('/'))
            .put("apiKey", config.apiKey)
            .put("model", config.model)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())

        val encrypted = cipher.doFinal(
            json.toString().toByteArray(Charsets.UTF_8)
        )

        val payload = JSONObject()
            .put("iv", Base64.encodeToString(
                cipher.iv,
                Base64.NO_WRAP
            ))
            .put("data", Base64.encodeToString(
                encrypted,
                Base64.NO_WRAP
            ))

        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(DATA_KEY, payload.toString())
            .apply()
    }

    fun load(context: Context): ProviderConfig? {
        val stored = context.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        ).getString(DATA_KEY, null) ?: return null

        return try {
            val payload = JSONObject(stored)
            val iv = Base64.decode(
                payload.getString("iv"),
                Base64.NO_WRAP
            )
            val encrypted = Base64.decode(
                payload.getString("data"),
                Base64.NO_WRAP
            )

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getSecretKey(),
                GCMParameterSpec(128, iv)
            )

            val json = JSONObject(
                cipher.doFinal(encrypted).toString(Charsets.UTF_8)
            )

            ProviderConfig(
                providerName = json.getString("providerName"),
                baseUrl = json.getString("baseUrl"),
                apiKey = json.getString("apiKey"),
                model = json.getString("model")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(DATA_KEY)
            .apply()

        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)
        keyStore.deleteEntry(KEY_ALIAS)
    }
}
