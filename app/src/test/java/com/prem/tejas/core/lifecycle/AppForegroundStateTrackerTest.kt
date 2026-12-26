package com.prem.tejas.core.lifecycle

import com.prem.tejas.ai.modelmanager.domain.runtime.RuntimeLifecycleCoordinator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppForegroundStateTrackerTest {

    private class FakeLifecycleCoordinator : RuntimeLifecycleCoordinator {
        private val _foreground = MutableStateFlow(true)
        override val isForegroundSafeForModelLoad: StateFlow<Boolean> = _foreground.asStateFlow()
        val events = mutableListOf<Boolean>()

        override fun onForegroundStateChanged(isForeground: Boolean) {
            events.add(isForeground)
            _foreground.value = isForeground
        }
    }

    @Test
    fun normalStartAndStop_emitsExactlyOneForegroundAndBackground() {
        val coordinator = FakeLifecycleCoordinator()
        val tracker = AppForegroundStateTracker(coordinator)

        tracker.onActivityStarted()
        assertEquals(1, tracker.startedActivityCount)
        assertTrue(tracker.isForeground)
        assertEquals(listOf(true), coordinator.events)

        tracker.onActivityStopped(isChangingConfigurations = false)
        assertEquals(0, tracker.startedActivityCount)
        assertFalse(tracker.isForeground)
        assertEquals(listOf(true, false), coordinator.events)
    }

    @Test
    fun rotation_decrementsCounterWithoutFalseBackgroundOrDuplicateForeground() {
        val coordinator = FakeLifecycleCoordinator()
        val tracker = AppForegroundStateTracker(coordinator)

        tracker.onActivityStarted()
        assertEquals(1, tracker.startedActivityCount)
        assertEquals(listOf(true), coordinator.events)

        // Old activity stops for configuration change: counter decrements to 0, logical state stays foreground
        tracker.onActivityStopped(isChangingConfigurations = true)
        assertEquals(0, tracker.startedActivityCount)
        assertTrue(tracker.isForeground)
        assertEquals(listOf(true), coordinator.events)

        // New activity starts: counter returns to 1 (no leak), no duplicate foreground notification
        tracker.onActivityStarted()
        assertEquals(1, tracker.startedActivityCount)
        assertTrue(tracker.isForeground)
        assertEquals(listOf(true), coordinator.events)
    }

    @Test
    fun rotationFollowedByActualBackground_andReturnToForeground_worksCleanly() {
        val coordinator = FakeLifecycleCoordinator()
        val tracker = AppForegroundStateTracker(coordinator)

        tracker.onActivityStarted()
        // Simulate rotation
        tracker.onActivityStopped(isChangingConfigurations = true)
        tracker.onActivityStarted()
        // Now simulate actual backgrounding (proves app is NOT permanently stuck foreground)
        tracker.onActivityStopped(isChangingConfigurations = false)
        assertEquals(0, tracker.startedActivityCount)
        assertFalse(tracker.isForeground)
        assertFalse(coordinator.isForegroundSafeForModelLoad.value)
        assertEquals(listOf(true, false), coordinator.events)

        // Return from background
        tracker.onActivityStarted()
        assertEquals(1, tracker.startedActivityCount)
        assertTrue(tracker.isForeground)
        assertTrue(coordinator.isForegroundSafeForModelLoad.value)
        assertEquals(listOf(true, false, true), coordinator.events)
    }

    @Test
    fun multipleActivities_onlyTransitionsOnZeroToOneAndOneToZero() {
        val coordinator = FakeLifecycleCoordinator()
        val tracker = AppForegroundStateTracker(coordinator)

        tracker.onActivityStarted() // 0 -> 1
        tracker.onActivityStarted() // 1 -> 2
        assertEquals(2, tracker.startedActivityCount)
        assertEquals(listOf(true), coordinator.events)

        tracker.onActivityStopped(isChangingConfigurations = false) // 2 -> 1
        assertEquals(1, tracker.startedActivityCount)
        assertTrue(tracker.isForeground)
        assertEquals(listOf(true), coordinator.events)

        tracker.onActivityStopped(isChangingConfigurations = false) // 1 -> 0
        assertEquals(0, tracker.startedActivityCount)
        assertFalse(tracker.isForeground)
        assertEquals(listOf(true, false), coordinator.events)
    }

    @Test
    fun repeatedCallbacksAndUnderflowProtection_neverGoNegativeOrDuplicate() {
        val coordinator = FakeLifecycleCoordinator()
        val tracker = AppForegroundStateTracker(coordinator)

        // Stop before any start
        tracker.onActivityStopped(isChangingConfigurations = false)
        assertEquals(0, tracker.startedActivityCount)
        assertFalse(tracker.isForeground)
        assertEquals(listOf(false), coordinator.events)

        // Extra stop does not go negative or emit duplicate false
        tracker.onActivityStopped(isChangingConfigurations = false)
        tracker.onActivityStopped(isChangingConfigurations = true)
        assertEquals(0, tracker.startedActivityCount)
        assertEquals(listOf(false), coordinator.events)

        // Start then repeated start emits true only once
        tracker.onActivityStarted()
        tracker.onActivityStarted()
        assertEquals(2, tracker.startedActivityCount)
        assertEquals(listOf(false, true), coordinator.events)
    }
}
