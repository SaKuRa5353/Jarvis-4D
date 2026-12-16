package com.contest.offlineassistant.intents

import android.content.Context
import com.contest.offlineassistant.utils.AppLogger
import java.util.Locale

/**
 * Постоянное хранилище пользовательских алиасов приложений.
 *
 * Сопоставляет голосовую фразу (как произносит пользователь) с packageName
 * реального установленного приложения. Хранится в SharedPreferences.
 */
object AppAliasStorage {

    private const val TAG = "AppAliasStorage"
    private const val PREFS_NAME = "app_alias_storage"
    private const val KEY_PREFIX = "alias_"

    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun isReady(): Boolean = ::appContext.isInitialized

    private fun prefs() = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Нормализовать фразу для ключа (lowercase, без лишних пробелов/пунктуации). */
    fun normalizePhrase(phrase: String): String {
        return phrase.trim()
            .lowercase(Locale.getDefault())
            .replace('ё', 'е')
            .replace(Regex("[^a-zа-я0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Сохранить алиас: голосовая фраза -> packageName.
     */
    fun save(phrase: String, packageName: String) {
        if (!isReady()) return
        val key = normalizePhrase(phrase)
        if (key.isEmpty() || packageName.isBlank()) return
        prefs().edit().putString(KEY_PREFIX + key, packageName).apply()
        AppLogger.d(TAG, "Saved alias: \"$key\" -> $packageName")
    }

    /**
     * Найти packageName по голосовой фразе (точное совпадение по нормализованному ключу).
     * Возвращает null, если алиас не найден.
     */
    fun find(phrase: String): String? {
        if (!isReady()) return null
        val key = normalizePhrase(phrase)
        if (key.isEmpty()) return null
        return prefs().getString(KEY_PREFIX + key, null)
    }

    /** Все сохранённые алиасы (фраза -> packageName). */
    fun all(): Map<String, String> {
        if (!isReady()) return emptyMap()
        val map = mutableMapOf<String, String>()
        val all = prefs().all
        for ((k, v) in all) {
            if (k.startsWith(KEY_PREFIX) && v is String) {
                map[k.removePrefix(KEY_PREFIX)] = v
            }
        }
        return map
    }

    /** Удалить алиас по фразе. */
    fun remove(phrase: String) {
        if (!isReady()) return
        val key = normalizePhrase(phrase)
        prefs().edit().remove(KEY_PREFIX + key).apply()
    }
}
