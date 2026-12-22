package com.example.admandroidmanager.data.session

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Keeps the session token across app restarts, like the frontend's
 * localStorage["mdmSession"]. The token is encrypted with an AES key that never
 * leaves the Android Keystore, and session.xml is excluded from backups
 * (res/xml/backup_rules.xml, data_extraction_rules.xml).
 *
 * [read] and [write] do Keystore work: call them off the main thread.
 */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    fun hasToken(): Boolean = prefs.contains(KEY)

    /** The stored token, or null if there is none or it can't be decrypted (it's then dropped). */
    fun read(): String? {
        val stored = prefs.getString(KEY, null) ?: return null
        return try {
            decrypt(stored)
        } catch (_: Exception) { // invalidated key, corrupt value, Keystore failure: log in again
            prefs.edit { remove(KEY) }
            null
        }
    }

    /** Stores [token], or removes it when null. If the Keystore fails, the session lasts until the app is closed. */
    fun write(token: String?) {
        val encrypted = token?.let {
            try {
                encrypt(it)
            } catch (_: Exception) {
                null
            }
        }
        prefs.edit { if (encrypted == null) remove(KEY) else putString(KEY, encrypted) }
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String {
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_SIZE))
        }
        return String(cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE))
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply {
            init(
                KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }

    private companion object {
        /** Preference key and Keystore alias; the web app's localStorage key. */
        const val KEY = "mdmSession"
        const val KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12 // what the Keystore generates for GCM
    }
}
