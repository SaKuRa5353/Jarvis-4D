package com.contest.offlineassistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.contest.offlineassistant.intents.IntentRouter
import com.contest.offlineassistant.intents.NotesAutomationManager
import com.contest.offlineassistant.metrics.MetricsManager
import com.contest.offlineassistant.metrics.MetricsScreen
import com.contest.offlineassistant.reminders.ReminderScheduler
import com.contest.offlineassistant.storage.ChatHistoryStore
import com.contest.offlineassistant.stt.VoskRecognizerManager
import com.contest.offlineassistant.stt.WakeWordService
import com.contest.offlineassistant.tts.TtsManager
import com.contest.offlineassistant.ui.ChatMessage
import com.contest.offlineassistant.ui.MainScreen
import com.contest.offlineassistant.ui.MessageSender
import com.contest.offlineassistant.utils.NameManager
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var ttsManager: TtsManager
    private lateinit var voskManager: VoskRecognizerManager
    private var voskManagerPausedForWakeWord = false

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.RECORD_AUDIO] == true) {
            Log.d(TAG, "RECORD_AUDIO permission granted")
            if (!WakeWordService.isRunning.value) {
                voskManager.initModel(lifecycleScope)
            }
        } else {
            Log.w(TAG, "RECORD_AUDIO permission denied")
        }
    }

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            ReminderScheduler.restore(this)
        } else {
            Log.w(TAG, "POST_NOTIFICATIONS permission denied")
        }
    }

    private val requestWakeWordNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startWakeWordService()
        } else {
            Toast.makeText(this, "Для фонового режима нужно разрешить уведомления", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        ttsManager = TtsManager(this)
        voskManager = VoskRecognizerManager(this)
        voskManagerPausedForWakeWord = WakeWordService.isRunning.value
        IntentRouter.init(this)
        MetricsManager.init(this)

        // Check required audio & location permissions
        val requiredPermissions = arrayOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        val missing = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty() && !WakeWordService.isRunning.value) {
            voskManager.initModel(lifecycleScope)
        } else if (missing.isNotEmpty()) {
            requestPermissionLauncher.launch(requiredPermissions)
        }

        lifecycleScope.launch {
            WakeWordService.isRunning.collect { running ->
                if (!running && voskManagerPausedForWakeWord) {
                    voskManagerPausedForWakeWord = false
                    if (
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    ) {
                        voskManager.initModel(lifecycleScope)
                    }
                }
            }
        }

        setContent {
            val isModelLoaded by voskManager.isModelLoaded.collectAsState()
            val isListening by voskManager.isListening.collectAsState()
            val statusMessage by voskManager.statusMessage.collectAsState()
            val recognizedText by voskManager.recognizedText.collectAsState()
            val isWakeWordActive by WakeWordService.isRunning.collectAsState()
            val wakeWordStatus by WakeWordService.status.collectAsState()

            var showMetricsScreen by rememberSaveable { mutableStateOf(false) }
            var userName by rememberSaveable { mutableStateOf(NameManager.getUserName(this) ?: "") }

            val chatMessages = remember {
                mutableStateListOf<ChatMessage>().apply {
                    addAll(ChatHistoryStore.load(this@MainActivity))
                    if (isEmpty()) {
                        add(
                            ChatMessage(
                                sender = MessageSender.ASSISTANT,
                                text = if (userName.isNotBlank()) {
                                    "Привет, $userName! Я офлайн голосовой помощник. Напишите или скажите «помоги» для списка всех команд."
                                } else {
                                    "Привет! Я офлайн голосовой помощник. Напишите или скажите «помоги» для списка всех команд."
                                }
                            )
                        )
                    }
                }
            }

            // Сохраняем историю чата в JSON при каждом изменении
            LaunchedEffect(chatMessages) {
                snapshotFlow { chatMessages.toList() }.collect { messages ->
                    ChatHistoryStore.save(this@MainActivity, messages)
                }
            }

            LaunchedEffect(Unit) {
                WakeWordService.chatHistory.collect { messages ->
                    chatMessages.clear()
                    chatMessages.addAll(messages)
                }
            }

            // Listener for countdown timer completion
            LaunchedEffect(Unit) {
                IntentRouter.onTimerFinishedListener = { message ->
                    chatMessages.add(ChatMessage(sender = MessageSender.ASSISTANT, text = message))
                    ttsManager.speak(message)
                }
            }

            // Listener для результата чтения списка системных заметок
            LaunchedEffect(Unit) {
                NotesAutomationManager.onNotesListReadyListener = { notes ->
                    val message: String
                    val speech: String
                    if (notes.isNullOrEmpty()) {
                        // Пустой список — либо нет заметок, либо не смогли прочитать
                        // структуру UI на этом устройстве.
                        message = "На этом устройстве чтение системных заметок не поддерживается."
                        speech = "На этом устройстве чтение системных заметок не поддерживается"
                    } else {
                        message = "Заметки на телефоне:\n" + notes.joinToString("\n• ", prefix = "• ")
                        speech = "Заметки на телефоне: ${notes.joinToString(", ")}"
                    }
                    chatMessages.add(ChatMessage(sender = MessageSender.ASSISTANT, text = message))
                    ttsManager.speak(speech)
                }
            }

            if (showMetricsScreen) {
                MetricsScreen(onBack = { showMetricsScreen = false })
            } else {
                // Handle recognized speech via IntentRouter with Metrics timing & Messenger Chat Feed
                val handleCommand: (String) -> Unit = { command ->
                    val startTime = SystemClock.elapsedRealtime()
                    Log.d(TAG, "Command received: $command")

                    // Добавляем сообщение пользователя в чат
                    chatMessages.add(ChatMessage(sender = MessageSender.USER, text = command))

                    val routeStart = SystemClock.elapsedRealtime()
                    val commandResult = IntentRouter.route(command)
                    val routeEnd = SystemClock.elapsedRealtime()

                    // Добавляем ответ ассистента в чат
                    chatMessages.add(
                        ChatMessage(
                            sender = MessageSender.ASSISTANT,
                            text = commandResult.screenText,
                            helpCategories = commandResult.helpCategories
                        )
                    )

                    val ttsStart = SystemClock.elapsedRealtime()
                    ttsManager.speak(commandResult.speech)
                    val ttsEnd = SystemClock.elapsedRealtime()

                    val totalTime = ttsEnd - startTime
                    val routeTime = routeEnd - routeStart
                    val sttTime = routeStart - startTime
                    val ttsStartTime = ttsStart - startTime

                    MetricsManager.logCommandMetric(command, sttTime, routeTime, ttsStartTime, totalTime)

                    commandResult.action?.invoke()
                    if (
                        commandResult.requestNotificationPermission &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                MainScreen(
                    isModelLoaded = isModelLoaded,
                    isListening = isListening,
                    isWakeWordActive = isWakeWordActive,
                    statusMessage = if (isWakeWordActive) wakeWordStatus else statusMessage,
                    chatMessages = chatMessages,
                    userName = userName,
                    onSaveName = { name ->
                        NameManager.saveUserName(this, name)
                        userName = name
                        IntentRouter.saveUserName(name)
                        val greeting = "Привет, $name! Я офлайн голосовой помощник. Напишите или скажите «помоги» для списка всех команд."
                        if (chatMessages.isNotEmpty() && chatMessages[0].sender == MessageSender.ASSISTANT) {
                            chatMessages[0] = ChatMessage(id = chatMessages[0].id, sender = MessageSender.ASSISTANT, text = greeting)
                        }
                        ttsManager.speak("Привет, $name! Я офлайн ассистент.")
                    },
                    onStartListening = {
                        voskManager.startListening { result ->
                            handleCommand(result)
                        }
                    },
                    onStopListening = {
                        voskManager.stopListening()
                    },
                    onToggleWakeWord = {
                        if (isWakeWordActive) {
                            stopService(Intent(this@MainActivity, WakeWordService::class.java))
                        } else if (
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            requestWakeWordNotificationPermissionLauncher.launch(
                                Manifest.permission.POST_NOTIFICATIONS
                            )
                        } else {
                            startWakeWordService()
                        }
                    },
                    onSendCommand = { command ->
                        handleCommand(command)
                    },
                    onOpenMetrics = {
                        showMetricsScreen = true
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        voskManager.cleanup()
        ttsManager.shutdown()
    }

    private fun startWakeWordService() {
        if (
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Toast.makeText(this, "Нет разрешения на использование микрофона", Toast.LENGTH_LONG).show()
            return
        }

        voskManager.stopListening()
        voskManager.cleanup()
        voskManagerPausedForWakeWord = true
        try {
            ContextCompat.startForegroundService(
                this,
                Intent(this, WakeWordService::class.java).setAction(WakeWordService.ACTION_START)
            )
        } catch (e: Exception) {
            voskManagerPausedForWakeWord = false
            Log.e(TAG, "Failed to start background assistant service", e)
            voskManager.initModel(lifecycleScope)
            Toast.makeText(this, "Не удалось включить фоновый режим", Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        ReminderScheduler.restore(this)
    }

    companion object {
        private const val TAG = "MainActivity"
    }
}
