package com.contest.offlineassistant.ui

import android.annotation.SuppressLint
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicNone
import androidx.compose.material.icons.filled.SettingsVoice
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

// ВАЖНО: Классы ChatMessage и MessageSender уже есть в проекте (ui/ChatMessage.kt).

private val quickCommands = listOf(
    "Помоги",
    "Какой заряд батареи",
    "Напомни …",
    "Запусти …"
)

@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
fun MainScreen(
    isModelLoaded: Boolean,
    isListening: Boolean,
    isWakeWordActive: Boolean,
    statusMessage: String,
    chatMessages: List<ChatMessage>,
    userName: String,
    onSaveName: (String) -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onSendCommand: (String) -> Unit,
    onOpenMetrics: () -> Unit,
    activeTimerLabel: String? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    var showOnboardingDialog by remember { mutableStateOf(userName.isBlank()) }
    var typedCommand by remember { mutableStateOf("") }

    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            coroutineScope.launch {
                listState.animateScrollToItem(chatMessages.size - 1)
            }
        }
    }

    LaunchedEffect(isPressed) {
        if (isPressed) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onStartListening()
        } else {
            onStopListening()
        }
    }

    val darkColorScheme = darkColorScheme(
        background = AppColors.Background,
        surface = AppColors.Surface,
        surfaceVariant = AppColors.SurfaceVariant,
        primary = AppColors.Primary,
        secondary = AppColors.Secondary,
        tertiary = AppColors.Tertiary,
        onBackground = AppColors.OnBackground,
        onSurface = AppColors.OnBackground,
        onPrimary = AppColors.OnPrimary
    )

    MaterialTheme(colorScheme = darkColorScheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            AppColors.BackgroundGradientStart,
                            AppColors.BackgroundGradientMid,
                            AppColors.BackgroundGradientEnd
                        )
                    )
                )
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                val isWideScreen = maxWidth >= 600.dp

                if (isWideScreen) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1.3f)
                                .fillMaxHeight()
                        ) {
                            HeaderSection(
                                statusMessage = statusMessage,
                                isWakeWordActive = isWakeWordActive,
                                canToggleWakeWord = isWakeWordActive || (isModelLoaded && !isListening),
                                onToggleWakeWord = onToggleWakeWord,
                                onOpenMetrics = onOpenMetrics
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            if (activeTimerLabel != null) {
                                ActiveTimerBanner(label = activeTimerLabel)
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                            ChatFeed(
                                messages = chatMessages,
                                listState = listState,
                                modifier = Modifier.weight(1f),
                                onExampleClick = { typedCommand = it }
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(0.9f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(modifier = Modifier.height(20.dp))
                            PttButtonWithVisualizer(
                                isModelLoaded = isModelLoaded && !isWakeWordActive,
                                isListening = isListening,
                                interactionSource = interactionSource,
                                isBackgroundListening = isWakeWordActive
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                SuggestionChips(onSuggestionClick = { typedCommand = it })
                                Spacer(modifier = Modifier.height(8.dp))
                                InputArea(
                                    value = typedCommand,
                                    onValueChange = { typedCommand = it },
                                    onSendCommand = onSendCommand,
                                    enabled = !isWakeWordActive
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                    HeaderSection(
                        statusMessage = statusMessage,
                        isWakeWordActive = isWakeWordActive,
                        canToggleWakeWord = isWakeWordActive || (isModelLoaded && !isListening),
                        onToggleWakeWord = onToggleWakeWord,
                        onOpenMetrics = onOpenMetrics
                    )

                        Spacer(modifier = Modifier.height(12.dp))

                        if (activeTimerLabel != null) {
                            ActiveTimerBanner(label = activeTimerLabel)
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        ChatFeed(
                            messages = chatMessages,
                            listState = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            onExampleClick = { typedCommand = it }
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        SuggestionChips(onSuggestionClick = { typedCommand = it })

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .imePadding()
                                .padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PttButtonCompact(
                                isModelLoaded = isModelLoaded && !isWakeWordActive,
                                isListening = isListening,
                                interactionSource = interactionSource,
                                isBackgroundListening = isWakeWordActive
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                InputArea(
                                    value = typedCommand,
                                    onValueChange = { typedCommand = it },
                                    onSendCommand = onSendCommand,
                                    enabled = !isWakeWordActive
                                )
                            }
                        }
                    }
                }

                if (showOnboardingDialog) {
                    OnboardingNameDialog(
                        onConfirm = { name ->
                            if (name.isNotBlank()) {
                                onSaveName(name)
                                showOnboardingDialog = false
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun SuggestionChips(onSuggestionClick: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        quickCommands.forEach { command ->
            AssistChip(
                onClick = { onSuggestionClick(command) },
                label = { Text(command, style = MaterialTheme.typography.labelMedium) },
                border = BorderStroke(1.dp, AppColors.Border),
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = AppColors.Surface,
                    labelColor = AppColors.OnBackground
                ),
                shape = RoundedCornerShape(16.dp)
            )
        }
    }
}

@Composable
fun ActiveTimerBanner(label: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AppColors.SurfaceVariant.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, AppColors.Tertiary.copy(alpha = 0.5f))
    ) {
        Text(
            text = "⏱️ Таймер: $label",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = AppColors.Tertiary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}

@Composable
fun OnboardingNameDialog(onConfirm: (String) -> Unit) {
    var inputName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.SettingsVoice,
                    contentDescription = null,
                    tint = AppColors.Primary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Добро пожаловать",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = AppColors.Primary
                )
            }
        },
        text = {
            Column {
                Text(
                    text = "Я офлайн-ассистент 4D. Как к вам обращаться?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.OnBackground
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = inputName,
                    onValueChange = { inputName = it },
                    label = { Text("Ваше имя") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AppColors.Primary,
                        unfocusedBorderColor = AppColors.Border,
                        focusedLabelColor = AppColors.Primary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (inputName.isNotBlank()) {
                        onConfirm(inputName.trim())
                    }
                },
                enabled = inputName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.Primary,
                    contentColor = AppColors.OnPrimary
                )
            ) {
                Text("Начать", fontWeight = FontWeight.Bold)
            }
        },
        containerColor = AppColors.Surface,
        shape = RoundedCornerShape(24.dp)
    )
}

@Composable
fun HeaderSection(
    statusMessage: String,
    isWakeWordActive: Boolean,
    canToggleWakeWord: Boolean,
    onToggleWakeWord: () -> Unit,
    onOpenMetrics: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.SettingsVoice,
                    contentDescription = null,
                    tint = AppColors.Primary,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ассистент 4D",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = AppColors.OnBackground,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = AppColors.SubtitleText,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.Surface)
                    .border(BorderStroke(1.dp, AppColors.Border), RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenMetrics),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Analytics,
                    contentDescription = "Метрики 4D",
                    tint = AppColors.Primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onToggleWakeWord,
            enabled = canToggleWakeWord,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isWakeWordActive) AppColors.Primary else AppColors.Surface,
                contentColor = if (isWakeWordActive) AppColors.OnPrimary else AppColors.OnBackground,
                disabledContainerColor = AppColors.Surface,
                disabledContentColor = AppColors.SubtitleText
            ),
            border = BorderStroke(
                1.dp,
                if (isWakeWordActive) AppColors.Primary else AppColors.Border
            )
        ) {
            Icon(
                imageVector = if (isWakeWordActive) Icons.Filled.Mic else Icons.Filled.MicNone,
                contentDescription = null,
                tint = if (isWakeWordActive) AppColors.OnPrimary else AppColors.OnBackground
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isWakeWordActive) {
                    "Выключить фоновое прослушивание"
                } else {
                    "Включить фоновое прослушивание"
                },
                color = if (isWakeWordActive) AppColors.OnPrimary else AppColors.OnBackground
            )
        }
    }
}

