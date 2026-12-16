package com.contest.offlineassistant.intents

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Голосовой калькулятор: парсинг русскоязычных арифметических выражений
 * и их вычисление.
 *
 * Поддерживает:
 *  - арабские цифры (в т.ч. десятичные через точку или запятую);
 *  - русские числительные («два», «двадцать пять», «сто тридцать»);
 *  - отрицательные числа и дроби «три целых пять десятых»;
 *  - операции: плюс, минус, умножить, разделить, процент, степень;
 *  - приоритет операций (умножение/деление раньше сложения/вычитания).
 */
object Calculator {

    /** Результат вычисления. */
    data class Result(
        val value: BigDecimal,
        val infix: String
    )

    /** Русские числительные → значение. */
    private val wordToNumber = mapOf(
        "ноль" to 0L, "нуль" to 0L,
        "один" to 1L, "одна" to 1L, "одно" to 1L,
        "два" to 2L, "две" to 2L,
        "три" to 3L, "четыре" to 4L, "пять" to 5L,
        "шесть" to 6L, "семь" to 7L, "восемь" to 8L,
        "девять" to 9L, "десять" to 10L,
        "одиннадцать" to 11L, "двенадцать" to 12L, "тринадцать" to 13L,
        "четырнадцать" to 14L, "пятнадцать" to 15L, "шестнадцать" to 16L,
        "семнадцать" to 17L, "восемнадцать" to 18L, "девятнадцать" to 19L,
        "двадцать" to 20L, "тридцать" to 30L, "сорок" to 40L,
        "пятьдесят" to 50L, "шестьдесят" to 60L, "семьдесят" to 70L,
        "восемьдесят" to 80L, "девяносто" to 90L,
        "сто" to 100L, "двести" to 200L, "триста" to 300L,
        "четыреста" to 400L, "пятьсот" to 500L, "шестьсот" to 600L,
        "семьсот" to 700L, "восемьсот" to 800L, "девятьсот" to 900L
    )

    /** Слова-операции → символ операции. */
    private val operationWords = mapOf(
        "плюс" to "+", "прибавить" to "+", "прибавь" to "+", "сложить" to "+", "сложи" to "+",
        "минус" to "-", "вычесть" to "-", "отнять" to "-", "отними" to "-",
        "умножить" to "*", "умножь" to "*", "помножить" to "*", "на" to "*",
        "разделить" to "/", "поделить" to "/", "делить" to "/",
        "процент" to "%", "процентов" to "%",
        "в степени" to "^", "степень" to "^"
    )

    /**
     * Вычислить арифметическое выражение из русского текста.
     * Возвращает null, если выражение не удалось распознать.
     */
    fun evaluate(text: String): Result? {
        val cleaned = cleanup(text)
        if (cleaned.isBlank()) return null

        val tokens = tokenize(cleaned) ?: return null
        if (tokens.values.isEmpty()) return null

        val value = evaluateTokens(tokens) ?: return null

        // Собрать infix-строку для отображения (например, "2 + 3 * 4").
        val infix = buildString {
            for (i in tokens.values.indices) {
                if (i > 0) append(' ')
                append(tokens.values[i])
            }
        }
        return Result(value, infix)
    }

