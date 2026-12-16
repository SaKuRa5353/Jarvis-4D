package com.contest.offlineassistant.intents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AppLauncherTest {

    /** Фиктивный список установленных приложений для тестов. */
    private val sampleApps = listOf(
        AppLauncher.AppInfo("com.google.android.youtube", "YouTube"),
        AppLauncher.AppInfo("com.google.android.apps.youtube.music", "YouTube Music"),
        AppLauncher.AppInfo("org.telegram.messenger", "Telegram"),
        AppLauncher.AppInfo("com.whatsapp", "WhatsApp"),
        AppLauncher.AppInfo("com.android.chrome", "Chrome"),
        AppLauncher.AppInfo("com.vkontakte.android", "ВКонтакте"),
        AppLauncher.AppInfo("com.vk.vkvideo", "VK Видео"),
        AppLauncher.AppInfo("com.instagram.android", "Instagram"),
        AppLauncher.AppInfo("us.zoom.videomeetings", "Zoom"),
        AppLauncher.AppInfo("com.miui.calculator", "Калькулятор"),
        AppLauncher.AppInfo("ru.yandex.yandexmaps", "Яндекс Карты"),
        AppLauncher.AppInfo("com.google.android.apps.maps", "Карты"),
        // Новые примеры из задания
        AppLauncher.AppInfo("ru.rostics.app", "Rostic's"),
        AppLauncher.AppInfo("com.ticktime.app", "Ticktime"),
        AppLauncher.AppInfo("ru.nspk.mirpay", "Mir Pay"),
        AppLauncher.AppInfo("ru.yandex.taxi", "ЯндексGo"),
        AppLauncher.AppInfo("com.steelandflesh2.game", "Steel And Flesh 2"),
        AppLauncher.AppInfo("com.onexbet.app", "1xBet"),
        AppLauncher.AppInfo("ru.burgerking.app", "Burger King")
    )

    @Test
    fun directRussianLabelMatch() {
        assertEquals(
            "com.miui.calculator",
            AppLauncher.findBestMatch("калькулятор", sampleApps)?.packageName
        )
    }

    @Test
    fun aliasYoutube() {
        assertEquals(
            "com.google.android.youtube",
            AppLauncher.findBestMatch("ютуб", sampleApps)?.packageName
        )
    }

    @Test
    fun aliasTelegram() {
        assertEquals(
            "org.telegram.messenger",
            AppLauncher.findBestMatch("телеграм", sampleApps)?.packageName
        )
    }

    @Test
    fun aliasWhatsapp() {
        assertEquals(
            "com.whatsapp",
            AppLauncher.findBestMatch("ватсап", sampleApps)?.packageName
        )
    }

    @Test
    fun aliasInstagram() {
        assertEquals(
            "com.instagram.android",
            AppLauncher.findBestMatch("инстаграм", sampleApps)?.packageName
        )
    }

    @Test
    fun aliasZoom() {
        assertEquals(
            "us.zoom.videomeetings",
            AppLauncher.findBestMatch("зум", sampleApps)?.packageName
        )
    }

    @Test
    fun rosticsByRussian() {
        assertEquals(
            "ru.rostics.app",
            AppLauncher.findBestMatch("ростикс", sampleApps)?.packageName
        )
    }

    @Test
    fun ticktimeByRussian() {
        assertEquals(
            "com.ticktime.app",
            AppLauncher.findBestMatch("тиктаим", sampleApps)?.packageName
        )
    }

    @Test
    fun mirPayByRussian() {
        assertEquals(
            "ru.nspk.mirpay",
            AppLauncher.findBestMatch("мир пей", sampleApps)?.packageName
        )
    }

    @Test
    fun yandexGoByRussian() {
        assertEquals(
            "ru.yandex.taxi",
            AppLauncher.findBestMatch("яндекс го", sampleApps)?.packageName
        )
    }

    @Test
    fun steelAndFleshByRussian() {
        assertEquals(
            "com.steelandflesh2.game",
            AppLauncher.findBestMatch("стил анд флеш", sampleApps)?.packageName
        )
    }

    @Test
    fun onexbetByRussian() {
        assertEquals(
            "com.onexbet.app",
            AppLauncher.findBestMatch("один икс бет", sampleApps)?.packageName
        )
    }

    @Test
    fun burgerKingByRussian() {
        assertEquals(
            "ru.burgerking.app",
            AppLauncher.findBestMatch("бургер кинг", sampleApps)?.packageName
        )
    }

    @Test
    fun noMatchReturnsNull() {
        assertNull(AppLauncher.findBestMatch("несуществующееприложение", sampleApps))
    }

    @Test
    fun youtubePreferredOverYoutubeMusic() {
        // «ютуб» должен выбрать именно YouTube, а не YouTube Music.
        val top = AppLauncher.findRanked("ютуб", sampleApps).firstOrNull()
        assertNotNull(top)
        assertEquals("com.google.android.youtube", top!!.app.packageName)
    }

    @Test
    fun vkPreferredOverVkVideo() {
        // «вк» должен выбрать именно ВКонтакте, а не VK Видео.
        val top = AppLauncher.findRanked("вк", sampleApps).firstOrNull()
        assertNotNull(top)
        assertEquals("com.vkontakte.android", top!!.app.packageName)
    }
}
