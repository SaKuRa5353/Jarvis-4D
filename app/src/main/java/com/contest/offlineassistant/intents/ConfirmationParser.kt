package com.contest.offlineassistant.intents

internal enum class ConfirmationAnswer {
    YES,
    NO,
    UNCLEAR
}

internal object ConfirmationParser {
    private val positiveAnswers = setOf(
        "да",
        "ага",
        "угу",
        "конечно",
        "подтверждаю",
        "подтверждаю удаление",
        "подтвердить",
        "удаляй",
        "да удали",
        "да удалить",
        "очищай",
        "да очищай",
        "продолжай",
        "точно"
    )
    private val negativeAnswers = setOf(
        "нет",
        "нет оставь",
        "не надо",
        "не нужно",
        "не удаляй",
        "не очищай",
        "не отменяй",
        "оставь",
        "не хочу"
    )

    fun parse(text: String): ConfirmationAnswer =
        when (ParamParsers.normalize(text)) {
            in positiveAnswers -> ConfirmationAnswer.YES
            in negativeAnswers -> ConfirmationAnswer.NO
            else -> ConfirmationAnswer.UNCLEAR
        }
}
