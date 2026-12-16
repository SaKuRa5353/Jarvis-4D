package com.contest.offlineassistant.metrics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.contest.offlineassistant.ui.AppColors

@Composable
fun MetricsScreen(onBack: () -> Unit) {
    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Время и Память", "Тест WER")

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
        Surface(modifier = Modifier.fillMaxSize(), color = AppColors.Background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp, bottom = 16.dp)
            ) {
                // Top Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = null,
                            tint = AppColors.Primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Метрики 4D",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = AppColors.OnBackground
                        )
                    }

                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(AppColors.SurfaceVariant)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                            tint = AppColors.OnBackground
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = AppColors.Background,
                    contentColor = AppColors.Primary,
                    divider = {}
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            selectedContentColor = AppColors.Primary,
                            unselectedContentColor = AppColors.SubtitleText,
                            text = {
                                Text(
                                    title,
                                    color = if (selectedTab == index) AppColors.Primary else AppColors.SubtitleText,
                                    fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                when (selectedTab) {
                    0 -> PerformanceMetricsTab()
                    1 -> WerTestTab()
                }
            }
        }
    }
}

@Composable
fun PerformanceMetricsTab() {
    val metrics = MetricsManager.getCommandMetrics()
    val avgTime = MetricsManager.getAverageTotalTime()
    val ramMb = MetricsManager.getCurrentMemoryUsageMb()
    val nativeMb = MetricsManager.getNativeHeapMemoryMb()
    val modelMb = MetricsManager.getModelAssetSizeMb()
    val apkMb = MetricsManager.getApkSizeMb()
    val battery = MetricsManager.getBatteryLevel()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
                border = BorderStroke(1.dp, AppColors.CardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Системные ресурсы",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.OnBackground
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("• RAM (JVM): $ramMb MB", color = AppColors.OnBackground)
                    Text("• Native Heap: $nativeMb MB", color = AppColors.OnBackground)
                    Text("• Модель Vosk (в assets): ${String.format("%.1f", modelMb)} MB", color = AppColors.OnBackground)
                    Text("• Размер APK: ${String.format("%.1f", apkMb)} MB", color = AppColors.OnBackground)
                    Text("• Уровень батареи: $battery %", color = AppColors.OnBackground)
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
                border = BorderStroke(1.dp, AppColors.CardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Время ответа (Цель: < 2000 мс)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.OnBackground
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Среднее время ответа: ${String.format("%.0f", avgTime)} мс",
                        color = if (avgTime <= 2000) AppColors.Primary else MaterialTheme.colorScheme.error
                    )
                    Text("Всего замеров: ${metrics.size}", color = AppColors.SubtitleText)
                }
            }
        }

        item {
            Text(
                "Последние команды:",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = AppColors.OnBackground
            )
        }

        items(metrics) { m ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = AppColors.SurfaceVariant),
                border = BorderStroke(1.dp, AppColors.CardBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Команда: «${m.command}»", fontWeight = FontWeight.Bold, color = AppColors.OnBackground)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "STT: ${m.sttMs}ms | Route: ${m.routeMs}ms | TTS: ${m.ttsStartMs}ms | Total: ${m.totalMs}ms",
                        color = AppColors.SubtitleText
                    )
                }
            }
        }
    }
}

@Composable
fun WerTestTab() {
    var selectedPhrase by remember { mutableStateOf(MetricsManager.referencePhrases.first()) }
    var hypothesis by remember { mutableStateOf("") }
    var lastWer by remember { mutableStateOf<Double?>(null) }
    val werHistory = MetricsManager.getWerHistory()
    val avgWer = MetricsManager.getAverageWer()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = WindowInsets.navigationBars.asPaddingValues(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
                border = BorderStroke(1.dp, AppColors.CardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Тест качества распознавания (WER)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.OnBackground
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Эталонная фраза:", color = AppColors.SubtitleText)
                    Text(selectedPhrase, fontWeight = FontWeight.SemiBold, color = AppColors.Primary)

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = hypothesis,
                        onValueChange = { hypothesis = it },
                        label = { Text("Распознанный текст (гипотеза)") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AppColors.Primary,
                            unfocusedBorderColor = AppColors.Border,
                            focusedLabelColor = AppColors.Primary,
                            unfocusedLabelColor = AppColors.SubtitleText,
                            focusedContainerColor = AppColors.Surface,
                            unfocusedContainerColor = AppColors.Surface,
                            cursorColor = AppColors.Primary,
                            focusedTextColor = AppColors.OnBackground,
                            unfocusedTextColor = AppColors.OnBackground
                        )
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val wer = MetricsManager.evaluateWer(selectedPhrase, hypothesis)
                            lastWer = wer
                        },
                        modifier = Modifier.align(Alignment.End),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Primary,
                            contentColor = AppColors.OnPrimary
                        )
                    ) {
                        Text("Оценить WER")
                    }

                    if (lastWer != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "WER для фразы: ${String.format("%.2f", lastWer!! * 100)}%",
                            fontWeight = FontWeight.Bold,
                            color = AppColors.Primary
                        )
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
                border = BorderStroke(1.dp, AppColors.CardBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Средний WER по сессии: ${String.format("%.2f", avgWer * 100)}%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.OnBackground
                    )
                    Text("Замеров WER: ${werHistory.size}", color = AppColors.SubtitleText)
                }
            }
        }

        item {
            Text(
                "Выберите тестовую фразу:",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = AppColors.OnBackground
            )
        }

        items(MetricsManager.referencePhrases) { phrase ->
            OutlinedButton(
                onClick = {
                    selectedPhrase = phrase
                    hypothesis = phrase
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.OnBackground),
                border = BorderStroke(1.dp, AppColors.Border)
            ) {
                Text(phrase)
            }
        }
    }
}
