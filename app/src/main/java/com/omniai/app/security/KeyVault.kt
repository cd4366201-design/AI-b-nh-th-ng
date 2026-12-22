package com.omniai.app.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class KeyVault(context: Context) {
    private val preferences = context.getSharedPreferences("secure-settings", Context.MODE_PRIVATE)
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    fun saveApiKey(value: String) {
        if (value.isBlank()) {
            preferences.edit().remove(KEY_CIPHER).apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val payload = cipher.iv + encrypted
        preferences.edit().putString(KEY_CIPHER, Base64.encodeToString(payload, Base64.NO_WRAP)).apply()
    }

    fun readApiKey(): String? {
        val encoded = preferences.getString(KEY_CIPHER, null) ?: return null
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        require(payload.size > IV_LENGTH) { "Dữ liệu khóa API được lưu không hợp lệ." }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(TAG_LENGTH_BITS, payload.copyOfRange(0, IV_LENGTH))
        )
        return cipher.doFinal(payload.copyOfRange(IV_LENGTH, payload.size)).toString(Charsets.UTF_8)
    }

    fun saveEndpoint(value: String) {
        preferences.edit().putString(ENDPOINT, value.trim()).apply()
    }

    fun endpoint(): String = preferences.getString(ENDPOINT, DEFAULT_ENDPOINT) ?: DEFAULT_ENDPOINT

    fun saveModel(value: String) {
        preferences.edit().putString(MODEL, value.trim()).apply()
    }

    fun model(): String = preferences.getString(MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL

    private fun getOrCreateKey(): SecretKey {
        (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEY_ALIAS = "omniai-api-key"
        const val KEY_CIPHER = "api-key-ciphertext"
        const val ENDPOINT = "api-endpoint"
        const val MODEL = "api-model"
        const val DEFAULT_ENDPOINT = "https://api.openai.com/v1/chat/completions"
        const val DEFAULT_MODEL = "gpt-4o-mini"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val TAG_LENGTH_BITS = 128
    }
}
