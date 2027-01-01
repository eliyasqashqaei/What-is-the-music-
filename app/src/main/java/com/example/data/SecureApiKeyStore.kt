package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.recognitionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "recognition_settings"
)

data class ApiCredentials(
    val auddApiToken: String? = null,
    val acrHost: String? = null,
    val acrAccessKey: String? = null,
    val acrAccessSecret: String? = null,
    val linkExtractorUrl: String? = null,
) {
    val hasAudd: Boolean
        get() = !auddApiToken.isNullOrBlank()

    val hasAcrCloud: Boolean
        get() = !acrHost.isNullOrBlank() &&
            !acrAccessKey.isNullOrBlank() &&
            !acrAccessSecret.isNullOrBlank()

    val hasAnyRecognitionEngine: Boolean
        get() = hasAudd || hasAcrCloud

    val hasLinkExtractor: Boolean
        get() = !linkExtractorUrl.isNullOrBlank()
}

/**
 * Stores ONLY the user's personal music recognition API credentials locally on device,
 * encrypted with an Android Keystore AES/GCM key. No default keys exist in code or repo.
 */
class SecureApiKeyStore(private val context: Context) {

    private val auddTokenPref = stringPreferencesKey("encrypted_audd_api_token")
    private val acrHostPref = stringPreferencesKey("encrypted_acr_host")
    private val acrAccessKeyPref = stringPreferencesKey("encrypted_acr_access_key")
    private val acrAccessSecretPref = stringPreferencesKey("encrypted_acr_access_secret")
    private val linkExtractorPref = stringPreferencesKey("encrypted_link_extractor_url")

    val credentialsFlow: Flow<ApiCredentials> = context.recognitionDataStore.data.map { prefs ->
        ApiCredentials(
            auddApiToken = prefs[auddTokenPref]?.let { decrypt(it) },
            acrHost = prefs[acrHostPref]?.let { decrypt(it) },
            acrAccessKey = prefs[acrAccessKeyPref]?.let { decrypt(it) },
            acrAccessSecret = prefs[acrAccessSecretPref]?.let { decrypt(it) },
            linkExtractorUrl = prefs[linkExtractorPref]?.let { decrypt(it) },
        )
    }

    suspend fun saveAuddToken(rawKey: String) = withContext(Dispatchers.IO) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            clearAuddToken()
            return@withContext
        }
        val encrypted = encrypt(trimmed)
        context.recognitionDataStore.edit { prefs ->
            prefs[auddTokenPref] = encrypted
        }
    }

    suspend fun clearAuddToken() = withContext(Dispatchers.IO) {
        context.recognitionDataStore.edit { prefs ->
            prefs.remove(auddTokenPref)
        }
    }

    suspend fun saveAcrCloudCredentials(
        rawHost: String,
        rawAccessKey: String,
        rawAccessSecret: String,
    ) = withContext(Dispatchers.IO) {
        val cleanHost = normalizeHost(rawHost)
        val cleanKey = rawAccessKey.trim()
        val cleanSecret = rawAccessSecret.trim()
        if (cleanHost.isEmpty() || cleanKey.isEmpty() || cleanSecret.isEmpty()) {
            clearAcrCloudCredentials()
            return@withContext
        }
        val encHost = encrypt(cleanHost)
        val encKey = encrypt(cleanKey)
        val encSecret = encrypt(cleanSecret)
        context.recognitionDataStore.edit { prefs ->
            prefs[acrHostPref] = encHost
            prefs[acrAccessKeyPref] = encKey
            prefs[acrAccessSecretPref] = encSecret
        }
    }

    suspend fun clearAcrCloudCredentials() = withContext(Dispatchers.IO) {
        context.recognitionDataStore.edit { prefs ->
            prefs.remove(acrHostPref)
            prefs.remove(acrAccessKeyPref)
            prefs.remove(acrAccessSecretPref)
        }
    }

    suspend fun saveLinkExtractorUrl(rawUrl: String) = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            clearLinkExtractorUrl()
            return@withContext
        }
        val encrypted = encrypt(trimmed)
        context.recognitionDataStore.edit { prefs ->
            prefs[linkExtractorPref] = encrypted
        }
    }

    suspend fun clearLinkExtractorUrl() = withContext(Dispatchers.IO) {
        context.recognitionDataStore.edit { prefs ->
            prefs.remove(linkExtractorPref)
        }
    }

    private fun normalizeHost(raw: String): String {
        return raw.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .trim()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        return "$ivB64:$dataB64"
    }

    private fun decrypt(stored: String): String? {
        return try {
            val parts = stored.split(':')
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), StandardCharsets.UTF_8).takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "what_is_this_music_api_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
