package com.contest.offlineassistant.intents

data class CommandResult(
    val speech: String,
    val screenText: String,
    val action: (() -> Unit)? = null,
    val requestNotificationPermission: Boolean = false
)

data class Intent(
    val name: String,
    val patterns: List<String>,
    val handler: (String) -> CommandResult
)
