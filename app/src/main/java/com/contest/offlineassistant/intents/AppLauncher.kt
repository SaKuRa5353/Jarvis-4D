package com.contest.offlineassistant.intents

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.contest.offlineassistant.utils.AppLogger
import java.util.Locale

/**
 * Запуск установленных приложений по названию, а также поиск похожих
 * по названию приложений, если точного совпадения нет.
 *
 * Многоуровневый поиск с двусторонней нормализацией и фонетическим ключом
 * (метафон RU+EN), чтобы находить английские/смешанные названия по русскому
 * произношению: «ростикс» -> Rostic's, «мир пей» -> Mir Pay, «один икс бет» -> 1xBet.
 */
object AppLauncher {

    private const val TAG = "AppLauncher"

    /** Описание установленного запускаемого приложения. */
    data class AppInfo(
        val packageName: String,
        val label: String
    )

    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun isReady(): Boolean = ::appContext.isInitialized

    /**
     * Словарь алиасов (русское произношение -> реальные названия/пакеты).
     * Ключ — нормализованное (без пробелов) написание, как произносит пользователь.
     */
    private val aliases: Map<String, List<String>> = mapOf(
        "ютуб" to listOf("youtube", "ютуб"),
        "ютьюб" to listOf("youtube"),
        "ютюб" to listOf("youtube"),
        "youtube" to listOf("youtube"),
        "телеграм" to listOf("telegram", "телеграм"),
        "телеграмм" to listOf("telegram"),
        "телега" to listOf("telegram", "телеграм"),
        "тг" to listOf("telegram"),
        "telegram" to listOf("telegram"),
        "ватсап" to listOf("whatsapp", "ватсап"),
        "вотсап" to listOf("whatsapp", "ватсап"),
        "ватцап" to listOf("whatsapp", "ватсап"),
        "вацап" to listOf("whatsapp", "ватсап"),
        "whatsapp" to listOf("whatsapp"),
        "инстаграм" to listOf("instagram", "инстаграм"),
        "инста" to listOf("instagram", "инстаграм"),
        "instagram" to listOf("instagram"),
        "тикток" to listOf("tiktok", "тикток"),
        "tiktok" to listOf("tiktok"),
        "вк" to listOf("vk", "вконтакте"),
        "вконтакте" to listOf("вконтакте", "vk"),
        "vk" to listOf("vk", "вконтакте"),
        "хром" to listOf("chrome", "хром"),
        "chrome" to listOf("chrome"),
        "гугл" to listOf("google", "гугл"),
        "google" to listOf("google"),
        "яндекс" to listOf("yandex", "яндекс"),
        "yandex" to listOf("yandex"),
        "спотифай" to listOf("spotify", "спотифай"),
        "spotify" to listOf("spotify"),
        "дискорд" to listOf("discord", "дискорд"),
        "discord" to listOf("discord"),
        "стим" to listOf("steam", "стим"),
        "steam" to listOf("steam"),
        "вайбер" to listOf("viber", "вайбер"),
        "viber" to listOf("viber"),
        "зум" to listOf("zoom", "зум"),
        "zoom" to listOf("zoom"),
        "шазам" to listOf("shazam", "шазам"),
        "shazam" to listOf("shazam"),
        "переводчик" to listOf("translate", "переводчик"),
        "калькулятор" to listOf("calculator", "калькулятор"),
        "камера" to listOf("camera", "камера"),
        "настройки" to listOf("settings", "настройки"),
        "галерея" to listOf("gallery", "галерея", "photos", "фото"),
        "карты" to listOf("maps", "карты"),
        "почта" to listOf("mail", "почта", "gmail"),
        // Частые запросы, где русское произношение сильно отличается от написания.
        "ростикс" to listOf("rostics", "rostic's", "ростерс"),
        "тиктаим" to listOf("ticktime", "тик тайм"),
        "мир пей" to listOf("mir pay", "мир пей"),
        "мирпей" to listOf("mir pay", "мир пей"),
        "яндекс го" to listOf("яндексgo", "yandex go", "yandex go", "yandex taxi"),
        "яндексго" to listOf("яндексgo", "yandex go", "yandex taxi"),
        "бургер кинг" to listOf("burger king", "бургер кинг"),
        "бургеркинг" to listOf("burger king", "бургер кинг"),
        "один икс бет" to listOf("1xbet", "1x bet"),
        "одиниксбет" to listOf("1xbet", "1x bet"),
        "стил анд флеш" to listOf("steel and flesh", "steel and flesh 2"),
        "стиландфлеш" to listOf("steel and flesh", "steel and flesh 2")
    )

