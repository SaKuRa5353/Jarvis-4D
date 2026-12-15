package com.contest.offlineassistant.tts

import android.content.Context
import android.content.pm.PackageManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private val notesPronunciationPattern = Regex("(?iu)(?<![а-яё])заметки(?![а-яё])")
private val semenPronunciationPattern = Regex("(?iu)(?<![а-яё])семен(?![а-яё])")

internal fun prepareRussianSpeech(text: String): String =
    text.replace(notesPronunciationPattern, "заме\u0301тки")
        .replace(semenPronunciationPattern, "Семён")

class TtsManager(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val maleVoiceNamePattern =
        Regex("(?:^|[-_#])(?:male|masculine|man)(?:[-_#0-9]|$)", RegexOption.IGNORE_CASE)
    private var usingRhVoice = isRhVoiceInstalled()
    private var fallbackAttempted = false
    private var isInitialized = false
    private var pendingSpeech: PendingSpeech? = null
    private val completionCallbacks = ConcurrentHashMap<String, () -> Unit>()
    private var tts: TextToSpeech? = createEngine()

    private data class PendingSpeech(
        val text: String,
        val onComplete: (() -> Unit)?
    )

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            fallbackToSystemEngine("Ошибка инициализации RHVoice: $status")
            return
        }

        val engine = tts ?: return
        val result = engine.setLanguage(Locale("ru", "RU"))
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            fallbackToSystemEngine("Русский язык недоступен в выбранном TTS")
            return
        }

        val russianVoices = engine.voices
            .orEmpty()
            .filter { it.locale.language == "ru" }
            .filterNot { it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }

        val preferredVoice = if (usingRhVoice) {
            russianVoices.firstOrNull {
                it.name.contains("mikhail", ignoreCase = true)
            } ?: russianVoices.firstOrNull {
                it.name.contains("aleksandr-hq", ignoreCase = true)
            } ?: russianVoices.firstOrNull {
                it.name.contains("aleksandr", ignoreCase = true)
            }
        } else {
            russianVoices.firstOrNull {
                !it.isNetworkConnectionRequired && maleVoiceNamePattern.containsMatchIn(it.name)
            }
        }

        if (preferredVoice == null || engine.setVoice(preferredVoice) != TextToSpeech.SUCCESS) {
            if (usingRhVoice) {
                fallbackToSystemEngine("Подходящий русский голос недоступен в RHVoice")
                return
            }
            Log.w("TtsManager", "Мужской голос не найден; снижаю высоту голоса")
            if (engine.setPitch(0.9f) != TextToSpeech.SUCCESS) {
                Log.w("TtsManager", "Не удалось изменить высоту голоса")
            }
        } else {
            Log.d("TtsManager", "Выбран голос: ${preferredVoice.name}")
        }

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) = Unit

            override fun onDone(utteranceId: String) {
                completionCallbacks.remove(utteranceId)?.invoke()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String) {
                completionCallbacks.remove(utteranceId)?.invoke()
            }

            override fun onError(utteranceId: String, errorCode: Int) {
                completionCallbacks.remove(utteranceId)?.invoke()
            }
        })
        isInitialized = true
        Log.d("TtsManager", "TTS успешно инициализирован")
        pendingSpeech?.also {
            pendingSpeech = null
            speakInitialized(it)
        }
    }

    private fun isRhVoiceInstalled(): Boolean =
        try {
            appContext.packageManager.getPackageInfo(RHVOICE_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }

    private fun createEngine(): TextToSpeech =
        if (usingRhVoice) {
            TextToSpeech(appContext, this, RHVOICE_PACKAGE)
        } else {
            TextToSpeech(appContext, this)
        }

    private fun fallbackToSystemEngine(reason: String) {
        if (!usingRhVoice || fallbackAttempted) {
            Log.e("TtsManager", reason)
            pendingSpeech?.onComplete?.invoke()
            pendingSpeech = null
            return
        }
        Log.w("TtsManager", "$reason; возвращаюсь к системному TTS")
        fallbackAttempted = true
        usingRhVoice = false
        isInitialized = false
        tts?.shutdown()
        tts = TextToSpeech(appContext, this)
    }

    fun speak(text: String, onComplete: (() -> Unit)? = null) {
        if (!isInitialized) {
            Log.d("TtsManager", "TTS еще не инициализирован; откладываю фразу")
            pendingSpeech = PendingSpeech(text, onComplete)
            return
        }
        speakInitialized(PendingSpeech(text, onComplete))
    }

    private fun speakInitialized(speech: PendingSpeech) {
        val engine = tts
        if (engine == null) {
            speech.onComplete?.invoke()
            return
        }
        val utteranceId = speech.onComplete?.let { UUID.randomUUID().toString() }
        if (utteranceId != null) {
            completionCallbacks[utteranceId] = speech.onComplete
        }
        val result = engine.speak(
            prepareRussianSpeech(speech.text),
            TextToSpeech.QUEUE_FLUSH,
            null,
            utteranceId
        )
        if (result == TextToSpeech.ERROR && utteranceId != null) {
            completionCallbacks.remove(utteranceId)?.invoke()
        }
    }

    fun shutdown() {
        pendingSpeech = null
        completionCallbacks.clear()
        tts?.stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
    }

    private companion object {
        const val RHVOICE_PACKAGE = "com.github.olga_yakovleva.rhvoice.android"
    }
}
