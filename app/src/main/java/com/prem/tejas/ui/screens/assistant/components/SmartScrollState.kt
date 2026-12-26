package com.prem.tejas.ui.screens.assistant.components

/**
 * Pure state machine governing smart auto-scroll during chat streaming.
 *
 * Keeps the user pinned to the latest tokens only while [autoFollow] is enabled; scrolling upward
 * immediately disables auto-follow and shows the scroll-to-bottom button until the user returns
 * to the bottom or taps the button.
 */
class SmartScrollController(initialAutoFollow: Boolean = true) {
    var autoFollow: Boolean = initialAutoFollow
        private set

    fun onScrollStateChanged(isUserScrolling: Boolean, isAtBottom: Boolean) {
        when {
            isAtBottom -> autoFollow = true
            isUserScrolling -> autoFollow = false
        }
    }

    fun onScrollToBottomClicked() {
        autoFollow = true
    }

    fun onConversationChanged() {
        autoFollow = true
    }

    fun shouldFollowUpdate(hasMessages: Boolean): Boolean = hasMessages && autoFollow

    fun shouldShowScrollToBottomButton(hasMessages: Boolean, isAtBottom: Boolean): Boolean =
        hasMessages && !isAtBottom
}

