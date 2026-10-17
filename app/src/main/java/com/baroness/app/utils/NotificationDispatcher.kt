package com.baroness.app.utils

import android.content.Context
import com.baroness.app.data.models.NotificationData
import com.baroness.app.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first

enum class NotificationCategory {
    CHAT,
    WISHLIST,
    ALARMS,
    GENERAL
}

object NotificationDispatcher {
    private val _inAppBannerFlow = MutableSharedFlow<NotificationData>(extraBufferCapacity = 10)
    val inAppBannerFlow = _inAppBannerFlow.asSharedFlow()

    suspend fun dispatch(
        context: Context,
        data: NotificationData,
        category: NotificationCategory,
        isAlarm: Boolean = false
    ) {
        val settings = SettingsRepository(context.applicationContext)
        if (!settings.getMasterNotificationsEnabledFlow().first()) return

        val categoryEnabled = when (category) {
            NotificationCategory.CHAT -> settings.getChatNotificationsEnabledFlow().first()
            NotificationCategory.WISHLIST -> settings.getWishlistNotificationsEnabledFlow().first()
            NotificationCategory.ALARMS -> settings.getAlarmsNotificationsEnabledFlow().first()
            NotificationCategory.GENERAL -> settings.getGeneralNotificationsEnabledFlow().first()
        }
        if (!categoryEnabled) return

        if (isAlarm) {
            NotificationManager(context).showSystemNotification(data)
            if (AppLifecycleTracker.isInForeground.value) {
                _inAppBannerFlow.emit(data)
            }
        } else if (AppLifecycleTracker.isInForeground.value) {
            _inAppBannerFlow.emit(data)
        } else {
            NotificationManager(context).showSystemNotification(data)
        }
    }
}
