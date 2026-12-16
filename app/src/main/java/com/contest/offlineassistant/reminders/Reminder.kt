package com.contest.offlineassistant.reminders

import android.content.Context
import com.contest.offlineassistant.utils.AppLogger
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Reminder(
    val id: String,
    val title: String,
    val triggerAtMillis: Long
)

object ReminderStore {
    private const val TAG = "ReminderStore"
    private const val FILE_NAME = "reminders.json"

    @Synchronized
    fun load(context: Context): List<Reminder> {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return emptyList()

        return try {
            val array = JSONArray(file.readText())
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id")
                    val title = item.optString("title")
                    val triggerAtMillis = item.optLong("triggerAtMillis", 0L)
                    if (id.isNotBlank() && title.isNotBlank() && triggerAtMillis > 0L) {
                        add(Reminder(id, title, triggerAtMillis))
                    }
                }
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to load reminders", e)
            emptyList()
        }
    }

    @Synchronized
    fun add(context: Context, reminder: Reminder): Boolean =
        save(context, load(context) + reminder)

    @Synchronized
    fun remove(context: Context, id: String): Boolean =
        save(context, load(context).filterNot { it.id == id })

    @Synchronized
    fun save(context: Context, reminders: List<Reminder>): Boolean {
        return try {
            val array = JSONArray()
            reminders.forEach { reminder ->
                array.put(
                    JSONObject()
                        .put("id", reminder.id)
                        .put("title", reminder.title)
                        .put("triggerAtMillis", reminder.triggerAtMillis)
                )
            }
            File(context.filesDir, FILE_NAME).writeText(array.toString())
            true
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to save reminders", e)
            false
        }
    }
}
