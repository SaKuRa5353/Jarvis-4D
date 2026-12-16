package com.contest.offlineassistant.intents

import android.content.Context
import android.content.Intent as AndroidIntent
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import com.contest.offlineassistant.reminders.Reminder
import com.contest.offlineassistant.reminders.ReminderNotifications
import com.contest.offlineassistant.reminders.ReminderParser
import com.contest.offlineassistant.reminders.ReminderScheduler
import com.contest.offlineassistant.reminders.ReminderStore
import com.contest.offlineassistant.storage.JsonStore
import com.contest.offlineassistant.ui.HelpCategory
import com.contest.offlineassistant.ui.HelpItem
import com.contest.offlineassistant.utils.AppLogger
import com.contest.offlineassistant.utils.NameManager
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

data class PendingCommand(
    val intentName: String,
    val prompt: String,
    val fulfiller: (String) -> CommandResult
)

object IntentRouter {
    private const val NOTES_FILE = "notes.json"
    private const val SHOPPING_FILE = "shopping.json"
    private const val PURCHASED_SHOPPING_FILE = "shopping_purchased.json"
    private val editNoteTriggers = listOf(
        "отредактируй заметку",
        "редактировать заметку",
        "изменить заметку",
        "измени заметку",
        "исправь заметку",
        "поменяй заметку",
        "замени заметку"
    )
    private val createNoteTriggers = listOf(
        "создай заметку",
        "добавь заметку",
        "создать заметку",
        "запиши заметку",
        "сохрани заметку",
        "добавь запись",
        "заметка"
    )
    private val deleteNoteTriggers = listOf(
        "удали заметку",
        "стереть заметку",
        "удали запись",
        "убери заметку",
        "сотри заметку"
    )
    private val clearNotesTriggers = listOf(
        "удали все заметки",
        "удали заметки",
        "удали все записи",
        "очисти заметки",
        "очисти все заметки",
        "сотри все заметки",
        "сотри заметки"
    )
    private val showNoteTriggers = listOf(
        "покажи заметки",
        "покажи все заметки",
        "мои заметки",
        "список заметок",
        "что в заметках",
        "мои записи",
        "список записей"
    )
    private val findNoteTriggers = listOf(
        "найди заметку",
        "поиск заметки",
        "найти заметку",
        "поищи заметку",
        "поищи в заметках",
        "найди в заметках",
        "поиск в заметках"
    )

    // Маркеры, которые переводят команду заметок в режим «системные заметки» (MIUI).
    private val systemNotesMarkers = listOf(
        "на телефоне",
        "в системных заметках",
        "в системной заметке",
        "в приложении заметки",
        "в приложении заметок",
        "в телефоне",
        "системные заметки",
        "системную заметку",
        "системной заметке"
    )

    private val removeShoppingTriggers = listOf(
        "удали товар из списка покупок",
        "убери товар из списка покупок",
        "удали из списка покупок",
        "убери из списка покупок",
        "удали товар из списка продуктов",
        "убери товар из списка продуктов",
        "удали продукт из списка покупок",
        "убери продукт из списка покупок",
        "удали из списка продуктов",
        "убери из списка продуктов",
        "удали из списка",
        "убери из списка",
        "удали покупку",
        "убери покупку",
        "удали товар",
        "удали продукт",
        "убери товар",
        "убери продукт",
        "удали",
        "убери"
    )
    private val markShoppingTriggers = listOf(
        "отметь как купленное",
        "отметь как купленный",
        "пометь как купленное",
        "пометь купленным",
        "отметь купленным",
        "отметь как куплено",
        "пометь как куплено",
        "я купил",
        "я купила",
        "уже купил",
        "уже купила",
        "купил",
        "купила",
        "отметь",
        "пометь"
    )
    private val addShoppingTriggers = listOf(
        "добавь в список покупок",
        "добавь в список продуктов",
        "добавь покупку",
        "добавь продукт",
        "в список покупок",
        "в список продуктов",
        "не забудь купить",
        "купи"
    )
    private val showShoppingTriggers = listOf(
        "покажи список продуктов",
        "список продуктов",
        "что в списке продуктов",
        "покажи список покупок",
        "список покупок",
        "что в списке покупок",
        "что купить",
        "покажи покупки",
        "мои покупки",
        "покажи продукты"
    )
    private val showReminderTriggers = listOf(
        "покажи напоминания",
        "покажи все напоминания",
        "список напоминаний",
        "мои напоминания",
        "какие напоминания"
    )
    private val cancelReminderTriggers = listOf(
        "отмени напоминание",
        "отменить напоминание",
        "удали напоминание",
        "сними напоминание"
    )
    private val createReminderTriggers = listOf(
        "создай напоминание",
        "поставь напоминание",
        "добавь напоминание",
        "напомнить",
        "напомни"
    )

    private lateinit var appContext: Context
    private var lastCommandResult: CommandResult? = null
    var pendingCommand: PendingCommand? = null
        private set

