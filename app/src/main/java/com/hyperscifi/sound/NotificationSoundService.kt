package com.hyperscifi.sound

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotificationSoundService : NotificationListenerService() {

    private var lastNotifTime = 0L

    override fun onCreate() {
        super.onCreate()
        SoundManager.init(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.isOngoing) return
        if (sbn.packageName == packageName) return

        val now = System.currentTimeMillis()
        if (now - lastNotifTime > 350L) {
            lastNotifTime = now
            SoundManager.play(this, SoundEvent.NOTIF_POPUP)
            FuturisticAccessibilityService.addLog("NOTIF: ${sbn.packageName}")
        }
    }
}
