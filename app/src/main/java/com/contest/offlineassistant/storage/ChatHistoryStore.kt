package com.contest.offlineassistant.storage

import android.content.Context
import com.contest.offlineassistant.ui.ChatMessage
import com.contest.offlineassistant.ui.MessageSender
import com.contest.offlineassistant.utils.AppLogger
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Сохранение истории чата в JSON-файл (chat_history.json).
 */
object ChatHistoryStore {

    private const val TAG = "ChatHistoryStore"
    private const val FILE_NAME = "chat_history.json"

    fun load(context: Context): List<ChatMessage> {
        val f = JsonStore.file(context, FILE_NAME)
        if (!f.exists()) return emptyList()
        return try {
            val array = JSONArray(f.readText())
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                ChatMessage(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    sender = MessageSender.valueOf(obj.optString("sender", MessageSender.ASSISTANT.name)),
                    text = obj.getString("text"),
                    time = obj.optString("time", "")
                )
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to load chat history", e)
            emptyList()
        }
    }

    fun save(context: Context, messages: List<ChatMessage>) {
        try {
            val array = JSONArray()
            messages.forEach { m ->
                array.put(
                    JSONObject().apply {
                        put("id", m.id)
                        put("sender", m.sender.name)
                        put("text", m.text)
                        put("time", m.time)
                    }
                )
            }
            JsonStore.file(context, FILE_NAME).writeText(array.toString())
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to save chat history", e)
        }
    }
}