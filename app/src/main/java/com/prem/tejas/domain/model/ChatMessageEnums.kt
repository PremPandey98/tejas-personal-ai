package com.prem.tejas.domain.model

enum class ChatMessageRole {
    USER,
    ASSISTANT,
    SYSTEM
}

enum class ChatMessageStatus {
    COMPLETED,
    STREAMING,
    CANCELLED,
    ERROR,
    INTERRUPTED
}

