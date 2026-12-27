package com.miniondock.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.miniondock.MinionDockApp
import com.miniondock.dock.DockEvent

class ReturnToMinionAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val app = application as? MinionDockApp ?: return
        val pkg = event.packageName?.toString() ?: return
        val grok = app.prefs.grokPackage
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (pkg == grok) {
                    app.stateMachine.onEvent(DockEvent.UserActivity, System.currentTimeMillis())
                    startService(Intent(this, DockMonitorService::class.java).setAction(DockMonitorService.ACTION_ACTIVITY))
                } else if (pkg == packageName) {
                    app.stateMachine.onEvent(DockEvent.ReturnToMinion, System.currentTimeMillis())
                }
            }
            AccessibilityEvent.TYPE_VIEW_CLICKED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED,
            AccessibilityEvent.TYPE_TOUCH_INTERACTION_START -> {
                if (pkg == grok) {
                    app.stateMachine.onEvent(DockEvent.UserActivity, System.currentTimeMillis())
                }
            }
        }
    }

    override fun onInterrupt() = Unit
}
