package com.contest.offlineassistant.ui

/**
 * Структурированная справка: категории команд с примерами.
 * Используется для отображения в чате вместо «простыни» текста.
 */
data class HelpCategory(
    /** Название категории (например, «Заметки»). */
    val title: String,
    /** Ключ иконки категории (для маппинга на vector-иконку в UI). */
    val icon: String,
    /** Команды этой категории. */
    val items: List<HelpItem>
)

data class HelpItem(
    /** Читаемое описание команды. */
    val description: String,
    /** Готовая фраза-пример (подставляется в поле ввода по тапу). */
    val example: String? = null
)