    /**
     * Получить список всех установленных приложений, которые можно запустить.
     */
    fun getInstalledApps(): List<AppInfo> {
        if (!isReady()) return emptyList()
        val pm = appContext.packageManager
        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolved = pm.queryIntentActivities(launchIntent, PackageManager.MATCH_ALL)
        return resolved
            .mapNotNull { info ->
                val pkg = info.activityInfo.applicationInfo.packageName
                val label = info.loadLabel(pm)?.toString()
                if (label.isNullOrBlank()) null else AppInfo(pkg, label)
            }
            .distinctBy { it.packageName }
    }

    fun findExact(query: String): AppInfo? {
        val q = collapse(query)
        if (q.isEmpty()) return null
        return getInstalledApps().firstOrNull { collapse(it.label) == q }
    }

    fun findBest(query: String): AppInfo? = findBestMatch(query, getInstalledApps())

    /**
     * Чистая функция многоуровневого поиска (не зависит от Context).
     */
    fun findBestMatch(query: String, apps: List<AppInfo>): AppInfo? {
        val q = collapse(query)
        if (q.isEmpty()) return null

        // Уровень 1: прямое совпадение (без пробелов, пунктуации, регистра).
        apps.firstOrNull { collapse(it.label) == q }?.let { return it }

        // Уровень 2: словарь алиасов.
        aliases[q]?.let { candidates ->
            for (c in candidates) {
                val cc = collapse(c)
                apps.firstOrNull {
                    collapse(it.label) == cc || collapse(it.packageName) == cc ||
                        collapse(it.packageName).contains(cc) || collapse(it.label).contains(cc)
                }?.let { return it }
            }
        }

        // Уровень 3: фонетический ключ (метафон RU+EN).
        val qKey = phoneticKey(query)
        // Ищем по полному фонетическому ключу label/package.
        apps.firstOrNull { phoneticKey(it.label) == qKey || phoneticKey(it.packageName) == qKey }
            ?.let { return it }

        // Уровень 3б: скелет-совпадение (согласные без гласных).
        val qSkeleton = skeletonKey(query)
        apps.firstOrNull {
            skeletonKey(it.label) == qSkeleton || skeletonKey(it.packageName) == qSkeleton
        }?.let { return it }

        // Уровень 3в: вхождение пакета по транслитерации (например, com.instagram.android).
        val translit = transliterateToEn(q)
        if (translit.isNotBlank()) {
            apps.firstOrNull { collapse(it.packageName).contains(translit) }?.let { return it }
        }

        // Уровень 3г: Левенштейн по фонетическим ключам (допуск для RU->EN
        // транслитерации с вариантами «и»->«ee», «к»->«ck» и т.п.).
        apps.minByOrNull { app ->
            minOf(
                levenshtein(qKey, phoneticKey(app.label)),
                levenshtein(qKey, phoneticKey(app.packageName)),
                levenshtein(qSkeleton, skeletonKey(app.label)),
                levenshtein(qSkeleton, skeletonKey(app.packageName))
            )
        }?.let { best ->
            val bestDist = minOf(
                levenshtein(qKey, phoneticKey(best.label)),
                levenshtein(qKey, phoneticKey(best.packageName)),
                levenshtein(qSkeleton, skeletonKey(best.label)),
                levenshtein(qSkeleton, skeletonKey(best.packageName))
            )
            val threshold = if (qKey.length > 4) 2 else 1
            if (bestDist <= threshold) return best
        }

        // Уровень 4: нечёткое сравнение (Левенштейн) по «сырому» collapse.
        return findClosestByLevenshtein(q, apps, maxDistance = 2)
    }

