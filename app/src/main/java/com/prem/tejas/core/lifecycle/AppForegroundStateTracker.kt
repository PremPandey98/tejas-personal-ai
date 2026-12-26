package com.prem.tejas.core.lifecycle

import com.prem.tejas.ai.modelmanager.domain.runtime.RuntimeLifecycleCoordinator

/**
 * Pure, Activity-reference-free foreground/background state tracker that feeds
 * [RuntimeLifecycleCoordinator.onForegroundStateChanged] without duplicate transitions or
 * false background events during configuration changes.
 *
 * Backgrounding never unloads a resident model mid-generation; it only signals
 * [RuntimeLifecycleCoordinator] so new heavyweight model loads/switches wait for foreground.
 */
class AppForegroundStateTracker(
    private val lifecycleCoordinator: RuntimeLifecycleCoordinator
) {
    private val lock = Any()
    private var startedCount = 0
    private var lastReportedForeground: Boolean? = null

    val startedActivityCount: Int
        get() = synchronized(lock) { startedCount }

    val isForeground: Boolean
        get() = synchronized(lock) { lastReportedForeground == true }

    fun onActivityStarted() {
        val shouldNotify = synchronized(lock) {
            startedCount++
            if (startedCount > 0 && lastReportedForeground != true) {
                lastReportedForeground = true
                true
            } else {
                false
            }
        }
        if (shouldNotify) {
            lifecycleCoordinator.onForegroundStateChanged(true)
        }
    }

    fun onActivityStopped(isChangingConfigurations: Boolean) {
        val shouldNotifyBackground = synchronized(lock) {
            if (startedCount > 0) {
                startedCount--
            }
            if (isChangingConfigurations) {
                // Keep foreground state true across Activity recreation so rotation never
                // triggers a false background transition.
                false
            } else if (startedCount == 0 && lastReportedForeground != false) {
                lastReportedForeground = false
                true
            } else {
                false
            }
        }
        if (shouldNotifyBackground) {
            lifecycleCoordinator.onForegroundStateChanged(false)
        }
    }
}

