package com.miniondock.dock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockStateMachineTest {

    @Test
    fun pcOnWakesAndShowsScreensaver() {
        val machine = DockStateMachine()
        val result = machine.onEvent(DockEvent.Heartbeat(true), 1_000L)
        assertTrue(result.snapshot.pcOn)
        assertTrue(result.shouldWake)
        assertTrue(result.keepScreenOnFlag)
        assertTrue(result.snapshot.screensaverVisible)
        assertFalse(result.snapshot.dimmed)
    }

    @Test
    fun pcOffWithoutManualKeepOnSleepsWhenRooted() {
        val machine = DockStateMachine(rooted = true)
        machine.onEvent(DockEvent.Heartbeat(true), 1_000L)
        val result = machine.onEvent(DockEvent.Heartbeat(false), 2_000L)
        assertFalse(result.snapshot.pcOn)
        assertTrue(result.shouldSleep)
        assertFalse(result.keepScreenOnFlag)
    }

    @Test
    fun pcOffWithoutRootDimsBlackForPreUnlockTesting() {
        val machine = DockStateMachine(rooted = false)
        machine.onEvent(DockEvent.Heartbeat(true), 1_000L)
        val result = machine.onEvent(DockEvent.Heartbeat(false), 2_000L)
        assertTrue(result.shouldDimBlack)
        assertTrue(result.snapshot.dimmed)
        assertFalse(result.shouldSleep)
    }

    @Test
    fun manualPowerWithPcOffKeepsScreenOnUntilPressedAgain() {
        val machine = DockStateMachine(rooted = false)
        machine.onEvent(DockEvent.Heartbeat(true), 1_000L)
        machine.onEvent(DockEvent.Heartbeat(false), 2_000L)

        val on = machine.onEvent(DockEvent.ScreenTurnedOn, 3_000L)
        assertTrue(on.snapshot.manualKeepOn)
        assertTrue(on.keepScreenOnFlag)
        assertFalse(on.snapshot.dimmed)

        val off = machine.onEvent(DockEvent.ScreenTurnedOff, 4_000L)
        assertFalse(off.snapshot.manualKeepOn)
        assertFalse(off.keepScreenOnFlag)
    }

    @Test
    fun tapOpensGrokBotAndIdleReturnsToMinion() {
        val machine = DockStateMachine(idleTimeoutMs = 10_000L)
        machine.onEvent(DockEvent.Heartbeat(true), 0L)

        val tap = machine.onEvent(DockEvent.ScreenTapped, 100L)
        assertTrue(tap.launchGrokBot)
        assertTrue(tap.snapshot.grokBotSession)
        assertFalse(tap.snapshot.screensaverVisible)

        val stillOpen = machine.onEvent(DockEvent.IdleCheck, 5_000L)
        assertTrue(stillOpen.snapshot.grokBotSession)
        assertFalse(stillOpen.bringScreensaverFront)

        val idle = machine.onEvent(DockEvent.IdleCheck, 10_100L)
        assertTrue(idle.bringScreensaverFront)
        assertTrue(idle.snapshot.screensaverVisible)
        assertFalse(idle.snapshot.grokBotSession)
    }

    @Test
    fun activityResetsIdleTimer() {
        val machine = DockStateMachine(idleTimeoutMs = 10_000L)
        machine.onEvent(DockEvent.Heartbeat(true), 0L)
        machine.onEvent(DockEvent.ScreenTapped, 0L)
        machine.onEvent(DockEvent.UserActivity, 8_000L)
        val mid = machine.onEvent(DockEvent.IdleCheck, 12_000L)
        assertTrue(mid.snapshot.grokBotSession)
        val done = machine.onEvent(DockEvent.IdleCheck, 18_000L)
        assertTrue(done.snapshot.screensaverVisible)
    }
}
