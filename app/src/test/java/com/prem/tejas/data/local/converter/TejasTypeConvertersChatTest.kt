package com.prem.tejas.data.local.converter

import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemorySourceType
import org.junit.Assert.assertEquals
import org.junit.Test

class TejasTypeConvertersChatTest {

    private val converters = TejasTypeConverters()

    @Test
    fun chatMessageRole_roundTripsAllKnownValues() {
        ChatMessageRole.entries.forEach { role ->
            val encoded = converters.fromChatMessageRole(role)
            assertEquals(role, converters.toChatMessageRole(encoded))
        }
    }

    @Test
    fun chatMessageRole_unknownValueFallsBackToUser() {
        assertEquals(ChatMessageRole.USER, converters.toChatMessageRole("FUTURE_ROLE"))
        assertEquals(ChatMessageRole.USER, converters.toChatMessageRole(""))
    }

    @Test
    fun chatMessageStatus_roundTripsAllKnownValues() {
        ChatMessageStatus.entries.forEach { status ->
            val encoded = converters.fromChatMessageStatus(status)
            assertEquals(status, converters.toChatMessageStatus(encoded))
        }
    }

    @Test
    fun chatMessageStatus_unknownValueFallsBackToInterrupted() {
        assertEquals(
            ChatMessageStatus.INTERRUPTED,
            converters.toChatMessageStatus("UNKNOWN_FUTURE_STATUS")
        )
        assertEquals(
            ChatMessageStatus.INTERRUPTED,
            converters.toChatMessageStatus("")
        )
    }

    @Test
    fun memoryApprovalStatus_roundTripsAndUnknownFallsBackToPendingReview() {
        MemoryApprovalStatus.entries.forEach { status ->
            assertEquals(status, converters.toMemoryApprovalStatus(converters.fromMemoryApprovalStatus(status)))
        }
        assertEquals(
            MemoryApprovalStatus.PENDING_REVIEW,
            converters.toMemoryApprovalStatus("UNKNOWN_FUTURE_APPROVAL")
        )
        assertEquals(
            MemoryApprovalStatus.PENDING_REVIEW,
            converters.toMemoryApprovalStatus("")
        )
    }

    @Test
    fun memorySourceType_roundTripsAndUnknownFallsBackToManual() {
        MemorySourceType.entries.forEach { source ->
            assertEquals(source, converters.toMemorySourceType(converters.fromMemorySourceType(source)))
        }
        assertEquals(
            MemorySourceType.MANUAL,
            converters.toMemorySourceType("UNKNOWN_FUTURE_SOURCE")
        )
        assertEquals(
            MemorySourceType.MANUAL,
            converters.toMemorySourceType("")
        )
    }
}

