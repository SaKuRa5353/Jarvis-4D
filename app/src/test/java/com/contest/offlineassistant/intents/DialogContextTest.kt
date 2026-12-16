package com.contest.offlineassistant.intents

import org.junit.Assert.*
import org.junit.Test

class DialogContextTest {

    @Test
    fun testAlarmClarificationFlow() {
        IntentRouter.clearPendingCommand()

        // Шаг 1: Пользователь говорит неполную команду
        val res1 = IntentRouter.route("поставь будильник")
        assertEquals("Какое время у будильника должно вызывать уточнение", "На какое время поставить будильник?", res1.speech)
        assertNotNull("Ожидается активный диалоговый контекст", IntentRouter.pendingCommand)
        assertEquals("set_alarm", IntentRouter.pendingCommand?.intentName)

        // Шаг 2: Пользователь отвечает уточнением
        val res2 = IntentRouter.route("на 7:30")
        assertTrue("Будильник должен установиться на 07:30", res2.speech.contains("07:30"))
        assertNull("Контекст должен быть очищен после выполнения", IntentRouter.pendingCommand)
    }

    @Test
    fun testNoteClarificationFlow() {
        IntentRouter.clearPendingCommand()

        // Шаг 1: Неполная команда заметки
        val res1 = IntentRouter.route("создай заметку")
        assertEquals("Какое название у заметки?", res1.speech)
        assertNotNull(IntentRouter.pendingCommand)

        // Шаг 2: Ввод названия
        val res2 = IntentRouter.route("купить молока")
        assertTrue(res2.speech.contains("купить молока"))
        assertNull(IntentRouter.pendingCommand)
    }

    @Test
    fun testCancellationFlow() {
        IntentRouter.clearPendingCommand()

        // Шаг 1: Запрос маршрута без адреса
        val res1 = IntentRouter.route("проложи маршрут")
        assertEquals("Куда проложить маршрут?", res1.speech)
        assertNotNull(IntentRouter.pendingCommand)

        // Шаг 2: Отмена операции
        val res2 = IntentRouter.route("отмена")
        assertEquals("Операция отменена", res2.speech)
        assertNull(IntentRouter.pendingCommand)
    }

    @Test
    fun testMarkShoppingItemClarificationFlow() {
        IntentRouter.clearPendingCommand()

        val prompt = IntentRouter.route("отметь как купленное")
        assertEquals("Какой товар отметить купленным?", prompt.speech)
        assertEquals("mark_shopping_purchased", IntentRouter.pendingCommand?.intentName)

        val result = IntentRouter.route("молоко")
        assertTrue(result.speech.contains("Товар «молоко» не найден"))
        assertNull(IntentRouter.pendingCommand)
    }

    @Test
    fun testRemoveShoppingItemClarificationFlow() {
        IntentRouter.clearPendingCommand()

        val prompt = IntentRouter.route("удали товар")
        assertEquals("Какой товар удалить из списка покупок?", prompt.speech)
        assertEquals("remove_shopping", IntentRouter.pendingCommand?.intentName)

        val result = IntentRouter.route("молоко")
        assertTrue(result.speech.contains("Товар «молоко» не найден"))
        assertNull(IntentRouter.pendingCommand)
    }

    @Test
    fun testEditNoteClarificationFlow() {
        IntentRouter.clearPendingCommand()

        val prompt = IntentRouter.route("измени заметку")
        assertEquals("Какую заметку изменить?", prompt.speech)
        assertEquals("edit_note_select", IntentRouter.pendingCommand?.intentName)

        val result = IntentRouter.route("купить молоко")
        assertTrue(result.speech.contains("Заметка «купить молоко» не найдена"))
        assertNull(IntentRouter.pendingCommand)
    }

    @Test
    fun testNoteAndShoppingAliasesAreRouted() {
        IntentRouter.clearPendingCommand()

        assertEquals("У вас нет заметок", IntentRouter.route("что в заметках").speech)
        assertEquals("Список покупок пуст", IntentRouter.route("покажи покупки").speech)
    }

    @Test
    fun testReminderAliasesAreRouted() {
        IntentRouter.clearPendingCommand()

        assertEquals("Напоминаний пока нет", IntentRouter.route("какие напоминания").speech)
    }
}
