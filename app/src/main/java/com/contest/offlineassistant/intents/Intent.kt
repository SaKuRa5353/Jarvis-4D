package com.contest.offlineassistant.intents

import com.contest.offlineassistant.ui.HelpCategory

data class CommandResult(
    val speech: String,
    val screenText: String,
    val action: (() -> Unit)? = null,
    val requestNotificationPermission: Boolean = false,
    val helpCategories: List<HelpCategory>? = null
)

data class Intent(
    val name: String,
    val patterns: List<String>,
    val handler: (String) -> CommandResult
)
