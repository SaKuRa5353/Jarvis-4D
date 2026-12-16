package com.contest.offlineassistant.intents

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.contest.offlineassistant.utils.AppLogger

/**
 * Сервис специальных возможностей для автоматизации действий в приложении
 * «Заметки» (Xiaomi / MIUI / HyperOS, пакет `com.miui.notes`).
 *
 * !!! ВАЖНО !!!
 * Использование AccessibilityService для управления другими приложениями
 * ЗАПРЕЩЕНО политикой Google Play. Данная реализация предназначена только
 * для локального/личного использования и НЕ должна попадать в опубликованную
 * версию приложения. Google может отклонить или заблокировать приложение.
 *
 * Идентификаторы ресурсов подогнаны под реальную структуру MIUI Заметок
 * (проверено на устройстве, see uiautomator dump).
 */
class NotesAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * Пакеты приложений заметок, которые поддерживает сервис.
     * Для MIUI используются точные id; для остальных — обобщённый поиск по классам.
     */
    private val supportedPackages = setOf(
        NotesIntentHelper.MIUI_NOTES_PACKAGE,
        "com.google.android.keep",
        "com.android.notes",
        "com.samsung.android.notes"
    )

    // Реальные идентификаторы MIUI Заметок (com.miui.notes).
    private object Ids {
        const val NOTE_ADD = "note_add"          // кнопка «Добавить заметку»
        const val NOTE_GROUP = "note_group"      // карточка заметки в списке
        const val PREVIEW = "preview"            // превью текста заметки
        const val DONE = "done"                  // кнопка «Готово» (сохранение)
        const val HOME = "home"                  // кнопка «Назад»
    }

    // Тексты / contentDescription, по которым ищем элементы.
    private object Texts {
        const val CREATE_DESC = "добавить заметку"
        const val DONE_DESC = "готово"
        const val BACK_DESC = "назад"
        const val DELETE_TEXT = "удалить"
        const val TITLE_PLACEHOLDER = "заголовок"
        const val SAVE_TEXT = "сохранить"
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return

        val action = NotesAutomationManager.currentAction.value ?: return
        val root = rootInActiveWindow ?: return
        val packageName = event.packageName?.toString() ?: return

        // Работаем только внутри поддерживаемых приложений заметок.
        if (packageName !in supportedPackages) return

        try {
            when (action) {
                is NotesAutomationManager.Action.CreateAndSave ->
                    handleCreateAndSave(root, action)
                is NotesAutomationManager.Action.EditNote ->
                    handleEditNote(root, action)
                is NotesAutomationManager.Action.ListNotes ->
                    handleListNotes(root)
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "Error handling action $action", e)
            NotesAutomationManager.complete(
                NotesAutomationManager.Result.Failure(e.localizedMessage ?: "Ошибка автоматизации")
            )
        } finally {
            root.recycle()
        }
    }

    override fun onInterrupt() {
        NotesAutomationManager.clear()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        AppLogger.d(TAG, "Accessibility service connected")
    }

    // --------------------------------------------------------------------------
    // CREATE_AND_SAVE
    // --------------------------------------------------------------------------

    private fun handleCreateAndSave(
        root: AccessibilityNodeInfo,
        action: NotesAutomationManager.Action.CreateAndSave
    ) {
        // 1) На главном экране ищем кнопку «Добавить заметку» (note_add).
        val createButton = findById(root, Ids.NOTE_ADD)
            ?: findByDesc(root, Texts.CREATE_DESC)

        if (createButton != null) {
            performClick(createButton)
            // Даём UI открыть редактор, затем заполняем поля.
            mainHandler.postDelayed({
                val editorRoot = rootInActiveWindow ?: return@postDelayed
                try {
                    fillNoteAndSave(editorRoot, action)
                } catch (e: Exception) {
                    AppLogger.e(TAG, "Failed to fill note", e)
                } finally {
                    editorRoot.recycle()
                }
            }, 800L)
        } else {
            // Возможно, редактор уже открыт (например, заметка создаётся повторно).
            val editorRoot = rootInActiveWindow
            if (editorRoot != null) {
                fillNoteAndSave(editorRoot, action)
            } else {
                NotesAutomationManager.complete(
                    NotesAutomationManager.Result.Failure("Не найдена кнопка создания заметки")
                )
            }
        }
    }

    /** Заполнить заголовок и текст в открытом редакторе и сохранить. */
    private fun fillNoteAndSave(root: AccessibilityNodeInfo, action: NotesAutomationManager.Action.CreateAndSave) {
        // Заголовок — EditText (без id), placeholder "Заголовок".
        if (action.title.isNotBlank()) {
            val titleField = findTitleField(root)
            titleField?.let { setText(it, action.title) }
        }

        // Текст — EditText внутри WebView. Ищем любой EditText (кроме заголовка)
        // либо по focused/focusable.
        if (action.content.isNotBlank()) {
            val bodyField = findBodyField(root)
            bodyField?.let { setText(it, action.content) }
        }

        // Сохранить (done / «Готово»).
        mainHandler.postDelayed({
            val finalRoot = rootInActiveWindow ?: return@postDelayed
            try {
                val doneButton = findById(finalRoot, Ids.DONE)
                    ?: findByDesc(finalRoot, Texts.DONE_DESC)
                    ?: findByText(finalRoot, Texts.SAVE_TEXT)

                if (doneButton != null) {
                    performClick(doneButton)
                    NotesAutomationManager.complete(NotesAutomationManager.Result.Success)
                } else {
                    NotesAutomationManager.complete(
                        NotesAutomationManager.Result.Failure("Не найдена кнопка сохранения")
                    )
                }
            } finally {
                finalRoot.recycle()
            }
        }, 800L)
    }

    // --------------------------------------------------------------------------
    // EDIT_NOTE
    // --------------------------------------------------------------------------

    private fun handleEditNote(
        root: AccessibilityNodeInfo,
        action: NotesAutomationManager.Action.EditNote
    ) {
        // Найти заметку по тексту в превью.
        val noteNode = findNoteByText(root, action.searchQuery)
        if (noteNode == null) {
            NotesAutomationManager.complete(
                NotesAutomationManager.Result.Failure("Заметка «${action.searchQuery}» не найдена")
            )
            return
        }

        // Открыть заметку.
        performClick(noteNode)

        mainHandler.postDelayed({
            val editorRoot = rootInActiveWindow ?: return@postDelayed
            try {
                val bodyField = findBodyField(editorRoot)
                if (bodyField == null) {
                    NotesAutomationManager.complete(
                        NotesAutomationManager.Result.Failure("Не найден текст заметки для редактирования")
                    )
                    return@postDelayed
                }

                if (action.append) {
                    val existing = bodyField.text?.toString().orEmpty()
                    setText(bodyField, existing + action.newText)
                } else {
                    setText(bodyField, action.newText)
                }

                // Сохранить.
                mainHandler.postDelayed({
                    val finalRoot = rootInActiveWindow ?: return@postDelayed
                    try {
                        val doneButton = findById(finalRoot, Ids.DONE)
                            ?: findByDesc(finalRoot, Texts.DONE_DESC)
                        if (doneButton != null) {
                            performClick(doneButton)
                            NotesAutomationManager.complete(NotesAutomationManager.Result.Success)
                        } else {
                            NotesAutomationManager.complete(
                                NotesAutomationManager.Result.Failure("Не найдена кнопка сохранения")
                            )
                        }
                    } finally {
                        finalRoot.recycle()
                    }
                }, 800L)
            } catch (e: Exception) {
                AppLogger.e(TAG, "Failed to edit note", e)
                NotesAutomationManager.complete(
                    NotesAutomationManager.Result.Failure(e.localizedMessage ?: "Ошибка редактирования")
                )
            } finally {
                editorRoot.recycle()
            }
        }, 800L)
    }

    // --------------------------------------------------------------------------
    // LIST_NOTES
    // --------------------------------------------------------------------------

    /** Прочитать видимые на главном экране заметки и вернуть их список. */
    private fun handleListNotes(root: AccessibilityNodeInfo) {
        val notes = collectVisibleNotes(root)
        if (notes.isEmpty()) {
            NotesAutomationManager.complete(
                NotesAutomationManager.Result.NotesList(emptyList())
            )
        } else {
            NotesAutomationManager.complete(
                NotesAutomationManager.Result.NotesList(notes)
            )
        }
    }

    /**
     * Рекурсивно собрать тексты превью заметок.
     *
     * Подход двухступенчатый (для кроссплатформенности):
     *  1. Ищем узлы по MIUI-id `preview` (известная структура MIUI).
     *  2. Фолбэк: если по id ничего нет — собираем тексты всех «листовых» TextView
     *     (подходит для Google Keep и других приложений, где нет id `preview`).
     *
     * Возвращает список строк (каждая — одна заметка, переносы → пробел).
     */
    private fun collectVisibleNotes(root: AccessibilityNodeInfo): List<String> {
        // 1) По id preview (MIUI).
        val byPreviewId = collectByViewId(root, Ids.PREVIEW)
        if (byPreviewId.isNotEmpty()) return byPreviewId

        // 2) Фолбэк: обобщённый сбор текстов из TextView.
        return collectTextViews(root)
    }

    /** Собрать тексты узлов, чей viewId оканчивается на [idSuffix]. */
    private fun collectByViewId(root: AccessibilityNodeInfo, idSuffix: String): List<String> {
        val result = mutableListOf<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        val visited = HashSet<AccessibilityNodeInfo>()

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (!visited.add(node)) continue

            val viewId = node.viewIdResourceName.orEmpty()
            if (viewId.endsWith(idSuffix) || viewId.contains(":$idSuffix")) {
                val text = node.text?.toString()?.replace('\n', ' ')?.trim()
                if (!text.isNullOrBlank()) result.add(text)
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return result
    }

    /**
     * Обобщённый сбор: тексты всех TextView, у которых нет кликабельных детей
     * (т.е. «листовые» текстовые узлы — обычно это заголовки/превью заметок).
     */
    private fun collectTextViews(root: AccessibilityNodeInfo): List<String> {
        val result = mutableListOf<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        val visited = HashSet<AccessibilityNodeInfo>()

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (!visited.add(node)) continue

            val isTextView = node.className?.toString() == "android.widget.TextView"
            if (isTextView) {
                val text = node.text?.toString()?.replace('\n', ' ')?.trim()
                if (!text.isNullOrBlank()) result.add(text)
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return result
    }

    // --------------------------------------------------------------------------
    // Хелперы поиска (заточены под MIUI Заметки)
    // --------------------------------------------------------------------------

    private fun findById(root: AccessibilityNodeInfo, idSuffix: String): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        val visited = HashSet<AccessibilityNodeInfo>()

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (!visited.add(node)) continue

            val viewId = node.viewIdResourceName.orEmpty()
            if (viewId.endsWith(idSuffix) || viewId.contains(":$idSuffix")) {
                return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun findByDesc(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        return findFirst(root) { node ->
            node.contentDescription?.toString()?.lowercase()?.contains(query) == true
        }
    }

    private fun findByText(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        return findFirst(root) { node ->
            node.text?.toString()?.lowercase()?.contains(query) == true
        }
    }

    /** Универсальный поиск по предикату. */
    private fun findFirst(
        root: AccessibilityNodeInfo,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        val visited = HashSet<AccessibilityNodeInfo>()

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (!visited.add(node)) continue
            if (predicate(node)) return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    /** Найти заметку в списке по тексту превью (или любому узлу, чей текст содержит query). */
    private fun findNoteByText(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return null

        // Ищем превью, содержащее текст.
        val preview = findFirst(root) { node ->
            node.text?.toString()?.lowercase()?.contains(q) == true &&
                (node.viewIdResourceName?.endsWith(Ids.PREVIEW) == true || node.className?.toString() == "android.widget.TextView")
        }
        if (preview != null) return preview

        // Фолбэк: любой кликабельный узел с совпадающим текстом.
        return findFirst(root) { node ->
            node.isClickable && node.text?.toString()?.lowercase()?.contains(q) == true
        }
    }

    /** Поле заголовка — EditText, обычно с placeholder «Заголовок». */
    private fun findTitleField(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        // Заголовок — EditText, text == "Заголовок" (плейсхолдер) или пустой.
        return findFirst(root) { node ->
            node.className?.toString() == "android.widget.EditText" &&
                (node.text?.toString()?.lowercase()?.contains(Texts.TITLE_PLACEHOLDER) == true ||
                    node.text.isNullOrBlank())
        }
    }

    /** Поле текста — EditText внутри WebView (не заголовок). */
    private fun findBodyField(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val titleField = findTitleField(root)
        return findFirst(root) { node ->
            node.className?.toString() == "android.widget.EditText" && node != titleField
        }
    }

    // --------------------------------------------------------------------------
    // Действия над узлами
    // --------------------------------------------------------------------------

    private fun performClick(node: AccessibilityNodeInfo) {
        val target = closestClickable(node) ?: node
        target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        AppLogger.d(TAG, "Clicked: ${target.viewIdResourceName ?: target.className}")
    }

    private fun performLongClick(node: AccessibilityNodeInfo) {
        val target = closestClickable(node) ?: node
        target.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
        AppLogger.d(TAG, "Long-clicked: ${target.viewIdResourceName ?: target.className}")
    }

    /**
     * Подняться от узла к ближайшему кликабельному (или long-clickable) предку.
     * Нужно, т.к. в MIUI текст «Удалить» лежит в некликабельном TextView,
     * а кликабелен его родитель LinearLayout.
     */
    private fun closestClickable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable || current.isLongClickable) {
                return current
            }
            current = current.parent
        }
        return null
    }

    private fun setText(node: AccessibilityNodeInfo, text: String) {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        AppLogger.d(TAG, "Set text: «${text.take(20)}…»")
    }

    companion object {
        private const val TAG = "NotesAccessibilityService"
    }
}
