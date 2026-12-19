package com.prem.tejas.ai.runtime

import org.junit.Assert.assertEquals
import org.junit.Test

class GenerationRequestTest {

    @Test(expected = IllegalArgumentException::class)
    fun `rejects blank user prompt`() {
        GenerationRequest(userPrompt = "   ")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects blank system prompt when non-null`() {
        GenerationRequest(userPrompt = "Hello", systemPrompt = "")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects blank chat history message`() {
        ChatMessage(ChatRole.ASSISTANT, " ")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `validate rejects maxOutputTokens larger than runtime context`() {
        val req = GenerationRequest(userPrompt = "Summarize notes", maxOutputTokens = 2048)
        req.validate(maxContextLength = 1024)
    }

    @Test
    fun `toOrderedMessages places system then history then active user prompt`() {
        val req = GenerationRequest(
            systemPrompt = "You are TEJAS.",
            conversationHistory = listOf(
                ChatMessage(ChatRole.USER, "Hi"),
                ChatMessage(ChatRole.ASSISTANT, "Hello!")
            ),
            userPrompt = "What is 2+2?"
        )

        val ordered = req.toOrderedMessages()
        assertEquals(4, ordered.size)
        assertEquals(ChatRole.SYSTEM, ordered[0].role)
        assertEquals(ChatRole.USER, ordered[1].role)
        assertEquals(ChatRole.ASSISTANT, ordered[2].role)
        assertEquals(ChatRole.USER, ordered[3].role)
        assertEquals("What is 2+2?", ordered[3].content)
    }
}