    fun findSimilar(query: String, limit: Int = 5): List<AppInfo> {
        val q = collapse(query)
        if (q.isEmpty()) return emptyList()
        return getInstalledApps()
            .map { it to similarity(q, collapse(it.label)) }
            .filter { it.second >= 0.6 }   // повышенный порог схожести
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    /** Кандидат с оценкой уверенности (0.0..1.0). */
    data class ScoredApp(val app: AppInfo, val score: Double)

    /**
     * Ранжированный поиск: возвращает список кандидатов с score по убыванию.
     * Учитывает запомненные алиасы (score 1.0), точные совпадения, фонетику.
     */
    fun findRanked(query: String, apps: List<AppInfo>): List<ScoredApp> {
        val q = collapse(query)
        if (q.isEmpty()) return emptyList()

        // 0) Память алиасов — самый высокий приоритет (score 1.0).
        AppAliasStorage.find(q)?.let { pkg ->
            apps.firstOrNull { it.packageName == pkg }?.let {
                return listOf(ScoredApp(it, 1.0))
            }
        }
        // Попробуем и по не-свёрнутому запросу (с пробелами).
        AppAliasStorage.find(query)?.let { pkg ->
            apps.firstOrNull { it.packageName == pkg }?.let {
                return listOf(ScoredApp(it, 1.0))
            }
        }

        val results = mutableListOf<ScoredApp>()

        for (app in apps) {
            var bestScore = 0.0

            val labelCollapsed = collapse(app.label)
            val pkgCollapsed = collapse(app.packageName)

            // Точное совпадение label / package.
            if (labelCollapsed == q || pkgCollapsed == q) {
                bestScore = maxOf(bestScore, 1.0)
            }
            // Словарь встроенных алиасов (разные уровни точности).
            val aliasTargets = aliases[q]
            if (aliasTargets != null) {
                for (c in aliasTargets) {
                    val cc = collapse(c)
                    when {
                        // Точное равенство label или package — максимальный балл.
                        labelCollapsed == cc || pkgCollapsed == cc ->
                            bestScore = maxOf(bestScore, 0.95)
                        // Вхождение в label — средний балл (например, «вконтакте» в «вк»).
                        cc.isNotEmpty() && labelCollapsed.contains(cc) ->
                            bestScore = maxOf(bestScore, 0.72)
                        // Вхождение в package (слабее, т.к. универсальнее).
                        cc.isNotEmpty() && pkgCollapsed.contains(cc) ->
                            bestScore = maxOf(bestScore, 0.6)
                    }
                }
            }
            // Фонетический ключ (метафон).
            val qKey = phoneticKey(query)
            val qSkel = skeletonKey(query)
            val labelKey = phoneticKey(app.label)
            val pkgKey = phoneticKey(app.packageName)
            if (labelKey == qKey || pkgKey == qKey) {
                bestScore = maxOf(bestScore, 0.9)
            }
            if (skeletonKey(app.label) == qSkel || skeletonKey(app.packageName) == qSkel) {
                bestScore = maxOf(bestScore, 0.85)
            }
            // Вхождение пакета по транслитерации.
            val translit = transliterateToEn(q)
            if (translit.isNotBlank() && pkgCollapsed.contains(translit)) {
                bestScore = maxOf(bestScore, 0.8)
            }
            // Фонетическое расстояние (Левенштейн по ключу/скелету).
            val keyDist = minOf(
                levenshtein(qKey, labelKey),
                levenshtein(qKey, pkgKey),
                levenshtein(qSkel, skeletonKey(app.label)),
                levenshtein(qSkel, skeletonKey(app.packageName))
            )
            val phoneticScore = 1.0 - keyDist.toDouble() / maxOf(qKey.length, 1)
            if (phoneticScore > 0.5) {
                bestScore = maxOf(bestScore, phoneticScore * 0.85)
            }
            // Простое текстовое сходство.
            val textScore = similarity(q, labelCollapsed)
            bestScore = maxOf(bestScore, textScore)

            if (bestScore > 0.0) {
                results.add(ScoredApp(app, bestScore))
            }
        }

        return results.sortedByDescending { it.score }
    }

    fun launch(packageName: String): Boolean {
        if (!isReady()) return false
        return try {
            val launchIntent = appContext.packageManager.getLaunchIntentForPackage(packageName)
                ?: return false
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(launchIntent)
            AppLogger.d(TAG, "Launched app: $packageName")
            true
        } catch (e: Exception) {
            AppLogger.e(TAG, "Failed to launch $packageName", e)
            false
        }
    }

    // --------------------------------------------------------------------------
    // Нормализация и фонетика
    // --------------------------------------------------------------------------

    /** Свернуть строку: lowercase, убрать пунктуацию/апострофы/пробелы. */
    private fun collapse(s: String): String {
        return s.lowercase(Locale.getDefault())
            .replace(Regex("[^a-zа-яё0-9]"), "")
    }

    /**
     * Полный фонетический ключ (метафон RU+EN):
     * замена числительных/союзов, транслитерация RU->EN, склейка.
     */
    private fun phoneticKey(input: String): String {
        var s = input.lowercase(Locale.getDefault()).replace('ё', 'е')

        // Замена слов-чисел и символов.
        val wordReplacements = mapOf(
            "один" to "1", "одна" to "1", "одно" to "1",
            "два" to "2", "две" to "2",
            "три" to "3", "четыре" to "4", "пять" to "5",
            "шесть" to "6", "семь" to "7", "восемь" to "8",
            "девять" to "9", "ноль" to "0", "нуль" to "0",
            "икс" to "x", "плюс" to "+",
            "энд" to "and", "анд" to "and", "енд" to "and"
        )
        // Заменяем по словам (с границами).
        for ((word, repl) in wordReplacements) {
            s = s.replace(Regex("\\b$word\\b"), repl)
        }

        // Транслитерация RU->EN (слоговая).
        s = transliterateToEn(s)

        // Убираем не-буквенно-цифровые остатки.
        return s.replace(Regex("[^a-z0-9+]"), "")
    }

    /**
     * Скелет-ключ: согласные (и цифры) без гласных — как в Soundex/метафон.
     */
    private fun skeletonKey(input: String): String {
        val full = phoneticKey(input)
        return full.replace(Regex("[aeiouy+]"), "")
    }

    /**
     * Фонетическая транслитерация RU -> EN по слогам и сочетаниям.
     * Учитывает английские шаблоны: «ай»->igh/ai, «ф»->ph/f, конечный «т/ф»->th.
     */
    private fun transliterateToEn(input: String): String {
        var s = input

        // Многосимвольные сочетания (первыми — самые длинные).
        val pairs = listOf(
            "кс" to "cs",
            "дж" to "j",
            "ш" to "sh",
            "щ" to "sch",
            "ч" to "ch",
            "ж" to "zh",
            "ц" to "ts",
            "ю" to "yu",
            "я" to "ya",
            "ай" to "igh",
            "ей" to "ey",
            "эй" to "ey",
            "х" to "h",
            "й" to "y",
            "ы" to "y",
            "ь" to "",
            "ъ" to "",
            "а" to "a",
            "б" to "b",
            "в" to "v",
            "г" to "g",
            "д" to "d",
            "е" to "e",
            "ё" to "e",
            "з" to "z",
            "и" to "i",
            "к" to "k",
            "л" to "l",
            "м" to "m",
            "н" to "n",
            "о" to "o",
            "п" to "p",
            "р" to "r",
            "с" to "s",
            "т" to "t",
            "у" to "u",
            "ф" to "ph",
            "э" to "e"
        )
        for ((ru, en) in pairs) {
            s = s.replace(ru, en)
        }

        // Конечные согласные: т/ф на конце слова -> th (photomath, sunlight).
        s = s.replace(Regex("t$"), "th")
        s = s.replace(Regex("ph$"), "ph")

        return s
    }

    /** Найти ближайшее приложение по Левенштейну (не более maxDistance). */
    private fun findClosestByLevenshtein(
        query: String,
        apps: List<AppInfo>,
        maxDistance: Int
    ): AppInfo? {
        var best: AppInfo? = null
        var bestDistance = Int.MAX_VALUE
        for (app in apps) {
            val label = collapse(app.label)
            val dist = levenshtein(query, label)
            if (dist < bestDistance) {
                bestDistance = dist
                best = app
            }
        }
        val threshold = if (query.length > 4) maxDistance else 0
        return if (bestDistance <= threshold) best else null
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            curr.copyInto(prev)
        }
        return prev[b.length]
    }

    /** Похожесть двух нормализованных строк от 0 до 1. */
    private fun similarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        if (a in b || b in a) return 0.9
        val maxLen = maxOf(a.length, b.length)
        val dist = levenshtein(a, b)
        return 1.0 - dist.toDouble() / maxLen
    }
}
