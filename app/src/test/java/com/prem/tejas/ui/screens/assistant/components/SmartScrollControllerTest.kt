package com.prem.tejas.ui.screens.assistant.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartScrollControllerTest {

    @Test
    fun followsUpdatesWhenAtBottomAndHidesButton() {
        val controller = SmartScrollController()
        assertTrue(controller.shouldFollowUpdate(hasMessages = true))
        assertFalse(controller.shouldShowScrollToBottomButton(hasMessages = true, isAtBottom = true))
    }

    @Test
    fun stopsFollowingWhenUserScrollsUpAndShowsButton() {
        val controller = SmartScrollController()
        controller.onScrollStateChanged(isUserScrolling = true, isAtBottom = false)

        assertFalse(controller.autoFollow)
        assertFalse(controller.shouldFollowUpdate(hasMessages = true))
        assertTrue(controller.shouldShowScrollToBottomButton(hasMessages = true, isAtBottom = false))
    }

    @Test
    fun resumesFollowingOnButtonClickOrReturningToBottom() {
        val controller = SmartScrollController()
        controller.onScrollStateChanged(isUserScrolling = true, isAtBottom = false)
        assertFalse(controller.autoFollow)

        controller.onScrollToBottomClicked()
        assertTrue(controller.autoFollow)
        assertTrue(controller.shouldFollowUpdate(hasMessages = true))

        controller.onScrollStateChanged(isUserScrolling = true, isAtBottom = false)
        controller.onScrollStateChanged(isUserScrolling = false, isAtBottom = true)
        assertTrue(controller.autoFollow)
        assertFalse(controller.shouldShowScrollToBottomButton(hasMessages = true, isAtBottom = true))
    }

    @Test
    fun resetsAutoFollowWhenConversationChanges() {
        val controller = SmartScrollController()
        controller.onScrollStateChanged(isUserScrolling = true, isAtBottom = false)
        assertFalse(controller.autoFollow)

        controller.onConversationChanged()
        assertTrue(controller.autoFollow)
    }

    @Test
    fun hidesButtonWhenConversationIsEmpty() {
        val controller = SmartScrollController()
        assertFalse(controller.shouldShowScrollToBottomButton(hasMessages = false, isAtBottom = false))
    }
}

