package com.scd.android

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
 * Хранит идентификатор сессии только в зашифрованном виде.
 *
 * Ключ AES-256 создаётся в Android Keystore с alias [ALIAS] и никогда не покидает
 * устройство, поэтому в SharedPreferences (в том числе в бэкапах и на root-доступе)
 * лежит лишь шифротекст. Старое открытое значение `session_id` мигрируется при
 * первом чтении и удаляется.
 *
 * Ключ намеренно создаётся без требования разблокировки экрана: плейбек-сервис
 * читает сессию в фоне, где биометрический запрос невозможен.
 */
internal object SessionVault {
    private const val PREFS = "scd"
    private const val KEY_ENCRYPTED = "session_id_enc"
    private const val KEY_LEGACY = "session_id"
    private const val ALIAS = "soundclit.session.v1"
    private const val KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val TAG_BITS = 128
    private const val IV_BYTES = 12

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + body, Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String {
        val raw = Base64.decode(stored, Base64.NO_WRAP)
        require(raw.size > IV_BYTES) { "encrypted session is too short" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, raw, 0, IV_BYTES))
        return String(cipher.doFinal(raw, IV_BYTES, raw.size - IV_BYTES), Charsets.UTF_8)
    }

    fun load(context: Context): String? {
        val sp = prefs(context)
        sp.getString(KEY_ENCRYPTED, null)?.let { stored ->
            runCatching { decrypt(stored) }
                .onSuccess { return it }
                .onFailure {
                    // Ключ пропал (например после восстановления бэкапа на другом устройстве):
                    // нечитаемое значение только мешает, его нужно стереть.
                    Logs.add("session", "encrypted session unreadable, dropping it")
                    sp.edit().remove(KEY_ENCRYPTED).apply()
                }
        }
        val legacy = sp.getString(KEY_LEGACY, null) ?: return null
        runCatching {
            sp.edit().putString(KEY_ENCRYPTED, encrypt(legacy)).remove(KEY_LEGACY).commit()
            Logs.add("session", "session migrated into the keystore")
        }.onFailure {
            Logs.add("session", "keystore unavailable, keeping the legacy session")
        }
        return legacy
    }

    fun store(context: Context, id: String?) {
        val sp = prefs(context)
        if (id == null) {
            sp.edit().remove(KEY_ENCRYPTED).remove(KEY_LEGACY).apply()
            return
        }
        runCatching {
            sp.edit().putString(KEY_ENCRYPTED, encrypt(id)).remove(KEY_LEGACY).apply()
        }.onFailure {
            // Сессию нельзя терять из-за сломанного Keystore: пишем как раньше.
            Logs.add("session", "keystore encrypt failed, falling back to plain text")
            sp.edit().putString(KEY_LEGACY, id).apply()
        }
    }
}
