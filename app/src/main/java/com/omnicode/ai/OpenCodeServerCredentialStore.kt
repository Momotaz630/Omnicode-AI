package com.omnicode.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object OpenCodeServerCredentialStore {

    private const val PREFS = "omnicode_server_credentials"
    private const val DATA_KEY = "encrypted_password"
    private const val KEY_ALIAS = "omnicode_server_password_key"

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore")
        store.load(null)

        val existing = store.getKey(KEY_ALIAS, null)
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

    @Synchronized
    fun getOrCreate(context: Context): String {
        val prefs = context.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        )

        val stored = prefs.getString(DATA_KEY, null)

        if (stored != null) {
            val payload = JSONObject(stored)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")

            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey(),
                GCMParameterSpec(
                    128,
                    Base64.decode(
                        payload.getString("iv"),
                        Base64.NO_WRAP
                    )
                )
            )

            return cipher.doFinal(
                Base64.decode(
                    payload.getString("data"),
                    Base64.NO_WRAP
                )
            ).toString(Charsets.UTF_8)
        }

        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val password = bytes.joinToString("") {
            "%02x".format(it)
        }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())

        val payload = JSONObject()
            .put(
                "iv",
                Base64.encodeToString(
                    cipher.iv,
                    Base64.NO_WRAP
                )
            )
            .put(
                "data",
                Base64.encodeToString(
                    cipher.doFinal(password.toByteArray()),
                    Base64.NO_WRAP
                )
            )

        check(
            prefs.edit()
                .putString(DATA_KEY, payload.toString())
                .commit()
        ) {
            "Cannot save OpenCode server credentials."
        }

        return password
    }
}