    /** Очистить текст: оставить буквы, цифры, точку/запятую. Запятую → точку. */
    private fun cleanup(text: String): String {
        return text.lowercase()
            .replace('ё', 'е')
            .replace(',', '.')
            .replace(Regex("[^a-zа-я0-9.\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /** Промежуточные токены после разбора. */
    private data class Tokens(
        val values: List<String>,
        val operators: List<String>
    )

    /**
     * Разобрать строку в список чисел и операторов.
     * Словесные числительные и составные числа («двадцать пять») преобразуются
     * в корректные арабские числа.
     */
    private fun tokenize(text: String): Tokens? {
        val parts = text.split(" ").filter { it.isNotBlank() }
        val outValues = mutableListOf<String>()
        val outOps = mutableListOf<String>()

        var i = 0
        while (i < parts.size) {
            val p = parts[i]

            // Операция «в степени» (два слова).
            if (p == "в" && i + 1 < parts.size && (parts[i + 1] == "степени" || parts[i + 1] == "степень")) {
                outOps.add("^")
                i += 2
                continue
            }

            // Обычная операция.
            val op = operationWords[p]
            if (op != null) {
                outOps.add(op)
                i++
                continue
            }

            // Число (цифровое или словесное числительное).
            val number = readNumber(parts, i)
            if (number != null) {
                outValues.add(number.value.toPlainString())
                i += number.consumed
                continue
            }

            // Дробный разряд «десятых/сотых/тысячных» — учтём в readNumber при «целых»,
            // а как отдельное слово здесь пропускаем.
            i++
        }

        if (outValues.isEmpty()) return null
        return Tokens(outValues.toList(), outOps.toList())
    }

    private data class ParsedNumber(val value: BigDecimal, val consumed: Int)

    /**
     * Прочитать число начиная с [parts][start].
     * Поддерживает:
     *  - цифровое число (с точкой/запятой → точка);
     *  - словесное составное числительное «двадцать пять»;
     *  - дробь словами «три целых пять десятых».
     */
    private fun readNumber(parts: List<String>, start: Int): ParsedNumber? {
        if (start >= parts.size) return null

        // 1) Цифровое число.
        val asDigit = parts[start].toBigDecimalOrNull()
        if (asDigit != null) {
            return ParsedNumber(asDigit, 1)
        }

        // 2) Словесное числительное (возможно составное).
        var i = start
        var integer = 0L
        var currentGroup = 0L
        var consumed = 0
        var sawNumber = false

        while (i < parts.size) {
            val w = parts[i]
            val v = wordToNumber[w]
            if (v == null) break
            sawNumber = true
            if (v >= 1000L) {
                // тысячи/миллионы — умножаем накопленное.
                integer += (if (currentGroup == 0L) 1L else currentGroup) * v
                currentGroup = 0L
            } else if (v >= 100L) {
                currentGroup += v
            } else {
                currentGroup += v
            }
            i++
            consumed++
        }
        if (!sawNumber) return null
        integer += currentGroup

        // 3) Дробная часть «целых пять десятых».
        if (i < parts.size && (parts[i] == "целых" || parts[i] == "целая" || parts[i] == "целое")) {
            i++
            consumed++
            // Читаем числитель дроби.
            var frac = 0L
            var fracConsumed = 0
            while (i < parts.size) {
                val fw = parts[i]
                val fv = wordToNumber[fw] ?: parts[i].toLongOrNull()
                if (fv == null) break
                frac = frac * 10 + fv
                i++
                fracConsumed++
            }
            // Разрядность.
            var divisor = powersOfTen(fracConsumed)
            if (i < parts.size) {
                val w = parts[i]
                when (w) {
                    "десятых", "десятая" -> divisor = 10
                    "сотых", "сотая" -> divisor = 100
                    "тысячных", "тысячная" -> divisor = 1000
                }
                if (divisor != powersOfTen(fracConsumed)) {
                    i++
                    consumed++
                }
            }
            val fractional = BigDecimal(frac).divide(BigDecimal(divisor), 6, RoundingMode.HALF_UP)
            val result = BigDecimal(integer).add(fractional)
            return ParsedNumber(result, consumed + fracConsumed)
        }

        return ParsedNumber(BigDecimal(integer), consumed)
    }

    private fun powersOfTen(n: Int): Int {
        var v = 1
        repeat(n) { v *= 10 }
        return v
    }

    /**
     * Вычислить значения с учётом приоритета операций.
     * Подход: два списка (значения и операторы), поэтапно сворачиваем операции
     * по приоритету: ^ → *, /, % → +, -.
     */
    private fun evaluateTokens(tokens: Tokens): BigDecimal? {
        val values = tokens.values.mapNotNull { it.toBigDecimalOrNull() }.toMutableList()
        val ops = tokens.operators.toMutableList()

        if (values.isEmpty()) return null
        if (ops.size != values.size - 1) return null

        // ^ степень
        collapse(values, ops, listOf("^")) { a, b, _ -> a.pow(b.toInt()) }
        // * / %
        collapse(values, ops, listOf("*", "/", "%")) { a, b, op ->
            when (op) {
                "*" -> a.multiply(b)
                "/" -> if (b.compareTo(BigDecimal.ZERO) == 0) null else a.divide(b, 12, RoundingMode.HALF_UP)
                "%" -> a.multiply(b).divide(BigDecimal("100"), 12, RoundingMode.HALF_UP)
                else -> null
            }
        }
        // + -
        collapse(values, ops, listOf("+", "-")) { a, b, op ->
            when (op) {
                "+" -> a.add(b)
                "-" -> a.subtract(b)
                else -> null
            }
        }

        return values.firstOrNull()
    }

    /**
     * Свернуть операции заданного приоритета (левоассоциативно).
     * [apply] возвращает null при ошибке (деление на ноль) — тогда операция пропускается.
     */
    private fun collapse(
        values: MutableList<BigDecimal>,
        ops: MutableList<String>,
        priority: List<String>,
        apply: (BigDecimal, BigDecimal, String) -> BigDecimal?
    ) {
        var i = 0
        while (i < ops.size) {
            if (ops[i] in priority) {
                val a = values[i]
                val b = values[i + 1]
                val result = apply(a, b, ops[i])
                if (result == null) {
                    // Ошибка операции — заменяем нейтральным значением, чтобы не падать.
                    values[i] = BigDecimal.ZERO
                } else {
                    values[i] = result
                }
                values.removeAt(i + 1)
                ops.removeAt(i)
                // i не увеличиваем — список сдвинулся.
            } else {
                i++
            }
        }
    }

    /** Форматировать BigDecimal для отображения (без лишних нулей). */
    fun format(value: BigDecimal): String {
        val stripped = value.stripTrailingZeros()
        return if (stripped.scale() <= 0) stripped.toBigInteger().toString()
        else stripped.toPlainString()
    }
}
