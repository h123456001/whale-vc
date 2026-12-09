/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.vinyl

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Opt-in permission bridge. This service intentionally never reads posted notifications. */
class VinylNotificationListener: NotificationListenerService() {
    override fun onNotificationPosted(sbn:StatusBarNotification?) = Unit
    override fun onNotificationRemoved(sbn:StatusBarNotification?) = Unit
}
