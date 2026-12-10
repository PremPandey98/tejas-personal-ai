package com.prem.tejas.ui.screens.assistant

import androidx.compose.runtime.Immutable

@Immutable
data class AssistantMessage(
    val id: String,
    val text: String,
    val isUser: Boolean,
    val timestamp: String,
    val isDemo: Boolean = false
)

object AssistantSampleData {
    val suggestedPrompts: List<String> = listOf(
        "Summarize my day",
        "Check pending tasks",
        "What can TEJAS do?"
    )

    val initialMessages: List<AssistantMessage> = listOf(
        AssistantMessage(
            id = "m1",
            text = "Good morning. I am TEJAS, your Personal Intelligence System. How can I help you organize your day?",
            isUser = false,
            timestamp = "09:30 AM",
            isDemo = true
        ),
        AssistantMessage(
            id = "m2",
            text = "Show me a quick overview of my day.",
            isUser = true,
            timestamp = "09:31 AM"
        ),
        AssistantMessage(
            id = "m3",
            text = "[Demo Preview] You have 3 sample pending tasks and 2 upcoming reminders. Live AI reasoning and personal data tools will be connected in upcoming milestones.",
            isUser = false,
            timestamp = "09:31 AM",
            isDemo = true
        )
    )
}

