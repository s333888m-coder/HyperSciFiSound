package com.hyperscifi.sound

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo

class FuturisticAccessibilityService : AccessibilityService() {

    private var lastScrollSoundTime = 0L
    private var lastBackSoundTime = 0L
    private var lastShadeSoundTime = 0L
    private var lastDrawerSoundTime = 0L
    private var lastRecentsSoundTime = 0L
    private var backEdgeVisible = false

    companion object {
        private val logLock = Any()
        private val recentLogs = ArrayDeque<String>(25)

        fun addLog(msg: String) {
            synchronized(logLock) {
                if (recentLogs.size >= 25) recentLogs.removeFirst()
                recentLogs.addLast(msg)
            }
        }

        fun getLogsSnapshot(): List<String> {
            synchronized(logLock) {
                return recentLogs.toList()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        SoundManager.init(this)
        addLog("Service Connected (HyperOS Ready)")
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_DOWN) {
            triggerBackSound("KeyEvent BACK")
        }
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: ""
        val cls = event.className?.toString() ?: ""
        val now = System.currentTimeMillis()

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                if (now - lastScrollSoundTime > 55L) {
                    lastScrollSoundTime = now
                    SoundManager.play(this, SoundEvent.SCROLL)
                }
            }

            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                detectSwipeBackGesture()
            }

            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val combined = "$pkg | $cls".lowercase()
                addLog("WIN: $pkg / ${cls.substringAfterLast('.')}")

                if (pkg.contains("systemui")) {
                    if (now - lastShadeSoundTime > 380L) {
                        when {
                            combined.contains("controlcenter") ||
                                combined.contains("qs") ||
                                combined.contains("quicksettings") -> {
                                lastShadeSoundTime = now
                                SoundManager.play(this, SoundEvent.CONTROL_CENTER)
                            }
                            combined.contains("notification") ||
                                combined.contains("shade") ||
                                combined.contains("statusbar") -> {
                                lastShadeSoundTime = now
                                SoundManager.play(this, SoundEvent.NOTIF_SHADE)
                            }
                            combined.contains("recents") -> {
                                triggerRecentsSound(now)
                            }
                        }
                    }
                }

                if (combined.contains("recents") || combined.contains("overview")) {
                    triggerRecentsSound(now)
                }

                if ((pkg.contains("miui.home") || pkg.contains("launcher")) &&
                    (combined.contains("drawer") || combined.contains("allapps"))
                ) {
                    if (now - lastDrawerSoundTime > 400L) {
                        lastDrawerSoundTime = now
                        SoundManager.play(this, SoundEvent.APP_DRAWER)
                    }
                }
            }

            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                val desc = event.contentDescription?.toString()?.lowercase() ?: ""
                if (desc.contains("back") || desc.contains("वापस")) {
                    triggerBackSound("UI Back Click")
                } else if (desc.contains("all apps") || desc.contains("app drawer")) {
                    if (now - lastDrawerSoundTime > 400L) {
                        lastDrawerSoundTime = now
                        SoundManager.play(this, SoundEvent.APP_DRAWER)
                    }
                }
            }
        }
    }

    private fun detectSwipeBackGesture() {
        val activeWindows = windows ?: return
        val screenWidth = resources.displayMetrics.widthPixels
        var edgeIndicatorNow = false

        for (win in activeWindows) {
            val title = win.title?.toString()?.lowercase() ?: ""
            val rect = Rect()
            win.getBoundsInScreen(rect)

            val isNamedBack = title.contains("back") ||
                title.contains("gesture") ||
                title.contains("navstub")

            val isNarrowEdgeOverlay = rect.width() in 1..(screenWidth / 5) &&
                (rect.left <= 10 || rect.right >= screenWidth - 10) &&
                win.type == AccessibilityWindowInfo.TYPE_SYSTEM

            if (isNamedBack || isNarrowEdgeOverlay) {
                edgeIndicatorNow = true
                break
            }
        }

        if (edgeIndicatorNow && !backEdgeVisible) {
            triggerBackSound("Swipe Back Edge")
        }
        backEdgeVisible = edgeIndicatorNow
    }

    private fun triggerBackSound(source: String) {
        val now = System.currentTimeMillis()
        if (now - lastBackSoundTime > 260L) {
            lastBackSoundTime = now
            SoundManager.play(this, SoundEvent.BACK)
            addLog("SOUND BACK ($source)")
        }
    }

    private fun triggerRecentsSound(now: Long) {
        if (now - lastRecentsSoundTime > 400L) {
            lastRecentsSoundTime = now
            SoundManager.play(this, SoundEvent.RECENTS)
        }
    }

    override fun onInterrupt() {}
}
