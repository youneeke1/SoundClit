package com.scd.android

import android.content.SharedPreferences

/**
 * Хранит чувствительные строки в SharedPreferences только в зашифрованном виде.
 *
 * Значение пишется под ключом `$key_enc` через [KeystoreCipher]. Открытое значение
 * от старых версий (`$key`) мигрируется при первом чтении и удаляется, поэтому
 * после обновления входы, токены и куки не теряются.
 *
 * Если Keystore недоступен, запись падает обратно в открытый ключ: потерять вход
 * из-за особенностей прошивки хуже, чем временно оставить значение расшифрованным.
 */
internal object SecurePrefs {
    private const val SUFFIX = "_enc"

    fun load(sp: SharedPreferences, key: String): String? {
        sp.getString(key + SUFFIX, null)?.let { stored ->
            runCatching { KeystoreCipher.open(stored) }
                .onSuccess { return it }
                .onFailure {
                    // Ключ пропал (восстановление бэкапа на другом устройстве):
                    // нечитаемое значение только мешает, его нужно стереть.
                    Logs.add("secure", "$key: encrypted value unreadable, dropping it")
                    sp.edit().remove(key + SUFFIX).apply()
                }
        }
        val legacy = sp.getString(key, null) ?: return null
        runCatching {
            sp.edit().putString(key + SUFFIX, KeystoreCipher.seal(legacy)).remove(key).commit()
            Logs.add("secure", "$key: migrated into the keystore")
        }.onFailure {
            Logs.add("secure", "$key: keystore unavailable, keeping plain text")
        }
        return legacy
    }

    fun store(sp: SharedPreferences, key: String, value: String?) {
        if (value == null) {
            sp.edit().remove(key + SUFFIX).remove(key).apply()
            return
        }
        runCatching {
            sp.edit().putString(key + SUFFIX, KeystoreCipher.seal(value)).remove(key).apply()
        }.onFailure {
            Logs.add("secure", "$key: keystore encrypt failed, falling back to plain text")
            sp.edit().putString(key, value).apply()
        }
    }
}
