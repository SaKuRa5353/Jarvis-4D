package com.contest.offlineassistant.ui

import androidx.compose.ui.graphics.Color

/**
 * Централизованная палитра приложения (единая глубокая тёмная тема).
 * Вынесена в отдельный объект, чтобы не хардкодить цвета в composable-функциях.
 */
object AppColors {
    // Фон
    val Background = Color(0xFF0B0F17)
    val BackgroundGradientStart = Color(0xFF0B0F17)
    val BackgroundGradientMid = Color(0xFF101724)
    val BackgroundGradientEnd = Color(0xFF0D121C)

    // Поверхности
    val Surface = Color(0xFF151C28)
    val SurfaceVariant = Color(0xFF1B2432)
    val ChatSurface = Color(0xFF151C28)

    // Акценты
    val Primary = Color(0xFF00E5FF)
    val Secondary = Color(0xFF00E5FF)
    val Tertiary = Color(0xFF25D2F0)
    val Listening = Color(0xFFFF0055)

    // Текст
    val OnBackground = Color(0xFFF3F6FA)
    val OnPrimary = Color(0xFF051018)
    val SubtitleText = Color(0xFF8E9BB0)
    val PlaceholderText = Color(0xFF8E9BB0)

    // Границы
    val Border = Color(0xFF232D3F)
    val CardBorder = Color(0xFF232D3F)
    val UserBubble = Color(0xFF1E3A8A)
    val UserBorder = Color(0xFF00E5FF)
    val AssistantBorder = Color(0xFF232D3F)

    // Кнопки/статусы
    val WakeWordActive = Color(0xFF00E5FF)
    val WakeWordInactive = Color(0xFF1B2432)

    // Аналитика/графики
    val ChartBar = Color(0xFF00E5FF)
}
