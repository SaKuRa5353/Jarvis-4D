package com.contest.offlineassistant.reminders

import com.contest.offlineassistant.intents.ParamParsers
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

data class ParsedReminder(
    val title: String,
    val triggerAtMillis: Long
)

object ReminderParser {
    private const val MAX_DURATION_SECONDS = 31_536_000L

    private val durationPattern = Regex(
        """(?:^|\s)через\s+(?:(\d+|ноль|один|одна|одну|два|две|три|четыре|пять|шесть|семь|восемь|девять|десять|одиннадцать|двенадцать|тринадцать|четырнадцать|пятнадцать|шестнадцать|семнадцать|восемнадцать|девятнадцать|двадцать(?:\s+(?:один|два|три|четыре|пять|шесть|семь|восемь|девять))?|тридцать(?:\s+(?:один|два|три|четыре|пять|шесть|семь|восемь|девять))?|сорок(?:\s+(?:один|два|три|четыре|пять|шесть|семь|восемь|девять))?|пятьдесят(?:\s+(?:один|два|три|четыре|пять|шесть|семь|восемь|девять))?)\s+)?(полчаса|секунд(?:а|ы|у)?|сек|минут(?:а|ы|у)?|мин|час(?:а|ов)?)(?=\s|$)"""
    )
    private val timePattern = Regex("""(?:^|\s)(?:в\s*)?(\d{1,2}):(\d{2})(?=\s|$)""")

    fun parse(text: String, nowMillis: Long = System.currentTimeMillis()): ParsedReminder? {
        var remainder = ParamParsers.normalize(text)
        val prefixes = listOf("создай напоминание", "напомнить", "напомни")
        val prefix = prefixes.firstOrNull {
            remainder == it || remainder.startsWith("$it ")
        }
        if (prefix != null) remainder = remainder.removePrefix(prefix).trim()

        val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMillis), ZoneId.systemDefault())
        val durationMatch = durationPattern.find(remainder)
        val triggerAt = if (durationMatch != null) {
            val amount = durationMatch.groupValues[1]
                .takeIf { it.isNotBlank() }
                ?.let(::parseAmount)
                ?: 1L
            val unit = durationMatch.groupValues[2]
            val multiplier = when {
                unit == "полчаса" -> 1800L
                unit.startsWith("сек") -> 1L
                unit.startsWith("мин") -> 60L
                else -> 3600L
            }
            if (amount <= 0L || amount > MAX_DURATION_SECONDS / multiplier) return null

            remainder = remainder.removeRange(durationMatch.range).trim()
            now.plusSeconds(amount * multiplier)
        } else {
            val timeMatch = timePattern.find(remainder) ?: return null
            val hour = timeMatch.groupValues[1].toIntOrNull() ?: return null
            val minute = timeMatch.groupValues[2].toIntOrNull() ?: return null
            if (hour !in 0..23 || minute !in 0..59) return null

            remainder = remainder.removeRange(timeMatch.range).trim()
            var scheduled = now.toLocalDate().atTime(hour, minute)
            if (!scheduled.isAfter(now)) scheduled = scheduled.plusDays(1)
            scheduled
        }

        val title = remainder.trim()
            .removePrefix("мне ")
            .removePrefix("пожалуйста ")
            .trim()
        if (title.isBlank()) return null

        return ParsedReminder(
            title = title,
            triggerAtMillis = triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        )
    }

    private fun parseAmount(value: String): Long? {
        value.toLongOrNull()?.let { return it }
        val numbers = mapOf(
            "ноль" to 0L,
            "один" to 1L,
            "одна" to 1L,
            "одну" to 1L,
            "два" to 2L,
            "две" to 2L,
            "три" to 3L,
            "четыре" to 4L,
            "пять" to 5L,
            "шесть" to 6L,
            "семь" to 7L,
            "восемь" to 8L,
            "девять" to 9L,
            "десять" to 10L,
            "одиннадцать" to 11L,
            "двенадцать" to 12L,
            "тринадцать" to 13L,
            "четырнадцать" to 14L,
            "пятнадцать" to 15L,
            "шестнадцать" to 16L,
            "семнадцать" to 17L,
            "восемнадцать" to 18L,
            "девятнадцать" to 19L,
            "двадцать" to 20L,
            "тридцать" to 30L,
            "сорок" to 40L,
            "пятьдесят" to 50L
        )
        val parts = value.split(" ")
        val first = numbers[parts.firstOrNull()] ?: return null
        if (parts.size == 1) return first
        if (parts.size != 2 || first < 20L) return null
        val last = numbers[parts[1]] ?: return null
        return if (last in 1L..9L) first + last else null
    }
}
