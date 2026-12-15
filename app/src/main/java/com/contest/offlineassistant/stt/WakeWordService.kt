package com.contest.offlineassistant.stt

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationCompat
import com.contest.offlineassistant.MainActivity
import com.contest.offlineassistant.intents.IntentRouter
import com.contest.offlineassistant.storage.ChatHistoryStore
import com.contest.offlineassistant.tts.TtsManager
import com.contest.offlineassistant.ui.ChatMessage
import com.contest.offlineassistant.ui.MessageSender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.vosk.Model
import org.vosk.Recognizer

class WakeWordService : Service() {
    private enum class ListeningMode { WAKE_WORD, COMMAND }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var model: Model? = null
    private var ttsManager: TtsManager? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var listeningJob: Job? = null
    private var listeningMode = ListeningMode.WAKE_WORD
    private var audioRecord: AudioRecord? = null
    private var recognizer: Recognizer? = null
    private val audioLock = Any()

    override fun onCreate() {
        super.onCreate()
        ttsManager = TtsManager(applicationContext)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> startAssistant()
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startAssistant() {
        if (isRunning.value) return
        isRunningMutable.value = true
        statusMutable.value = "Загружаю модель..."
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Cannot start background recognition without microphone permission")
            stopSelf()
            return
        }

        try {
            startForegroundCompat()
            acquireWakeLock()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enter foreground microphone mode", e)
            statusMutable.value = "Не удалось запустить фоновый режим"
            stopSelf()
            return
        }

        serviceScope.launch {
            try {
                val loadedModel = VoskModelLoader.load(applicationContext)
                if (!isRunning.value) {
                    loadedModel.close()
                    return@launch
                }
                model = loadedModel
                listeningMode = ListeningMode.WAKE_WORD
                updateStatus("Ожидаю слово «Джарвис»")
                beginListening()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start background speech recognition", e)
                updateStatus("Ошибка фонового распознавания: ${e.localizedMessage ?: "неизвестная ошибка"}")
                stopSelf()
            }
        }
    }

    private fun beginListening() {
        if (!isRunning.value || model == null || listeningJob?.isActive == true) return
        listeningJob = serviceScope.launch {
            var localRecognizer: Recognizer? = null
            var localRecorder: AudioRecord? = null
            var detectedWakeWord = false
            var command: String? = null
            try {
                val currentModel = model ?: return@launch
                localRecognizer = if (listeningMode == ListeningMode.WAKE_WORD) {
                    Recognizer(currentModel, SAMPLE_RATE.toFloat(), WakeWordMatcher.grammar)
                } else {
                    Recognizer(currentModel, SAMPLE_RATE.toFloat())
                }
                synchronized(audioLock) {
                    recognizer = localRecognizer
                }

                val minimumBuffer = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minimumBuffer <= 0) {
                    throw IllegalStateException("AudioRecord returned invalid buffer size: $minimumBuffer")
                }
                localRecorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minimumBuffer, SAMPLE_RATE * 2)
                )
                if (localRecorder.state != AudioRecord.STATE_INITIALIZED) {
                    throw IllegalStateException("AudioRecord failed to initialize")
                }
                synchronized(audioLock) {
                    audioRecord = localRecorder
                }
                localRecorder.startRecording()
                updateStatus(
                    if (listeningMode == ListeningMode.WAKE_WORD) {
                        "Ожидаю слово «Джарвис»"
                    } else {
                        "Слушаю команду"
                    }
                )

