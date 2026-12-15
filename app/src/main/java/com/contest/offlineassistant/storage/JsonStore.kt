package com.contest.offlineassistant.storage

import android.content.Context
import com.contest.offlineassistant.utils.AppLogger
import org.json.JSONArray
import java.io.File

/**
 * Простое JSON-хранилище: файлы в filesDir приложения.
 * Используется для заметок, списка покупок и истории чата.
 */
object JsonStore {

    private const val TAG = "JsonStore"

    fun file(context: Context, fileName: String): File = File(context.filesDir, fileName)

    fun saveStringArray(context: Context, fileName: String, items: List<String>): Boolean {
        return try {
            val array = JSONArray()
            items.forEach { array.put(it) }
            file(context, fileName).writeText(array.toString())
            true
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to save $fileName", e)
            false
        }
    }

    fun loadStringArray(context: Context, fileName: String): List<String> {
        val f = file(context, fileName)
        if (!f.exists()) return emptyList()
        return try {
            val array = JSONArray(f.readText())
            (0 until array.length()).map { array.getString(it) }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to load $fileName", e)
            emptyList()
        }
    }
}