@Composable
fun ChatFeed(
    messages: List<ChatMessage>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    modifier: Modifier = Modifier,
    onExampleClick: (String) -> Unit = {}
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = AppColors.ChatSurface.copy(alpha = 0.8f)
        ),
        border = BorderStroke(1.dp, AppColors.Border.copy(alpha = 0.5f))
    ) {
        if (messages.isEmpty()) {
            EmptyStateHint(modifier = Modifier.fillMaxSize())
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    ChatBubble(message = msg, onExampleClick = onExampleClick)
                }
            }
        }
    }
}

@Composable
fun EmptyStateHint(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.SettingsVoice,
            contentDescription = null,
            tint = AppColors.Primary,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Скажите «помоги»",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = AppColors.OnBackground,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Например: «напомни купить хлеб»",
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.SubtitleText,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "«запусти телеграм»",
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.SubtitleText,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
fun ChatBubble(
    message: ChatMessage,
    onExampleClick: (String) -> Unit = {}
) {
    val isUser = message.sender == MessageSender.USER
    val isList = !isUser && message.text.contains("\n•")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = if (isUser) {
                RoundedCornerShape(20.dp, 20.dp, 4.dp, 20.dp)
            } else {
                RoundedCornerShape(20.dp, 20.dp, 20.dp, 4.dp)
            },
            color = if (isUser) AppColors.UserBubble.copy(alpha = 0.8f) else AppColors.SurfaceVariant.copy(alpha = 0.8f),
            border = BorderStroke(
                1.dp,
                if (isUser) AppColors.UserBorder.copy(alpha = 0.4f) else AppColors.AssistantBorder.copy(alpha = 0.4f)
            ),
            modifier = Modifier.widthIn(max = if (message.helpCategories != null) 380.dp else 340.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (message.helpCategories != null) {
                    HelpCategoriesContent(message.helpCategories!!, onExampleClick)
                } else if (isList) {
                    val lines = message.text.split("\n")
                    lines.forEach { line ->
                        val trimmed = line.trim()
                        if (trimmed.startsWith("•")) {
                            Row(
                                modifier = Modifier.padding(top = 6.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.bodyLarge,
                                    lineHeight = 24.sp,
                                    color = AppColors.Primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = trimmed.removePrefix("•").trimStart(),
                                    style = MaterialTheme.typography.bodyLarge,
                                    lineHeight = 24.sp,
                                    color = AppColors.OnBackground
                                )
                            }
                        } else if (trimmed.isNotEmpty()) {
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyLarge,
                                lineHeight = 24.sp,
                                color = AppColors.OnBackground,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                } else {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = AppColors.OnBackground
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = message.time,
                    style = MaterialTheme.typography.labelSmall,
                    color = AppColors.SubtitleText,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

@Composable
private fun HelpCategoriesContent(
    categories: List<HelpCategory>,
    onExampleClick: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        categories.forEach { category ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = categoryIcon(category.icon),
                        contentDescription = null,
                        tint = AppColors.Primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = category.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = AppColors.OnBackground
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                category.items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { item.example?.let(onExampleClick) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppColors.SubtitleText,
                            modifier = Modifier.weight(1f)
                        )
                        if (item.example != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "«${item.example}»",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppColors.Primary
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun categoryIcon(key: String) = when (key) {
    "apps" -> Icons.Default.Apps
    "notes" -> Icons.Default.Notes
    "shopping" -> Icons.Default.ShoppingCart
    "map" -> Icons.Default.Map
    "system" -> Icons.Default.Settings
    else -> Icons.Default.SettingsVoice
}

@Composable
fun PttButtonCompact(
    isModelLoaded: Boolean,
    isListening: Boolean,
    interactionSource: MutableInteractionSource,
    isBackgroundListening: Boolean = false
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave")
    val waveScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.4f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "waveScale"
    )

    if (isBackgroundListening) {
        // Фоновый режим активен — показываем замок вместо спиннера.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(72.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(AppColors.Surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Фоновое прослушивание активно",
                    tint = AppColors.Primary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        return
    }

    if (!isModelLoaded) {
        ModelLoadingIndicator(compact = true)
        return
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(72.dp)
    ) {
        if (isListening) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = (size.minDimension / 2) * waveScale
                drawCircle(
                    color = AppColors.Listening.copy(alpha = 0.3f),
                    radius = radius,
                    style = Stroke(width = 4.dp.toPx())
                )
            }
        }

        val buttonGradient = Brush.linearGradient(
            colors = if (isListening) listOf(AppColors.Listening, AppColors.Secondary)
            else listOf(AppColors.Primary, AppColors.Tertiary)
        )

        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(buttonGradient)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = isModelLoaded,
                    onClick = {}
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isListening) Icons.Filled.Mic else Icons.Filled.MicNone,
                contentDescription = "Микрофон",
                tint = if (isListening) Color.White else AppColors.OnPrimary,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
fun PttButtonWithVisualizer(
    isModelLoaded: Boolean,
    isListening: Boolean,
    interactionSource: MutableInteractionSource,
    isBackgroundListening: Boolean = false
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wave")
    val waveScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.8f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "waveScale"
    )

    val waveAlpha by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = if (isListening) 0f else 0.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "waveAlpha"
    )

    if (isBackgroundListening) {
        // Фоновый режим активен — показываем замок вместо спиннера.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(110.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(110.dp)
                    .clip(CircleShape)
                    .background(AppColors.Surface),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = "Фоновое прослушивание активно",
                        tint = AppColors.Primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Джарвис",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = AppColors.OnBackground
                    )
                }
            }
        }
        return
    }

    if (!isModelLoaded) {
        ModelLoadingIndicator(compact = false)
        return
    }

    val buttonGradient = Brush.linearGradient(
        colors = if (isListening) listOf(AppColors.Listening, AppColors.Secondary)
        else listOf(AppColors.Primary, AppColors.Tertiary)
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(180.dp)
    ) {
        if (isListening) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = (size.minDimension / 2) * waveScale
                drawCircle(
                    color = AppColors.Listening.copy(alpha = waveAlpha),
                    radius = radius
                )
            }
        }

        Box(
            modifier = Modifier
                .size(110.dp)
                .clip(CircleShape)
                .background(buttonGradient)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = isModelLoaded,
                    onClick = {}
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = if (isListening) Icons.Filled.Mic else Icons.Filled.MicNone,
                    contentDescription = "Микрофон",
                    tint = if (isListening) Color.White else AppColors.OnPrimary,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isListening) "Слушаю" else "Удерживай",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isListening) Color.White else AppColors.OnPrimary
                )
            }
        }
    }
}