                val buffer = ShortArray(2048)
                while (isActive && isRunning.value) {
                    val samplesRead = localRecorder.read(buffer, 0, buffer.size)
                    if (samplesRead < 0) {
                        throw IllegalStateException("AudioRecord read failed: $samplesRead")
                    }
                    if (samplesRead > 0 && localRecognizer.acceptWaveForm(buffer, samplesRead)) {
                        val text = extractText(localRecognizer.result)
                        if (listeningMode == ListeningMode.WAKE_WORD && WakeWordMatcher.matches(text)) {
                            detectedWakeWord = true
                            break
                        }
                        if (listeningMode == ListeningMode.COMMAND && text.isNotBlank()) {
                            command = text
                            break
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isRunning.value) {
                    Log.e(TAG, "Background audio recognition failed", e)
                    updateStatus("Ошибка микрофона: ${e.localizedMessage ?: "неизвестная ошибка"}")
                    stopSelf()
                }
            } finally {
                localRecorder?.let(::releaseAudioRecord)
                localRecognizer?.let(::releaseRecognizer)
            }

            if (!isRunning.value || !isActive) return@launch
            when {
                detectedWakeWord -> {
                    listeningMode = ListeningMode.COMMAND
                    updateStatus("Слушаю команду")
                    withContext(Dispatchers.Main.immediate) {
                        ttsManager?.speak("Слушаю") { beginListening() }
                    }
                }
                command != null -> handleCommand(command!!)
            }
        }
    }

    private suspend fun handleCommand(text: String) {
        val result = withContext(Dispatchers.Main.immediate) {
            IntentRouter.route(text).also { it.action?.invoke() }
        }
        val history = ChatHistoryStore.load(applicationContext).toMutableList()
        history += ChatMessage(sender = MessageSender.USER, text = text)
        history += ChatMessage(sender = MessageSender.ASSISTANT, text = result.screenText)
        ChatHistoryStore.save(applicationContext, history)
        chatHistoryMutable.emit(history)

        listeningMode = if (IntentRouter.pendingCommand == null) {
            ListeningMode.WAKE_WORD
        } else {
            ListeningMode.COMMAND
        }
        updateStatus(
            if (listeningMode == ListeningMode.WAKE_WORD) {
                "Ожидаю слово «Джарвис»"
            } else {
                "Ожидаю уточнение"
            }
        )
        withContext(Dispatchers.Main.immediate) {
            ttsManager?.speak(result.speech) { beginListening() } ?: beginListening()
        }
    }

    private fun extractText(json: String): String =
        "\"text\"\\s*:\\s*\"([^\"]*)\"".toRegex()
            .find(json)
            ?.groups
            ?.get(1)
            ?.value
            ?.trim()
            .orEmpty()

    private fun updateStatus(message: String) {
        statusMutable.value = message
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(message))
    }

    private fun startForegroundCompat() {
        val notification = buildNotification("Загружаю модель...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(message: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            REQUEST_STOP_SERVICE,
            Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Джарвис работает в фоне")
            .setContentText(message)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_media_pause, "Остановить", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Фоновый ассистент",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Показывает, когда Джарвис ожидает голосовую команду"
            }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "$packageName:WakeWordService"
        ).also { it.acquire() }
    }

    private fun releaseAudioRecord(expected: AudioRecord) {
        val record = synchronized(audioLock) {
            if (audioRecord !== expected) return
            audioRecord = null
            expected
        }
        try {
            if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                record.stop()
            }
        } catch (e: IllegalStateException) {
            Log.w(TAG, "AudioRecord was already stopped", e)
        } finally {
            record.release()
        }
    }

    private fun releaseRecognizer(expected: Recognizer) {
        val current = synchronized(audioLock) {
            if (recognizer !== expected) return
            recognizer = null
            expected
        }
        current.close()
    }

    private fun releaseResources() {
        val record = synchronized(audioLock) {
            audioRecord.also { audioRecord = null }
        }
        record?.let { activeRecord ->
            try {
                if (activeRecord.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    activeRecord.stop()
                }
            } catch (e: IllegalStateException) {
                Log.w(TAG, "AudioRecord was already stopped", e)
            } finally {
                activeRecord.release()
            }
        }
        val activeRecognizer = synchronized(audioLock) {
            recognizer.also { recognizer = null }
        }
        try {
            activeRecognizer?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to close Vosk recognizer", e)
        }
        try {
            model?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to close Vosk model", e)
        }
        model = null
    }

    override fun onDestroy() {
        isRunningMutable.value = false
        statusMutable.value = "Фоновый режим выключен"
        listeningJob?.cancel()
        serviceScope.cancel()
        releaseResources()
        wakeLock?.let { lock ->
            if (lock.isHeld) lock.release()
        }
        wakeLock = null
        ttsManager?.shutdown()
        ttsManager = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.contest.offlineassistant.action.START_WAKE_WORD"
        const val ACTION_STOP = "com.contest.offlineassistant.action.STOP_WAKE_WORD"

        private const val TAG = "WakeWordService"
        private const val SAMPLE_RATE = 16_000
        private const val CHANNEL_ID = "background_assistant"
        private const val NOTIFICATION_ID = 4001
        private const val REQUEST_OPEN_APP = 4002
        private const val REQUEST_STOP_SERVICE = 4003

        private val isRunningMutable = MutableStateFlow(false)
        val isRunning = isRunningMutable.asStateFlow()

        private val statusMutable = MutableStateFlow("Фоновый режим выключен")
        val status = statusMutable.asStateFlow()

        private val chatHistoryMutable = MutableSharedFlow<List<ChatMessage>>(replay = 1)
        val chatHistory = chatHistoryMutable.asSharedFlow()
    }
}
