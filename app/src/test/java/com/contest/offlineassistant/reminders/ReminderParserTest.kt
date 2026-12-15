package com.contest.offlineassistant.reminders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderParserTest {
    private val zone = ZoneId.systemDefault()
    private val now = LocalDateTime.of(2026, 4, 4, 10, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun parsesRelativeReminder() {
        val parsed = ReminderParser.parse("напомни через 10 минут купить молоко", now)

        assertEquals("купить молоко", parsed?.title)
        assertEquals(now + 10 * 60_000L, parsed?.triggerAtMillis)
    }

    @Test
    fun parsesSpokenRelativeDuration() {
        val parsed = ReminderParser.parse("через двадцать пять минут купить молоко", now)

        assertEquals("купить молоко", parsed?.title)
        assertEquals(now + 25 * 60_000L, parsed?.triggerAtMillis)
    }

    @Test
    fun parsesCommonShortDurationForms() {
        val oneMinute = ReminderParser.parse("через одну минуту проверить духовку", now)
        val oneHour = ReminderParser.parse("через час проверить духовку", now)
        val halfHour = ReminderParser.parse("через полчаса проверить духовку", now)

        assertEquals(now + 60_000L, oneMinute?.triggerAtMillis)
        assertEquals(now + 60 * 60_000L, oneHour?.triggerAtMillis)
        assertEquals(now + 30 * 60_000L, halfHour?.triggerAtMillis)
    }

    @Test
    fun parsesClockTimeReminder() {
        val parsed = ReminderParser.parse("напомни купить молоко в 11:30", now)
        val expected = LocalDateTime.of(2026, 4, 4, 11, 30)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        assertEquals("купить молоко", parsed?.title)
        assertEquals(expected, parsed?.triggerAtMillis)
    }

    @Test
    fun schedulesPastClockTimeForTomorrow() {
        val parsed = ReminderParser.parse("напомни купить хлеб в 09:00", now)
        val expected = LocalDateTime.of(2026, 4, 5, 9, 0)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        assertEquals(expected, parsed?.triggerAtMillis)
    }

    @Test
    fun rejectsReminderWithoutTitleOrValidTime() {
        assertNull(ReminderParser.parse("напомни в 25:99", now))
        assertNull(ReminderParser.parse("напомни купить хлеб", now))
    }
}