    var onTimerFinishedListener: ((String) -> Unit)? = null
    private var activeCountDownTimer: CountDownTimer? = null
    private var activeRingtone: Ringtone? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        AppLauncher.init(context)
        NotesAppBridge.init(context)
        AppAliasStorage.init(context)
    }

    fun clearPendingCommand() {
        pendingCommand = null
    }

    fun getUserName(): String {
        if (!::appContext.isInitialized) return ""
        return NameManager.getUserName(appContext) ?: ""
    }

    fun saveUserName(name: String) {
        if (!::appContext.isInitialized) return
        NameManager.saveUserName(appContext, name)
    }

    // Порядок интентов: Отмена и специфичные команды проверяются ДО условных вызовов с фрагментами слов
    private val intents = listOf(
        // Заметки
        Intent("edit_note", editNoteTriggers) { text ->
            val isSystem = hasSystemMarker(text)
            if (isSystem) {
                editNoteSystem(text)
            } else {
                editNote(text)
            }
        },
        Intent("delete_note", deleteNoteTriggers + clearNotesTriggers) { text ->
            val norm = ParamParsers.normalize(text)
            if (clearNotesTriggers.any { norm.contains(it) }) {
                if (getNotes().isEmpty()) {
                    noteResult("У вас нет заметок", "📝 У вас нет заметок")
                } else {
                    requestConfirmation(
                        intentName = "confirm_clear_notes",
                        prompt = "Удалить все заметки? Скажите «да» или «нет».",
                        onConfirmed = {
                            if (clearAllNotes()) {
                                noteResult("Все заметки удалены", "🗑️ Все заметки очищены")
                            } else {
                                noteResult("Не удалось удалить заметки", "❌ Не удалось очистить заметки")
                            }
                        },
                        onCancelled = {
                            noteResult("Удаление заметок отменено", "❌ Удаление заметок отменено")
                        }
                    )
                }
            } else {
                val title = ParamParsers.extractAfter(text, deleteNoteTriggers)
                if (title.isNullOrBlank()) {
                    pendingCommand = PendingCommand("delete_note", "Какую заметку удалить?") { followUp ->
                        requestDeleteNote(followUp.trim())
                    }
                    noteResult("Какую заметку удалить?", "❓ Какую заметку удалить?")
                } else {
                    requestDeleteNote(title)
                }
            }
        },
        Intent("show_notes_phone", showNoteTriggers) { text ->
            // Системные заметки, если в команде есть маркер.
            if (hasSystemMarker(text)) {
                showNotesExternal()
            } else {
                // Иначе внутренние заметки.
                showNotesInternal()
            }
        },
        Intent("list_notes_phone", listOf(
            "прочитай заметки",
            "озвучь заметки",
            "прочитай список заметок",
            "озвучь список заметок",
            "прочитай заметки на телефоне",
            "озвучь заметки на телефоне",
            "что в заметках на телефоне",
            "покажи список заметок на телефоне"
        )) {
            listNotesSystem()
        },
        Intent("find_note", findNoteTriggers) { text ->
            val query = ParamParsers.extractAfter(text, findNoteTriggers)
            if (query.isNullOrBlank()) {
                pendingCommand = PendingCommand("find_note", "Что искать в заметках?") { followUp ->
                    val found = getNotes().filter { it.contains(followUp.trim(), ignoreCase = true) }
                    val speech = if (found.isEmpty()) "Заметки не найдены" else "Найдено заметок: ${found.size}"
                    val screen = if (found.isEmpty()) "🔍 Ничего не найдено" else "🔍 Найденные заметки:\n" + found.joinToString("\n• ", prefix = "• ")
                    noteResult(speech, screen)
                }
                noteResult("Что искать в заметках?", "❓ Что искать в заметках?")
            } else {
                val found = getNotes().filter { it.contains(query, ignoreCase = true) }
                val speech = if (found.isEmpty()) "Заметки по запросу $query не найдены" else "Найдено заметок: ${found.size}"
                val screen = if (found.isEmpty()) "🔍 Ничего не найдено по запросу: $query" else "🔍 Найденные заметки:\n" + found.joinToString("\n• ", prefix = "• ")
                noteResult(speech, screen)
            }
        },
        Intent("create_note", createNoteTriggers) { text ->
            val content = extractNoteContent(text, createNoteTriggers)
            val isSystem = hasSystemMarker(text)
            if (content.isNullOrBlank()) {
                pendingCommand = PendingCommand("create_note", "Какое название у заметки?") { followUp ->
                    if (isSystem) createNoteExternal(followUp.trim()) else createNoteInternal(followUp.trim())
                }
                noteResult("Какое название у заметки?", "❓ Какое название у заметки?")
            } else {
                if (isSystem) createNoteExternal(content) else createNoteInternal(content)
            }
        },

        // Отмена будильников и таймеров проверяется СТРОГО до установки!
        Intent("cancel_alarm", listOf("отмени будильник", "удали будильник", "выключи будильник", "сбрось будильник", "останови будильник")) {
            cancelSystemAlarms()
            val result = CommandResult("Будильник отменен", "⏰ Все будильники отменены")
            lastCommandResult = result
            result
        },
        Intent("cancel_timer", listOf("отмени таймер", "удали таймер", "выключи таймер", "сбрось таймер", "останови таймер", "стоп таймер")) {
            cancelActiveTimer()
            val result = CommandResult("Таймер отменен", "⏱️ Таймер остановлен и сброшен")
            lastCommandResult = result
            result
        },

        Intent("show_reminders", showReminderTriggers) {
            showReminders()
        },
        Intent("cancel_reminder", cancelReminderTriggers) { text ->
            val title = ParamParsers.extractAfter(text, cancelReminderTriggers)
            if (title.isNullOrBlank()) {
                requestCancelReminder("")
            } else {
                cancelReminder(title)
            }
        },
        Intent("create_reminder", createReminderTriggers) { text ->
            createReminder(text)
        },

        // Установка будильников и таймеров
        Intent("set_alarm", listOf("поставь будильник на", "поставь будильник", "установи будильник на", "установи будильник", "будильник на")) { text ->
            val time = ParamParsers.parseTime(text)
            if (time == null) {
                pendingCommand = PendingCommand("set_alarm", "На какое время поставить будильник?") { followUp ->
                    val parsedTime = ParamParsers.parseTime(followUp)
                    if (parsedTime != null) {
                        setSystemAlarm(parsedTime)
                        CommandResult("Будильник заведен в системе на $parsedTime", "⏰ Будильник установлен на $parsedTime")
                    } else {
                        CommandResult("Время не распознано. Будильник не установлен.", "⏰ Ошибка распознавания времени")
                    }
                }
                val result = CommandResult("На какое время поставить будильник?", "❓ На какое время поставить будильник?")
                lastCommandResult = result
                result
            } else {
                setSystemAlarm(time)
                val speech = "Будильник заведен в системе на $time"
                val screen = "⏰ Будильник установлен на $time"
                val result = CommandResult(speech, screen)
                lastCommandResult = result
                result
            }
        },
        Intent("set_timer", listOf("поставь таймер на", "поставь таймер", "установи таймер на", "установи таймер", "таймер на")) { text ->
            val duration = ParamParsers.parseDurationInSeconds(text)
            if (duration == null) {
                pendingCommand = PendingCommand("set_timer", "На сколько секунд или минут поставить таймер?") { followUp ->
                    val dur = ParamParsers.parseDurationInSeconds(followUp) ?: Pair(30000L, "30 сек")
                    setSystemTimer(dur.first, dur.second)
                    CommandResult("Таймер запущен на ${dur.second}", "⏱️ Таймер запущен на ${dur.second}")
                }
                val result = CommandResult("На сколько секунд или минут поставить таймер?", "❓ На сколько поставить таймер?")
                lastCommandResult = result
                result
            } else {
                setSystemTimer(duration.first, duration.second)
                val speech = "Таймер запущен на ${duration.second}"
                val screen = "⏱️ Таймер запущен на ${duration.second}"
                val result = CommandResult(speech, screen)
                lastCommandResult = result
                result
            }
        },

        // Имя пользователя
        Intent("set_name", listOf("меня зовут", "назови меня", "мое имя")) { text ->
            val name = ParamParsers.extractAfter(text, listOf("меня зовут", "назови меня", "мое имя")) ?: ""
            if (name.isNotBlank()) {
                saveUserName(name)
                val speech = "Приятно познакомиться, $name!"
                val screen = "🤝 Имя сохранено: $name"
                val result = CommandResult(speech, screen)
                lastCommandResult = result
                result
            } else {
                val currentName = getUserName()
                val speech = if (currentName.isNotBlank()) "Вас зовут $currentName" else "Вы еще не назвали свое имя"
                val screen = if (currentName.isNotBlank()) "👤 Имя: $currentName" else "👤 Имя не установлено"
                val result = CommandResult(speech, screen)
                lastCommandResult = result
                result
            }
        },

        // Управление списком покупок
        Intent(
            "clear_shopping",
            listOf(
                "очисти список покупок",
                "очисти список продуктов",
                "удали все покупки",
                "удали все товары из списка покупок",
                "удали все товары из списка продуктов"
            )
        ) {
            if (getShoppingItems().isEmpty() && getPurchasedShoppingItems().isEmpty()) {
                shoppingResult("Список покупок уже пуст", "🛒 Список покупок уже пуст")
            } else {
                clearShoppingConfirmation()
            }
        },
        Intent("remove_shopping", removeShoppingTriggers) { text ->
            val item = extractShoppingItem(text, removeShoppingTriggers)
            if (item.isNullOrBlank()) {
                pendingCommand = PendingCommand("remove_shopping", "Какой товар удалить из списка покупок?") { followUp ->
                    handleShoppingItemAction(followUp.trim(), markPurchased = false)
                }
                shoppingResult("Какой товар удалить из списка покупок?", "❓ Какой товар удалить?")
            } else {
                handleShoppingItemAction(item, markPurchased = false)
            }
        },
        Intent("mark_shopping_purchased", markShoppingTriggers) { text ->
            val item = extractShoppingItem(text, markShoppingTriggers)
            if (item.isNullOrBlank()) {
                pendingCommand = PendingCommand("mark_shopping_purchased", "Какой товар отметить купленным?") { followUp ->
                    handleShoppingItemAction(followUp.trim(), markPurchased = true)
                }
                shoppingResult("Какой товар отметить купленным?", "❓ Какой товар отметить купленным?")
            } else {
                handleShoppingItemAction(item, markPurchased = true)
            }
        },

        // Добавление и просмотр списка покупок
        Intent("add_shopping", addShoppingTriggers) { text ->
            val item = ParamParsers.extractAfter(text, addShoppingTriggers)
            if (item.isNullOrBlank()) {
                pendingCommand = PendingCommand("add_shopping", "Что добавить в список продуктов?") { followUp ->
                    val shoppingItem = followUp.trim()
                    saveShoppingItem(shoppingItem)
                    CommandResult("Добавлено в список покупок: $shoppingItem", "🛒 Список продуктов:\nДобавлено: $shoppingItem")
                }
                val result = CommandResult("Что добавить в список продуктов?", "❓ Что добавить в список продуктов?")
                lastCommandResult = result
                result
            } else {
                saveShoppingItem(item)
                shoppingResult("Добавлено в список продуктов: $item", "🛒 Список продуктов:\nДобавлено: $item")
            }
        },
        Intent("show_shopping", showShoppingTriggers) {
            val items = getShoppingItems()
            val purchasedItems = getPurchasedShoppingItems()
            val sections = buildList {
                if (items.isNotEmpty()) add("Купить: ${items.joinToString(", ")}")
                if (purchasedItems.isNotEmpty()) add("Уже куплено: ${purchasedItems.joinToString(", ")}")
            }
            if (sections.isEmpty()) {
                shoppingResult("Список покупок пуст", "🛒 Список покупок пуст")
            } else {
                val speech = sections.joinToString(". ")
                val screen = buildString {
                    appendLine("🛒 Список покупок:")
                    if (items.isNotEmpty()) {
                        appendLine("Нужно купить:")
                        append(items.joinToString("\n• ", prefix = "• "))
                    }
                    if (purchasedItems.isNotEmpty()) {
                        if (items.isNotEmpty()) appendLine()
                        appendLine("Куплено:")
                        append(purchasedItems.joinToString("\n• ", prefix = "• "))
                    }
                }.trimEnd()
                shoppingResult(speech, screen)
            }
        },

        // Навигация — явное построение маршрута
        Intent("navigation", listOf("проложи маршрут до", "маршрут до", "как доехать до", "проложи маршрут", "маршрут")) { text ->
            val address = ParamParsers.extractAfter(text, listOf("проложи маршрут до", "маршрут до", "как доехать до", "проложи маршрут", "маршрут"))
            if (address.isNullOrBlank()) {
                pendingCommand = PendingCommand("navigation", "Куда проложить маршрут?") { followUp ->
                    val dest = followUp.trim()
                    openOfflineMapRoute(dest)
                    CommandResult("Открываю карту для маршрута до $dest", "🗺️ Открытие карты: $dest")
                }
                val result = CommandResult("Куда проложить маршрут?", "❓ Куда проложить маршрут?")
                lastCommandResult = result
                result
            } else {
                openOfflineMapRoute(address)
                val speech = "Открываю карту для маршрута до $address"
                val screen = "🗺️ Открытие карты: $address"
                val result = CommandResult(speech, screen)
                lastCommandResult = result
                result
            }
        },
        Intent("where_am_i", listOf("где я", "мои координаты", "где мы")) {
            val coords = getLastKnownLocation()
            val speech = "Ваши координаты: $coords"
            val screen = "📍 Текущее местоположение (GPS):\n$coords"
            val result = CommandResult(speech, screen)
            lastCommandResult = result
            result
        },
        // Запуск установленных приложений по названию
        Intent(
            "launch_app",
            listOf(
                "запусти приложение", "открой приложение", "запусти", "открой", "включи приложение",
                "запусти программу", "открой программу"
            )
        ) { text ->
            handleLaunchApp(text)
        },
        // Обучение: «Запомни, что X — это Y»
        Intent("remember_app", listOf("запомни", "свяжи", "запомни приложение", "запомни что")) { text ->
            handleRememberApp(text)
        },
        Intent("battery", listOf("какой уровень батареи", "батарея", "заряд батареи", "сколько заряду")) {
            val level = if (::appContext.isInitialized) com.contest.offlineassistant.metrics.MetricsManager.getBatteryLevel() else 100
            val speech = "Уровень батареи $level процентов"
            val screen = "🔋 Уровень заряда батареи: $level%"
            val result = CommandResult(speech, screen)
            lastCommandResult = result
            result
        },
        Intent("time", listOf("который час", "сколько времени")) {
            val timeStr = android.text.format.DateFormat.format("HH:mm", System.currentTimeMillis()).toString()
            val result = CommandResult("Сейчас $timeStr", "Текущее время: $timeStr")
            lastCommandResult = result
            result
        },
        Intent("date", listOf("какая дата", "сегодняшняя дата", "какое сегодня число")) {
            val dateStr = android.text.format.DateFormat.format("dd.MM.yyyy", System.currentTimeMillis()).toString()
            val result = CommandResult("Сегодня $dateStr", "Сегодняшняя дата: $dateStr")
            lastCommandResult = result
            result
        },
        Intent("calculate", listOf(
            "посчитай", "посчитай сколько будет", "вычисли", "сколько будет",
            "сосчитай", "реши пример", "калькулятор"
        )) { text ->
            handleCalculation(text)
        },
        Intent("repeat", listOf("повтори последнюю команду", "повтори", "что ты сказал")) {
            val result = lastCommandResult ?: CommandResult("Нет предыдущей команды", "Нет предыдущей команды")
            result
        },
        Intent("help", listOf("помоги", "что ты умеешь", "команды", "справка")) {
            // Структурированная справка по категориям (для отображения в чате).
            val categories = listOf(
                HelpCategory(
                    title = "Приложения и обучение",
                    icon = "apps",
                    items = listOf(
                        HelpItem("Запустить приложение", "открой телеграм"),
                        HelpItem("Открыть YouTube / ВК", "запусти ютуб"),
                        HelpItem("Научить: «Запомни, что X — это Y»", "запомни что санлайт это sunlight")
                    )
                ),
                HelpCategory(
                    title = "Заметки",
                    icon = "notes",
                    items = listOf(
                        HelpItem("В приложении: создать заметку", "создай заметку купить хлеб"),
                        HelpItem("В приложении: показать заметки", "покажи заметки"),
                        HelpItem("На телефоне (MIUI): создать", "создай заметку на телефоне"),
                        HelpItem("На телефоне: озвучить список", "прочитай заметки на телефоне")
                    )
                ),
                HelpCategory(
                    title = "Покупки и напоминания",
                    icon = "shopping",
                    items = listOf(
                        HelpItem("Добавить в список покупок", "добавь в список покупок молоко"),
                        HelpItem("Показать список покупок", "покажи список покупок"),
                        HelpItem("Поставить будильник", "поставь будильник на 8 00"),
                        HelpItem("Напомнить о деле", "напомни купить хлеб в 18 30")
                    )
                ),
                HelpCategory(
                    title = "Навигация и GPS",
                    icon = "map",
                    items = listOf(
                        HelpItem("Проложить маршрут", "проложи маршрут до аптеки"),
                        HelpItem("Текущее местоположение", "где я")
                    )
                ),
                HelpCategory(
                    title = "Система и диалог",
                    icon = "system",
                    items = listOf(
                        HelpItem("Уровень заряда батареи", "какой уровень батареи"),
                        HelpItem("Который час", "который час"),
                        HelpItem("Посчитать (калькулятор)", "посчитай пять умножить на семь"),
                        HelpItem("Запомнить имя", "меня зовут Алексей")
                    )
                )
            )
            // Краткий текст для озвучки (а не весь список вслух).
            val speechText = "Я умею запускать приложения, управлять заметками и покупками, ставить будильники и напоминания, открывать карты и считать. Скажите «помоги» ещё раз, чтобы увидеть список команд."
            val result = CommandResult(
                speech = speechText,
                screenText = "Список команд по категориям",
                helpCategories = categories
            )
            lastCommandResult = result
            result
        },
        Intent("greeting", listOf("привет", "здравствуйте", "добрый день")) {
            val name = getUserName()
            val greetingStr = if (name.isNotBlank()) "Привет, $name! Чем могу помочь?" else "Привет! Чем могу помочь?"
            val result = CommandResult(greetingStr, greetingStr)
            lastCommandResult = result
            result
        }
    )

    fun route(text: String): CommandResult {
        val norm = ParamParsers.normalize(text)
        AppLogger.d("IntentRouter", "Входной текст: $text (норм: $norm)")

        val activePending = pendingCommand
        if (activePending != null) {
            AppLogger.d("IntentRouter", "Обработка диалогового контекста для ${activePending.intentName} с вводом: $text")
            pendingCommand = null

            if (norm == "отмена" || norm == "не надо" || norm == "стоп") {
                cancelActiveTimer()
                val cancelResult = CommandResult("Операция отменена", "❌ Операция отменена")
                lastCommandResult = cancelResult
                return cancelResult
            }

            val result = activePending.fulfiller.invoke(text)
            lastCommandResult = result
            return result
        }

        for (intent in intents) {
            for (pattern in intent.patterns) {
                if (norm.contains(pattern)) {
                    AppLogger.d("IntentRouter", "распознано: $text → ${intent.name}")
                    return intent.handler.invoke(text)
                }
            }
        }

        AppLogger.d("IntentRouter", "распознано: $text → unknown")
        val fallback = CommandResult(
            speech = "Команда не распознана",
            screenText = "❓ Не распознано: $text\nСкажите «помоги» для полного списка команд."
        )
        lastCommandResult = fallback
        return fallback
    }

    private fun setSystemAlarm(time: java.time.LocalTime) {
        if (!::appContext.isInitialized) return
        try {
            val intent = AndroidIntent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, time.hour)
                putExtra(AlarmClock.EXTRA_MINUTES, time.minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, "Офлайн Ассистент 4D")
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(AndroidIntent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            AppLogger.d("IntentRouter", "System alarm set for $time")
        } catch (e: Exception) {
            AppLogger.e("IntentRouter", "Failed to set system alarm", e)
        }
    }

    private fun cancelSystemAlarms() {
        if (!::appContext.isInitialized) return
        try {
            val intent = AndroidIntent(AlarmClock.ACTION_DISMISS_ALARM).apply {
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(AndroidIntent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        } catch (e: Exception) {
            AppLogger.e("IntentRouter", "Failed to dismiss alarms", e)
        }
    }

    private fun setSystemTimer(durationMs: Long, label: String) {
        if (!::appContext.isInitialized) return
        cancelActiveTimer()

        activeCountDownTimer = object : CountDownTimer(durationMs, 1000) {
            override fun onTick(millisUntilFinished: Long) {}
            override fun onFinish() {
                val msg = "Время вышло! Таймер на $label завершен."
                AppLogger.d("IntentRouter", msg)
                playAlertSoundFor5Seconds()
                onTimerFinishedListener?.invoke(msg)
            }
        }.start()
    }

    private fun playAlertSoundFor5Seconds() {
        if (!::appContext.isInitialized) return
        try {
            val alertUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

            stopAlertSound()
            activeRingtone = RingtoneManager.getRingtone(appContext, alertUri)
            activeRingtone?.play()

            // Автоматическое выключение мелодии строго через 5 секунд (5000 мс)
            Handler(Looper.getMainLooper()).postDelayed({
                stopAlertSound()
            }, 5000L)
        } catch (e: Exception) {
            AppLogger.e("IntentRouter", "Failed to play alert ringtone", e)
        }
    }

    private fun stopAlertSound() {
        try {
            activeRingtone?.stop()
            activeRingtone = null
        } catch (e: Exception) {
            AppLogger.e("IntentRouter", "Failed to stop ringtone", e)
        }
    }

    private fun cancelActiveTimer() {
        try {
            activeCountDownTimer?.cancel()
            activeCountDownTimer = null
        } catch (e: Exception) {
            AppLogger.e("IntentRouter", "Failed to cancel internal timer", e)
        }
        stopAlertSound()
    }

    /** Проверить, содержит ли команда маркер системных заметок. */
    private fun hasSystemMarker(text: String): Boolean {
        val norm = ParamParsers.normalize(text)
        return systemNotesMarkers.any { norm.contains(it) }
    }

    /** Удалить маркеры системных заметок из текста (для извлечения чистого содержимого). */
    private fun stripSystemMarkers(text: String): String {
        var result = text
        for (marker in systemNotesMarkers) {
            result = result.replace(marker, " ", ignoreCase = true)
        }
        return result.replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Извлечь содержимое заметки из команды:
     * 1) берём текст после триггера;
     * 2) убираем маркеры системных заметок (чтобы «на телефоне» не попало в текст).
     */
    private fun extractNoteContent(text: String, triggers: List<String>): String? {
        return ParamParsers.extractAfter(text, triggers)
            ?.let { stripSystemMarkers(it) }
            ?.ifBlank { null }
    }

    // Список слов, предваряющих название приложения, которые нужно отбросить.
    private val launchAppPrefixes = listOf(
        "запусти приложение", "открой приложение", "запусти", "открой",
        "включи приложение", "запусти программу", "открой программу"
    )

    // Список слов, предваряющих арифметическое выражение (их нужно отбросить).
    private val calculatePrefixes = listOf(
        "посчитай", "посчитай сколько будет", "вычисли", "сколько будет",
        "сосчитай", "реши пример", "калькулятор"
    )

    /** Обработка команды калькулятора. */
    private fun handleCalculation(text: String): CommandResult {
        // Убираем вводные слова, оставляя само выражение.
        var expression = text
        for (prefix in calculatePrefixes.sortedByDescending { it.length }) {
            val idx = expression.lowercase().indexOf(prefix)
            if (idx >= 0) {
                expression = expression.substring(idx + prefix.length).trim()
                break
            }
        }

        if (expression.isBlank()) {
            pendingCommand = PendingCommand("calculate", "Что посчитать? Например: «пять умножить на семь».") { followUp ->
                handleCalculation(followUp)
            }
            val result = CommandResult("Что посчитать?", "❓ Что посчитать? Например: «пять умножить на семь».")
            lastCommandResult = result
            return result
        }

        val calcResult = Calculator.evaluate(expression)
        if (calcResult == null) {
            val speech = "Не смог разобрать выражение. Скажите, например, «два плюс три»."
            val screen = "❌ Не удалось распознать выражение: $expression\nПример: «два плюс три», «пять умножить на семь»."
            val result = CommandResult(speech, screen)
            lastCommandResult = result
            return result
        }

        val formatted = Calculator.format(calcResult.value)
        val speech = "${calcResult.infix} будет $formatted"
        val screen = "🧮 ${calcResult.infix} = $formatted"
        val result = CommandResult(speech, screen)
        lastCommandResult = result
        return result
    }

    /** Обработка команды «Запомни, что X — это Y». */
    private fun handleRememberApp(text: String): CommandResult {
        var phrase = text
        // Убираем вводные слова.
        val prefixes = listOf("запомни приложение", "запомни что", "запомни", "свяжи")
        for (p in prefixes) {
            val norm = phrase.lowercase().replace('ё', 'е')
            val idx = norm.indexOf(p)
            if (idx >= 0) {
                phrase = phrase.substring(idx + p.length).trim()
                break
            }
        }

        // Разбиваем на две части по разделителям.
        val separators = listOf("это", "как", "означает", "с", "-", "—")
        var partA: String? = null
        var partB: String? = null
        for (sep in separators) {
            val idx = phrase.lowercase().indexOf(sep)
            if (idx > 0) {
                partA = phrase.substring(0, idx).trim()
                partB = phrase.substring(idx + sep.length).trim()
                break
            }
        }

        // Если разделителя нет — берём всё после «запомни» как одно.
        val phraseA = partA?.ifBlank { null }
        val phraseB = partB?.ifBlank { null }

        if (phraseA == null && phraseB == null) {
            pendingCommand = PendingCommand("remember_app", "Что запомнить? Скажите «Запомни, что [фраза] — это [приложение]».") { followUp ->
                handleRememberApp(followUp)
            }
            return commandResult("Что запомнить?", "❓ Скажите «Запомни, что [фраза] — это [приложение]».")
        }

        // Ищем, какая часть соответствует реальному приложению.
        val apps = AppLauncher.getInstalledApps()
        fun resolveTarget(phrase: String?): AppLauncher.AppInfo? {
            if (phrase == null) return null
            val ranked = AppLauncher.findRanked(phrase, apps)
            val top = ranked.firstOrNull()
            return if (top != null && top.score >= 0.60) top.app else null
        }

        val targetA = resolveTarget(phraseA)
        val targetB = resolveTarget(phraseB)

        // Определяем целевое приложение и голосовую фразу-синоним.
        val target: AppLauncher.AppInfo
        val aliasPhrase: String
        when {
            targetB != null -> {
                // B — реальное приложение, A — синоним.
                target = targetB
                aliasPhrase = phraseA ?: phraseB ?: ""
            }
            targetA != null -> {
                // A — реальное приложение, B — синоним.
                target = targetA
                aliasPhrase = phraseB ?: phraseA ?: ""
            }
            else -> {
                // Обе — не распознаны. Пробуем сопоставить A как алиас к чему-то.
                val fallback = AppLauncher.findBest(phraseB ?: phraseA ?: "")
                if (fallback != null) {
                    target = fallback
                    aliasPhrase = phraseA ?: phraseB ?: ""
                } else {
                    val result = CommandResult(
                        "Не удалось определить приложение. Назовите точное название.",
                        "❌ Не удалось определить приложение. Скажите «Запомни, что [фраза] — это [точное название приложения]»."
                    )
                    lastCommandResult = result
                    return result
                }
            }
        }

        // Сохраняем алиас.
        AppAliasStorage.save(aliasPhrase, target.packageName)

        val speech = "Запомнил: по команде «$aliasPhrase» буду открывать ${target.label}"
        val screen = "🧠 Запомнил: «$aliasPhrase» → ${target.label}"
        val result = CommandResult(speech, screen)
        lastCommandResult = result
        return result
    }

    private fun handleLaunchApp(text: String): CommandResult {
        val appName = extractAppName(text)
        if (appName.isNullOrBlank()) {
            pendingCommand = PendingCommand("launch_app", "Какое приложение запустить?") { followUp ->
                launchAppByName(followUp)
            }
            val result = CommandResult("Какое приложение запустить?", "❓ Какое приложение запустить?")
            lastCommandResult = result
            return result
        }
        return launchAppByName(appName)
    }

    /**
     * Извлечь название приложения из команды, убрав вводные слова.
     * Возвращает всю оставшуюся строку после самого длинного совпавшего
     * триггера, ничего не отсекая.
     */
    private fun extractAppName(text: String): String? {
        val norm = text.lowercase().replace('ё', 'е')

        // Ищем самый длинный совпавший триггер (чтобы «открой приложение»
        // предпочитался простому «открой»).
        val matched = launchAppPrefixes
            .filter { norm.contains(it) }
            .maxByOrNull { it.length }
            ?: return null

        val idx = norm.indexOf(matched)
        if (idx >= 0) {
            return norm.substring(idx + matched.length).trim().ifBlank { null }
        }
        return null
    }

    /** Основная логика запуска приложения по названию. */
    private fun launchAppByName(appName: String): CommandResult {
        val ranked = AppLauncher.findRanked(appName, AppLauncher.getInstalledApps())

        if (ranked.isEmpty()) {
            val result = CommandResult(
                "Приложение «$appName» не найдено",
                "❌ Приложение «$appName» не найдено.\nНаучите меня командой: «Запомни, что $appName — это [название приложения]»."
            )
            lastCommandResult = result
            return result
        }

        val top = ranked.first()

        // Уверенное совпадение — запускаем сразу.
        if (top.score >= 0.85) {
            val launched = AppLauncher.launch(top.app.packageName)
            val speech = if (launched) "Запускаю ${top.app.label}" else "Не удалось запустить ${top.app.label}"
            val screen = if (launched) "🚀 Запускаю: ${top.app.label}" else "❌ Не удалось запустить: ${top.app.label}"
            val result = CommandResult(speech, screen)
            lastCommandResult = result
            return result
        }

        // Сомнение — предлагаем уточнить (1–3 кандидата).
        val candidates = ranked.take(3)
        if (top.score >= 0.50) {
            val speech = "Точно не уверен, вы имели в виду: ${candidates.joinToString(", ") { "${candidates.indexOf(it) + 1}. ${it.app.label}" }}? Назовите номер, скажите «да», или скажите «нет», если в списке нет подходящего приложения."
            val screen = buildString {
                appendLine("❓ Точно не уверен, вы имели в виду:")
                candidates.forEachIndexed { index, c ->
                    appendLine("${index + 1}. ${c.app.label}")
                }
                append("Назовите номер, скажите «да» для первого, или «нет», если подходящего нет.")
            }
            val result = CommandResult(speech, screen)
            lastCommandResult = result
            pendingCommand = PendingCommand("launch_app_confirm", "Уточните приложение") { followUp ->
                resolveAppChoice(candidates.map { it.app }, followUp, rememberQuery = appName)
            }
            return result
        }

        // Ничего не найдено уверенно — предлагаем лучшее с инструкцией «запомни».
        val speech = "Приложение «$appName» не найдено. Самое похожее из установленных: ${candidates.joinToString(", ") { "${candidates.indexOf(it) + 1}. ${it.app.label}" }}. Если нужно открыть одно из них — назовите номер, либо скажите «нет» для отмены, либо научите меня командой: «Запомни, что $appName — это [название приложения]»."
        val screen = buildString {
            appendLine("❌ Приложение «$appName» не найдено. Самое похожее из установленных:")
            candidates.forEachIndexed { index, c ->
                appendLine("${index + 1}. ${c.app.label}")
            }
            append("Назовите номер, скажите «нет» для отмены, либо научите меня командой: «Запомни, что $appName — это [название приложения]».")
        }
        val result = CommandResult(speech, screen)
        lastCommandResult = result
        pendingCommand = PendingCommand("launch_app_confirm", "Уточните приложение") { followUp ->
            resolveAppChoice(candidates.map { it.app }, followUp, rememberQuery = appName)
        }
        return result
    }

    /**
     * Разобрать ответ пользователя: номер, «да» / «нет», или точное название.
     * При выборе запускает приложение и запоминает связку в [AppAliasStorage].
     */
    private fun resolveAppChoice(
        candidates: List<AppLauncher.AppInfo>,
        followUp: String,
        rememberQuery: String? = null
    ): CommandResult {
        val trimmed = followUp.trim().lowercase()

        // Отказ — пользователь сказал «нет» / «ничего из списка».
        if (trimmed == "нет" || trimmed == "не" || trimmed == "никакой" ||
            trimmed == "ничего" || trimmed == "не подходит" || trimmed == "ни одно"
        ) {
            val result = CommandResult(
                "Хорошо, отменяю поиск.",
                "❌ Поиск отменён."
            )
            lastCommandResult = result
            return result
        }

        var chosen: AppLauncher.AppInfo? = null

        // Номер: арабская цифра или русское числительное.
        val number = parseChoiceNumber(trimmed)
        if (number != null && number in 1..candidates.size) {
            chosen = candidates[number - 1]
        } else if (trimmed == "да" || trimmed == "ага" ||
            trimmed == "первое" || trimmed == "первый" || trimmed == "первая"
        ) {
            chosen = candidates.firstOrNull()
        } else {
            // Точное название среди кандидатов или по всему списку.
            chosen = candidates.firstOrNull { it.label.trim().equals(trimmed, ignoreCase = true) }
                ?: AppLauncher.findExact(trimmed)
        }

        if (chosen == null) {
            val result = CommandResult(
                "Не удалось определить приложение. Попробуйте ещё раз или скажите «нет» для отмены.",
                "❌ Не удалось определить приложение. Попробуйте назвать точнее или скажите «нет»."
            )
            lastCommandResult = result
            return result
        }

        val launched = AppLauncher.launch(chosen.packageName)
        // Запоминаем связку «запрос -> приложение».
        if (rememberQuery != null) {
            AppAliasStorage.save(rememberQuery, chosen.packageName)
        }
        val speech = if (launched) "Запускаю ${chosen.label}" else "Не удалось запустить ${chosen.label}"
        val screen = if (launched) "🚀 Запускаю: ${chosen.label}" else "❌ Не удалось запустить: ${chosen.label}"
        val result = CommandResult(speech, screen)
        lastCommandResult = result
        return result
    }

    /**
     * Распознать номер выбора: арабская цифра («1», «2») или русское
     * числительное («один», «два», «второй», «третье» и т.д.).
     * Возвращает число или null.
     */
    private fun parseChoiceNumber(text: String): Int? {
        val t = text.trim().lowercase()
        // Арабская цифра.
        t.toIntOrNull()?.let { if (it > 0) return it }

        // Русские числительные (порядковые и количественные).
        val map = mapOf(
            "один" to 1, "одна" to 1, "первый" to 1, "первое" to 1, "первая" to 1,
            "два" to 2, "две" to 2, "второй" to 2, "второе" to 2, "вторая" to 2,
            "три" to 3, "третий" to 3, "третье" to 3, "третья" to 3,
            "четыре" to 4, "четвертый" to 4, "четвертое" to 4,
            "пять" to 5, "пятый" to 5, "пятое" to 5
        )
        return map[t]
    }

    private fun openOfflineMapRoute(address: String) {
        if (!::appContext.isInitialized) return
        try {
            // Явный запуск режима НАВИГАЦИИ (google.navigation:q=...)
            val navUri = Uri.parse("google.navigation:q=" + Uri.encode(address))
            val navIntent = AndroidIntent(AndroidIntent.ACTION_VIEW, navUri).apply {
                addFlags(AndroidIntent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(navIntent)
            AppLogger.d("IntentRouter", "Opened navigation route to $address")
        } catch (e: Exception) {
            try {
                // Резервный вызов через geo: с меткой запроса
                val geoUri = Uri.parse("geo:0,0?q=" + Uri.encode(address))
                val mapIntent = AndroidIntent(AndroidIntent.ACTION_VIEW, geoUri).apply {
                    addFlags(AndroidIntent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(mapIntent)
            } catch (ex: Exception) {
                AppLogger.e("IntentRouter", "Failed to open map application", ex)
            }
        }
    }

    /** Создать заметку во внешнем приложении. */
    private fun createNoteExternal(noteText: String): CommandResult {
        val trimmed = noteText.trim()
        if (NotesAppBridge.createNote(trimmed)) {
            val appLabel = NotesAppBridge.findNotesApp()?.label ?: "Заметки"
            return noteResult(
                "Создаю заметку в «$appLabel»: $trimmed",
                "📝 Открываю «$appLabel» с заметкой:\n$trimmed"
            )
        }
        // Не удалось передать внешне — фолбэк во внутренние.
        createNoteInternal(trimmed)
        return noteResult(
            "Не удалось открыть внешнее приложение. Заметка сохранена в Джарвисе: $trimmed",
            "📝 Заметка сохранена в Джарвисе:\n$trimmed"
        )
    }

    /** Создать заметку во внутреннем хранилище Джарвиса. */
    private fun createNoteInternal(noteText: String): CommandResult {
        val trimmed = noteText.trim()
        if (trimmed.isBlank()) {
            return noteResult("Заметка пустая", "❌ Заметка пустая")
        }
        saveNote(trimmed)
        return noteResult("Заметка создана: $trimmed", "📝 Заметка создана:\n$trimmed")
    }

    /** Показать заметки из внешнего приложения. */
    private fun showNotesExternal(): CommandResult {
        if (NotesAppBridge.openNotesApp()) {
            val appLabel = NotesAppBridge.findNotesApp()?.label ?: "Заметки"
            return noteResult(
                "Открываю «$appLabel»",
                "📝 Открываю приложение заметок: $appLabel"
            )
        }
        return showNotesInternal()
    }

    /** Показать внутренние заметки Джарвиса. */
    private fun showNotesInternal(): CommandResult {
        val notes = getNotes()
        val speech = if (notes.isEmpty()) "У вас нет заметок" else "Ваши заметки: ${notes.joinToString(", ")}"
        val screen = if (notes.isEmpty()) "📝 У вас нет заметок" else "📝 Ваши заметки:\n" + notes.joinToString("\n• ", prefix = "• ")
        return noteResult(speech, screen)
    }

    /**
     * Прочитать список системных заметок через AccessibilityService.
     * Ставит команду в очередь и возвращает промежуточный ответ; итоговый список
     * придёт асинхронно через NotesAutomationManager.onNotesListReadyListener.
     */
    private fun listNotesSystem(): CommandResult {
        // Проверяем, есть ли вообще поддерживаемое приложение заметок.
        val notesApp = NotesAppBridge.findNotesApp()
        if (notesApp == null) {
            return noteResult(
                "На этом устройстве чтение системных заметок не поддерживается",
                "⚠️ На этом устройстве чтение системных заметок не поддерживается"
            )
        }

        val ok = NotesAppBridge.listNotesViaAccessibility()
        return if (ok) {
            noteResult(
                "Открываю заметки и читаю список",
                "📝 Читаю список заметок в приложении телефона…"
            )
        } else {
            noteResult(
                "Включите сервис специальных возможностей для чтения заметок",
                "⚠️ Включите сервис «Ассистент 4D — Заметки» в настройках доступности"
            )
        }
    }

    /**
     * Отредактировать заметку в системном приложении «Заметки» через AccessibilityService.
     * Извлекает searchQuery и, при необходимости, новый текст из команды.
     */
    private fun editNoteSystem(text: String): CommandResult {
        // Чистим от маркеров системных заметок.
        val cleaned = stripSystemMarkers(text)

        // Извлекаем searchQuery и newText из конструкции «... <старый> на <новый>».
        val body = ParamParsers.extractAfter(cleaned, editNoteTriggers).orEmpty()
        val separator = body.indexOf(" на ")
        val searchQuery: String
        val newText: String
        val append: Boolean
        if (separator >= 0) {
            searchQuery = body.substring(0, separator).trim()
            newText = body.substring(separator + " на ".length).trim()
            append = false
        } else {
            searchQuery = body.trim()
            newText = ""
            append = false
        }

        if (searchQuery.isBlank()) {
            pendingCommand = PendingCommand("edit_note_system", "Какую заметку отредактировать на телефоне?") { followUp ->
                editNoteSystem(followUp)
            }
            return noteResult("Какую заметку отредактировать?", "❓ Какую заметку отредактировать на телефоне?")
        }

        if (newText.isBlank()) {
            pendingCommand = PendingCommand("edit_note_system", "На что заменить заметку «$searchQuery»?") { followUp ->
                NotesAppBridge.editNoteViaAccessibility(searchQuery, followUp.trim(), append = false)
                noteResult(
                    "Открываю заметки для редактирования",
                    "📝 Редактирую заметку «$searchQuery» в приложении телефона"
                )
            }
            return noteResult("На что заменить заметку «$searchQuery»?", "❓ На что заменить заметку «$searchQuery»?")
        }

        val ok = NotesAppBridge.editNoteViaAccessibility(searchQuery, newText, append)
        return if (ok) {
            noteResult(
                "Открываю заметки для редактирования «$searchQuery»",
                "📝 Редактирую заметку «$searchQuery» в приложении телефона"
            )
        } else {
            noteResult(
                "Включите сервис специальных возможностей для редактирования заметок",
                "⚠️ Включите сервис «Ассистент 4D — Заметки» в настройках доступности"
            )
        }
    }

    // Заметки хранятся в JSON-файле notes.json (список строк)
    private fun saveNote(note: String) {
        if (!::appContext.isInitialized) return
        val notes = getNotes().toMutableList()
        if (!notes.contains(note)) {
            notes.add(note)
            JsonStore.saveStringArray(appContext, NOTES_FILE, notes)
        }
    }

    private fun deleteNote(title: String): Boolean {
        if (!::appContext.isInitialized) return false
        val notes = getNotes().toMutableList()
        val index = notes.indexOfFirst {
            ParamParsers.normalize(it) == ParamParsers.normalize(title)
        }
        if (index < 0) return false
        notes.removeAt(index)
        return JsonStore.saveStringArray(appContext, NOTES_FILE, notes)
    }

    private fun requestDeleteNote(query: String): CommandResult {
        if (query.isBlank()) {
            val prompt = "Какую заметку удалить?"
            pendingCommand = PendingCommand("delete_note_select", prompt) { followUp ->
                requestDeleteNote(followUp.trim())
            }
            return noteResult(prompt, "❓ $prompt")
        }

        val matches = findNoteMatches(getNotes(), query)
        if (matches.isEmpty()) {
            return noteResult("Заметка «$query» не найдена", "❌ Заметка «$query» не найдена")
        }
        if (matches.size > 1) {
            val prompt = "Нашёл несколько заметок. Назовите точный текст."
            pendingCommand = PendingCommand("delete_note_select", prompt) { followUp ->
                requestDeleteNote(followUp.trim())
            }
            return noteResult(
                "$prompt ${matches.joinToString("; ")}",
                "❓ $prompt\n• " + matches.joinToString("\n• ")
            )
        }

        val note = matches.single()
        return requestConfirmation(
            intentName = "confirm_delete_note",
            prompt = "Удалить заметку «$note»? Скажите «да» или «нет».",
            onConfirmed = {
                if (deleteNote(note)) {
                    noteResult("Заметка удалена: $note", "🗑️ Удалена заметка:\n$note")
                } else {
                    noteResult("Не удалось удалить заметку", "❌ Не удалось удалить заметку")
                }
            },
            onCancelled = {
                noteResult("Удаление заметки отменено", "❌ Удаление заметки отменено")
            }
        )
    }

    private fun clearAllNotes(): Boolean {
        if (!::appContext.isInitialized) return false
        return JsonStore.saveStringArray(appContext, NOTES_FILE, emptyList())
    }

    private fun getNotes(): List<String> {
        if (!::appContext.isInitialized) return emptyList()
        if (JsonStore.file(appContext, NOTES_FILE).exists()) {
            return JsonStore.loadStringArray(appContext, NOTES_FILE)
        }
        val notes = appContext
            .getSharedPreferences("offline_assistant_notes", Context.MODE_PRIVATE)
            .getStringSet("notes", emptySet())
            ?.toList()
            ?: emptyList()
        JsonStore.saveStringArray(appContext, NOTES_FILE, notes)
        return notes
    }

    private fun editNote(text: String): CommandResult {
        val body = ParamParsers.extractAfter(text, editNoteTriggers).orEmpty()
        val separator = body.indexOf(" на ")
        return if (separator >= 0) {
            val oldQuery = body.substring(0, separator).trim()
            val replacement = body.substring(separator + " на ".length).trim()
            handleEditNote(oldQuery, replacement)
        } else {
            handleEditNote(body, "")
        }
    }

    private fun handleEditNote(oldQuery: String, replacement: String): CommandResult {
        if (oldQuery.isBlank()) {
            val prompt = "Какую заметку изменить?"
            pendingCommand = PendingCommand("edit_note_select", prompt) { followUp ->
                handleEditNote(followUp.trim(), replacement)
            }
            return noteResult(prompt, "❓ $prompt")
        }

        val matches = findNoteMatches(getNotes(), oldQuery)
        if (matches.isEmpty()) {
            return noteResult(
                "Заметка «$oldQuery» не найдена",
                "❌ Заметка «$oldQuery» не найдена"
            )
        }
        if (matches.size > 1) {
            val prompt = "Нашёл несколько заметок. Назовите точный текст заметки."
            pendingCommand = PendingCommand("edit_note_select", prompt) { followUp ->
                handleEditNote(followUp.trim(), replacement)
            }
            return noteResult(
                "$prompt ${matches.joinToString("; ")}",
                "❓ $prompt\n• " + matches.joinToString("\n• ")
            )
        }

        val oldNote = matches.single()
        if (replacement.isBlank()) {
            val prompt = "На что заменить заметку «$oldNote»?"
            pendingCommand = PendingCommand("edit_note_content", prompt) { followUp ->
                handleEditNote(oldNote, followUp.trim())
            }
            return noteResult(prompt, "❓ $prompt")
        }
        if (!::appContext.isInitialized || !replaceNote(oldNote, replacement)) {
            return noteResult("Не удалось обновить заметку", "❌ Не удалось обновить заметку")
        }
        return noteResult(
            "Заметка обновлена: $replacement",
            "📝 Заметка обновлена:\nБыло: $oldNote\nСтало: $replacement"
        )
    }

    private fun replaceNote(oldNote: String, replacement: String): Boolean {
        if (!::appContext.isInitialized || replacement.isBlank()) return false
        val notes = getNotes().toMutableList()
        val index = notes.indexOfFirst {
            ParamParsers.normalize(it) == ParamParsers.normalize(oldNote)
        }
        if (index < 0) return false
        notes[index] = replacement
        return JsonStore.saveStringArray(appContext, NOTES_FILE, notes)
    }

    private fun noteResult(speech: String, screen: String): CommandResult {
        val result = CommandResult(speech, screen)
        lastCommandResult = result
        return result
    }

    private fun requestConfirmation(
        intentName: String,
        prompt: String,
        onConfirmed: () -> CommandResult,
        onCancelled: () -> CommandResult
    ): CommandResult {
        pendingCommand = confirmationCommand(intentName, prompt, onConfirmed, onCancelled)
        return commandResult(prompt, "❓ $prompt")
    }

    private fun confirmationCommand(
        intentName: String,
        prompt: String,
        onConfirmed: () -> CommandResult,
        onCancelled: () -> CommandResult
    ): PendingCommand =
        PendingCommand(intentName, prompt) { answer ->
            when (ConfirmationParser.parse(answer)) {
                ConfirmationAnswer.YES -> onConfirmed()
                ConfirmationAnswer.NO -> onCancelled()
                ConfirmationAnswer.UNCLEAR -> {
                    val retryPrompt = "Не расслышал ответ. Скажите «да» или «нет»."
                    pendingCommand = confirmationCommand(
                        intentName,
                        prompt,
                        onConfirmed,
                        onCancelled
                    )
                    commandResult(retryPrompt, "❓ $retryPrompt")
                }
            }
        }

    private fun commandResult(speech: String, screen: String): CommandResult {
        val result = CommandResult(speech, screen)
        lastCommandResult = result
        return result
    }

    internal fun findNoteMatches(notes: List<String>, query: String): List<String> {
        val normalizedQuery = ParamParsers.normalize(query)
        if (normalizedQuery.isBlank()) return emptyList()
        val exactMatches = notes.filter {
            ParamParsers.normalize(it) == normalizedQuery
        }
        return exactMatches.ifEmpty {
            notes.filter { ParamParsers.normalize(it).contains(normalizedQuery) }
        }
    }

    // Список покупок хранится в JSON-файле shopping.json (список строк)
    private fun saveShoppingItem(item: String) {
        if (!::appContext.isInitialized) return
        val items = getShoppingItems().toMutableList()
        val normalizedItem = ParamParsers.normalize(item)
        if (items.any { ParamParsers.normalize(it) == normalizedItem }) return

        val purchasedItems = getPurchasedShoppingItems().toMutableList()
        val wasPurchased = purchasedItems.removeAll {
            ParamParsers.normalize(it) == normalizedItem
        }
        if (wasPurchased) {
            JsonStore.saveStringArray(appContext, PURCHASED_SHOPPING_FILE, purchasedItems)
        }
        items.add(item)
        JsonStore.saveStringArray(appContext, SHOPPING_FILE, items)
    }

    private fun getShoppingItems(): List<String> {
        if (!::appContext.isInitialized) return emptyList()
        if (JsonStore.file(appContext, SHOPPING_FILE).exists()) {
            return JsonStore.loadStringArray(appContext, SHOPPING_FILE)
        }
        val items = appContext
            .getSharedPreferences("offline_assistant_shopping", Context.MODE_PRIVATE)
            .getStringSet("items", emptySet())
            ?.toList()
            ?: emptyList()
        JsonStore.saveStringArray(appContext, SHOPPING_FILE, items)
        return items
    }

    private fun getPurchasedShoppingItems(): List<String> {
        if (!::appContext.isInitialized) return emptyList()
        return JsonStore.loadStringArray(appContext, PURCHASED_SHOPPING_FILE)
    }

    private fun extractShoppingItem(text: String, triggers: List<String>): String? {
        var item = ParamParsers.extractAfter(text, triggers)?.trim() ?: return null
        val suffixes = listOf(
            "из списка покупок",
            "из списка продуктов",
            "как купленное",
            "как купленный",
            "купленным",
            "купленное",
            "купленный"
        )
        val suffix = suffixes.firstOrNull { item.endsWith(it) }
        if (suffix != null) item = item.removeSuffix(suffix).trim()
        if (item.startsWith("товар ")) item = item.removePrefix("товар ").trim()
        return item.takeIf { it.isNotBlank() && it != "товар" }
    }

    private fun requestShoppingItem(markPurchased: Boolean): CommandResult {
        val intentName = if (markPurchased) "mark_shopping_purchased" else "remove_shopping"
        val prompt = if (markPurchased) {
            "Какой товар отметить купленным?"
        } else {
            "Какой товар удалить из списка покупок?"
        }
        pendingCommand = PendingCommand(intentName, prompt) { followUp ->
            handleShoppingItemAction(followUp.trim(), markPurchased)
        }
        return shoppingResult(prompt, "❓ $prompt")
    }

    private fun handleShoppingItemAction(query: String, markPurchased: Boolean): CommandResult {
        val normalizedQuery = ParamParsers.normalize(query)
        if (normalizedQuery.isBlank()) return requestShoppingItem(markPurchased)

        val activeItems = getShoppingItems().toMutableList()
        val purchasedItems = getPurchasedShoppingItems().toMutableList()
        val matches = findShoppingMatches(activeItems + purchasedItems, normalizedQuery)

        if (matches.isEmpty()) {
            val speech = "Товар «$query» не найден в списке покупок"
            return shoppingResult(speech, "❌ $speech")
        }
        if (matches.size > 1) {
            val prompt = "Нашлось несколько товаров. Назовите точный товар."
            pendingCommand = PendingCommand("shopping_item_select", prompt) { followUp ->
                handleShoppingItemAction(followUp.trim(), markPurchased)
            }
            return shoppingResult(
                "$prompt ${matches.joinToString("; ")}",
                "❓ $prompt\n• " + matches.joinToString("\n• ")
            )
        }

        val item = matches.single()
        val normalizedItem = ParamParsers.normalize(item)
        val isPurchased = purchasedItems.any { ParamParsers.normalize(it) == normalizedItem }
        if (markPurchased && isPurchased) {
            return shoppingResult(
                "Товар «$item» уже отмечен купленным",
                "✅ Товар уже куплен: $item"
            )
        }

        if (!markPurchased) return requestShoppingRemoval(item)

        activeItems.removeAll { ParamParsers.normalize(it) == normalizedItem }
        purchasedItems.removeAll { ParamParsers.normalize(it) == normalizedItem }
        purchasedItems.add(item)

        if (::appContext.isInitialized) {
            JsonStore.saveStringArray(appContext, SHOPPING_FILE, activeItems)
            JsonStore.saveStringArray(appContext, PURCHASED_SHOPPING_FILE, purchasedItems)
        }

        return shoppingResult("Отметил купленным: $item", "✅ Куплено: $item")
    }

    private fun requestShoppingRemoval(item: String): CommandResult =
        requestConfirmation(
            intentName = "confirm_remove_shopping",
            prompt = "Удалить товар «$item» из списка? Скажите «да» или «нет».",
            onConfirmed = { deleteShoppingItem(item) },
            onCancelled = {
                shoppingResult("Удаление товара отменено", "❌ Удаление товара отменено")
            }
        )

    private fun deleteShoppingItem(item: String): CommandResult {
        if (!::appContext.isInitialized) {
            return shoppingResult("Не удалось удалить товар", "❌ Хранилище недоступно")
        }
        val normalizedItem = ParamParsers.normalize(item)
        val activeItems = getShoppingItems().toMutableList()
        val purchasedItems = getPurchasedShoppingItems().toMutableList()
        val exists = (activeItems + purchasedItems)
            .any { ParamParsers.normalize(it) == normalizedItem }
        if (!exists) {
            return shoppingResult("Товар «$item» не найден в списке", "❌ Товар не найден")
        }

        activeItems.removeAll { ParamParsers.normalize(it) == normalizedItem }
        purchasedItems.removeAll { ParamParsers.normalize(it) == normalizedItem }
        val activeSaved = JsonStore.saveStringArray(appContext, SHOPPING_FILE, activeItems)
        val purchasedSaved = JsonStore.saveStringArray(
            appContext,
            PURCHASED_SHOPPING_FILE,
            purchasedItems
        )
        return if (activeSaved && purchasedSaved) {
            shoppingResult("Удалил из списка покупок: $item", "🗑️ Удалено: $item")
        } else {
            shoppingResult("Не удалось удалить товар", "❌ Ошибка сохранения")
        }
    }

    private fun clearShoppingConfirmation(): CommandResult =
        requestConfirmation(
            intentName = "confirm_clear_shopping",
            prompt = "Удалить все товары, включая уже купленные? Скажите «да» или «нет».",
            onConfirmed = {
                if (!::appContext.isInitialized) {
                    shoppingResult("Не удалось очистить список", "❌ Хранилище недоступно")
                } else {
                    val activeSaved = JsonStore.saveStringArray(appContext, SHOPPING_FILE, emptyList())
                    val purchasedSaved = JsonStore.saveStringArray(
                        appContext,
                        PURCHASED_SHOPPING_FILE,
                        emptyList()
                    )
                    if (activeSaved && purchasedSaved) {
                        shoppingResult("Список покупок очищен", "🗑️ Список покупок очищен")
                    } else {
                        shoppingResult("Не удалось очистить список", "❌ Ошибка сохранения")
                    }
                }
            },
            onCancelled = {
                shoppingResult("Очистка списка отменена", "❌ Очистка списка отменена")
            }
        )

    private fun shoppingResult(speech: String, screen: String): CommandResult {
        val result = CommandResult(speech, screen)
        lastCommandResult = result
        return result
    }

    private fun createReminder(text: String): CommandResult {
        val reminderText = ParamParsers.extractAfter(
            text,
            createReminderTriggers
        ) ?: text
        val parsed = ReminderParser.parse(reminderText)
        if (parsed == null) {
            val prompt = "Что и когда напомнить? Например: «напомни купить хлеб в 18:30» или «напомни через 10 минут купить хлеб»."
            pendingCommand = PendingCommand("create_reminder", prompt) { followUp ->
                createReminder(followUp)
            }
            return reminderResult(prompt, "❓ $prompt")
        }
        if (!::appContext.isInitialized) {
            return reminderResult("Не удалось сохранить напоминание", "❌ Хранилище недоступно")
        }

        val reminder = Reminder(
            id = UUID.randomUUID().toString(),
            title = parsed.title,
            triggerAtMillis = parsed.triggerAtMillis
        )
        if (!ReminderStore.add(appContext, reminder)) {
            return reminderResult("Не удалось сохранить напоминание", "❌ Ошибка сохранения")
        }
        if (!ReminderScheduler.schedule(appContext, reminder)) {
            ReminderStore.remove(appContext, reminder.id)
            return reminderResult("Не удалось поставить напоминание", "❌ Ошибка планирования")
        }

        val needsPermission = ReminderNotifications.needsRuntimePermission(appContext)
        val speech = when {
            ReminderNotifications.canPostNotifications(appContext) ->
                "Напомню: ${parsed.title}"
            needsPermission ->
                "Напоминание сохранено. Разрешите уведомления, чтобы получить его."
            else ->
                "Напоминание сохранено, но уведомления отключены в настройках."
        }
        return CommandResult(
            speech = speech,
            screenText = "🔔 Напоминание установлено:\n${parsed.title}",
            requestNotificationPermission = needsPermission
        ).also { lastCommandResult = it }
    }

    private fun showReminders(): CommandResult {
        if (!::appContext.isInitialized) {
            return reminderResult("Напоминаний пока нет", "🔔 Напоминаний пока нет")
        }
        val reminders = ReminderStore.load(appContext).sortedBy { it.triggerAtMillis }
        if (reminders.isEmpty()) {
            return reminderResult("Напоминаний пока нет", "🔔 Напоминаний пока нет")
        }

        val formatter = DateTimeFormatter.ofPattern("dd.MM HH:mm", Locale.getDefault())
        val lines = reminders.map { reminder ->
            val time = Instant.ofEpochMilli(reminder.triggerAtMillis)
                .atZone(ZoneId.systemDefault())
                .format(formatter)
            "$time — ${reminder.title}"
        }
        return reminderResult(
            "Ваши напоминания: ${lines.joinToString(". ")}",
            "🔔 Напоминания:\n" + lines.joinToString("\n• ", prefix = "• ")
        )
    }

    private fun cancelReminder(query: String): CommandResult = requestCancelReminder(query)

    private fun requestCancelReminder(query: String): CommandResult {
        if (!::appContext.isInitialized) {
            return reminderResult("Напоминание не найдено", "❌ Напоминание не найдено")
        }
        if (query.isBlank()) {
            val prompt = "Какое напоминание отменить?"
            pendingCommand = PendingCommand("cancel_reminder_select", prompt) { followUp ->
                requestCancelReminder(followUp.trim())
            }
            return reminderResult(prompt, "❓ $prompt")
        }

        val reminders = ReminderStore.load(appContext)
        val normalizedQuery = ParamParsers.normalize(query)
        val exactMatches = reminders.filter {
            ParamParsers.normalize(it.title) == normalizedQuery
        }
        val matches = exactMatches.ifEmpty {
            reminders.filter {
                ParamParsers.normalize(it.title).contains(normalizedQuery)
            }
        }
        if (matches.isEmpty()) {
            return reminderResult(
                "Напоминание «$query» не найдено",
                "❌ Напоминание «$query» не найдено"
            )
        }
        if (matches.size > 1) {
            val prompt = "Нашлось несколько напоминаний. Назовите точное."
            pendingCommand = PendingCommand("cancel_reminder_select", prompt) { followUp ->
                requestCancelReminder(followUp.trim())
            }
            return reminderResult(
                "$prompt ${matches.joinToString("; ") { it.title }}",
                "❓ $prompt\n• " + matches.joinToString("\n• ") { it.title }
            )
        }

        val reminder = matches.single()
        return requestConfirmation(
            intentName = "confirm_cancel_reminder",
            prompt = "Отменить напоминание «${reminder.title}»? Скажите «да» или «нет».",
            onConfirmed = { confirmCancelReminder(reminder) },
            onCancelled = {
                reminderResult("Отмена напоминания отменена", "❌ Напоминание оставлено")
            }
        )
    }

    private fun confirmCancelReminder(reminder: Reminder): CommandResult {
        if (!::appContext.isInitialized || !ReminderStore.remove(appContext, reminder.id)) {
            return reminderResult("Не удалось отменить напоминание", "❌ Ошибка сохранения")
        }
        ReminderScheduler.cancel(appContext, reminder.id)
        return reminderResult(
            "Напоминание отменено: ${reminder.title}",
            "🗑️ Напоминание отменено:\n${reminder.title}"
        )
    }

    private fun reminderResult(speech: String, screen: String): CommandResult {
        val result = CommandResult(speech, screen)
        lastCommandResult = result
        return result
    }

    internal fun findShoppingMatches(items: List<String>, query: String): List<String> {
        val normalizedQuery = ParamParsers.normalize(query)
        if (normalizedQuery.isBlank()) return emptyList()
        return items
            .distinctBy { ParamParsers.normalize(it) }
            .filter { ParamParsers.normalize(it).contains(normalizedQuery) }
    }

    private fun getLastKnownLocation(): String {
        if (!::appContext.isInitialized) return "Широта: 55.7558, Долгота: 37.6173"
        try {
            val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
            val providers = locationManager.getProviders(true)
            var bestLocation: android.location.Location? = null
            for (provider in providers) {
                val loc = locationManager.getLastKnownLocation(provider) ?: continue
                if (bestLocation == null || loc.accuracy < bestLocation.accuracy) {
                    bestLocation = loc
                }
            }
            if (bestLocation != null) {
                return "Широта: ${String.format("%.4f", bestLocation.latitude)}, Долгота: ${String.format("%.4f", bestLocation.longitude)}"
            }
        } catch (e: Exception) {
            AppLogger.e("IntentRouter", "Error getting location", e)
        }
        return "GPS координаты недоступны (включите геолокацию)"
    }
}
