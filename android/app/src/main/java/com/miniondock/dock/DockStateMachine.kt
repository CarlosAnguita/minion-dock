package com.miniondock.dock

/**
 * Pure Kotlin dock state machine. Android services feed events; unit tests
 * cover PC on/off, manual keep-on, tap to Grok Bot and idle return.
 */
data class DockSnapshot(
    val heartbeatAlive: Boolean = false,
    val usbConnected: Boolean = false,
    val manualKeepOn: Boolean = false,
    val screenInteractive: Boolean = true,
    val screensaverVisible: Boolean = true,
    val grokBotSession: Boolean = false,
    val dimmed: Boolean = false,
    val lastActivityMs: Long = 0L,
    val idleTimeoutMs: Long = 60_000L,
    val rooted: Boolean = false,
) {
    val pcOn: Boolean
        get() = heartbeatAlive

    val keepAwake: Boolean
        get() = pcOn || manualKeepOn
}

sealed class DockEvent {
    data class Heartbeat(val alive: Boolean) : DockEvent()
    data class Usb(val connected: Boolean) : DockEvent()
    data object ScreenTurnedOn : DockEvent()
    data object ScreenTurnedOff : DockEvent()
    data object ScreenTapped : DockEvent()
    data object UserActivity : DockEvent()
    data object IdleCheck : DockEvent()
    data object ReturnToMinion : DockEvent()
    data object ManualPower : DockEvent()
}

data class DockResult(
    val snapshot: DockSnapshot,
    val shouldWake: Boolean = false,
    val shouldSleep: Boolean = false,
    val shouldDimBlack: Boolean = false,
    val keepScreenOnFlag: Boolean = false,
    val launchGrokBot: Boolean = false,
    val bringScreensaverFront: Boolean = false,
)

class DockStateMachine(
    idleTimeoutMs: Long = 60_000L,
    rooted: Boolean = false,
) {
    var snapshot: DockSnapshot = DockSnapshot(
        idleTimeoutMs = idleTimeoutMs,
        rooted = rooted,
    )
        private set

    fun updateConfig(idleTimeoutMs: Long, rooted: Boolean) {
        snapshot = snapshot.copy(idleTimeoutMs = idleTimeoutMs, rooted = rooted)
    }

    fun onEvent(event: DockEvent, nowMs: Long): DockResult {
        var next = snapshot
        var shouldWake = false
        var shouldSleep = false
        var shouldDimBlack = false
        var launchGrokBot = false
        var bringScreensaverFront = false

        when (event) {
            is DockEvent.Heartbeat -> {
                val wasPcOn = next.pcOn
                next = next.copy(heartbeatAlive = event.alive)
                if (!wasPcOn && next.pcOn) {
                    shouldWake = true
                    next = next.copy(
                        screenInteractive = true,
                        dimmed = false,
                        screensaverVisible = true,
                        grokBotSession = false,
                    )
                } else if (wasPcOn && !next.pcOn && !next.manualKeepOn) {
                    if (next.rooted) {
                        shouldSleep = true
                        next = next.copy(screenInteractive = false, dimmed = false)
                    } else {
                        shouldDimBlack = true
                        next = next.copy(dimmed = true, grokBotSession = false, screensaverVisible = true)
                    }
                }
            }

            is DockEvent.Usb -> {
                val wasUsb = next.usbConnected
                next = next.copy(usbConnected = event.connected)
                if (wasUsb && !event.connected && !next.heartbeatAlive && !next.manualKeepOn) {
                    if (next.rooted) {
                        shouldSleep = true
                        next = next.copy(screenInteractive = false, dimmed = false)
                    } else {
                        shouldDimBlack = true
                        next = next.copy(dimmed = true)
                    }
                }
            }

            DockEvent.ScreenTurnedOn -> {
                next = next.copy(screenInteractive = true, dimmed = false)
                if (!next.pcOn) {
                    next = next.copy(manualKeepOn = true)
                }
            }

            DockEvent.ScreenTurnedOff -> {
                next = next.copy(
                    screenInteractive = false,
                    manualKeepOn = false,
                    grokBotSession = false,
                    screensaverVisible = true,
                    dimmed = false,
                )
            }

            DockEvent.ManualPower -> {
                if (!next.pcOn) {
                    next = if (next.manualKeepOn && !next.dimmed) {
                        val dim = !next.rooted
                        shouldSleep = next.rooted
                        shouldDimBlack = dim
                        next.copy(
                            manualKeepOn = false,
                            dimmed = dim,
                            screenInteractive = !next.rooted,
                            grokBotSession = false,
                            screensaverVisible = true,
                        )
                    } else {
                        shouldWake = true
                        next.copy(manualKeepOn = true, dimmed = false, screenInteractive = true)
                    }
                }
            }

            DockEvent.ScreenTapped -> {
                if (!next.dimmed && next.keepAwake && next.screensaverVisible) {
                    next = next.copy(
                        screensaverVisible = false,
                        grokBotSession = true,
                        lastActivityMs = nowMs,
                    )
                    launchGrokBot = true
                } else if (next.grokBotSession) {
                    next = next.copy(lastActivityMs = nowMs)
                }
            }

            DockEvent.UserActivity -> {
                if (next.grokBotSession) {
                    next = next.copy(lastActivityMs = nowMs)
                }
            }

            DockEvent.IdleCheck -> {
                if (next.grokBotSession && nowMs - next.lastActivityMs >= next.idleTimeoutMs) {
                    next = next.copy(grokBotSession = false, screensaverVisible = true)
                    bringScreensaverFront = true
                }
            }

            DockEvent.ReturnToMinion -> {
                next = next.copy(
                    grokBotSession = false,
                    screensaverVisible = true,
                    lastActivityMs = nowMs,
                )
                bringScreensaverFront = true
            }
        }

        snapshot = next
        return DockResult(
            snapshot = next,
            shouldWake = shouldWake,
            shouldSleep = shouldSleep,
            shouldDimBlack = shouldDimBlack || (next.dimmed && !next.keepAwake),
            keepScreenOnFlag = next.keepAwake,
            launchGrokBot = launchGrokBot,
            bringScreensaverFront = bringScreensaverFront,
        )
    }
}