@Composable
fun ModelLoadingIndicator(compact: Boolean) {
    if (compact) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(
                color = AppColors.Primary,
                strokeWidth = 3.dp,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Загружаю модель…",
                style = MaterialTheme.typography.labelSmall,
                color = AppColors.SubtitleText
            )
        }
    } else {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(
                color = AppColors.Primary,
                strokeWidth = 5.dp,
                modifier = Modifier.size(96.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Загружаю модель…",
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.SubtitleText
            )
        }
    }
}

@Composable
fun InputArea(
    value: String,
    onValueChange: (String) -> Unit,
    onSendCommand: (String) -> Unit,
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        placeholder = { Text("Введите команду...", color = AppColors.PlaceholderText) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AppColors.Primary,
            unfocusedBorderColor = AppColors.Border,
            focusedContainerColor = AppColors.Surface.copy(alpha = 0.9f),
            unfocusedContainerColor = AppColors.Surface.copy(alpha = 0.9f),
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(
            onSend = {
                if (value.isNotBlank()) {
                    onSendCommand(value)
                    onValueChange("")
                }
            }
        ),
        trailingIcon = {
            IconButton(
                enabled = enabled,
                onClick = {
                    if (value.isNotBlank()) {
                        onSendCommand(value)
                        onValueChange("")
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Отправить",
                    tint = AppColors.Primary
                )
            }
        }
    )
}

@Preview(name = "Dark Messenger Theme", device = "spec:width=411dp,height=891dp", showBackground = true)
@Composable
fun MainScreenPreview() {
    val sampleMessages = remember {
        mutableStateListOf(
            ChatMessage(sender = MessageSender.ASSISTANT, text = "Привет, Алексей! Чем могу помочь?"),
            ChatMessage(sender = MessageSender.USER, text = "помоги"),
            ChatMessage(sender = MessageSender.ASSISTANT, text = "Я офлайн-ассистент 4D.\n• «Привет»\n• «Создай заметку»\n• «Поставь будильник»")
        )
    }
    MainScreen(
        isModelLoaded = true,
        isListening = false,
        isWakeWordActive = false,
        statusMessage = "Модель готова к работе",
        chatMessages = sampleMessages,
        userName = "Алексей",
        onSaveName = {},
        onStartListening = {},
        onStopListening = {},
        onToggleWakeWord = {},
        onSendCommand = {},
        onOpenMetrics = {}
    )
}
