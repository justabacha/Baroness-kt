# Centralized Notification Dispatcher — Implementation

## Summary

Added process foreground tracking and a central notification dispatcher. Notifications are filtered by master and category preferences, then routed to an in-app banner while foregrounded or a system notification while backgrounded. Alarms always dispatch a system notification and also emit an in-app banner when the app is foregrounded.

The existing in-app banner preference remains an additional UI-level gate in `NotificationViewModel`. The new category settings do not replace it.

## App Lifecycle Tracker

`MainApplication.onCreate()` calls `AppLifecycleTracker.init()`.

```kotlin
package com.baroness.app.utils

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AppLifecycleTracker {
    private val _isInForeground = MutableStateFlow(false)
    val isInForeground: StateFlow<Boolean> = _isInForeground.asStateFlow()

    fun init() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                _isInForeground.value = true
            }

            override fun onStop(owner: LifecycleOwner) {
                _isInForeground.value = false
            }
        })
    }
}
```

## Notification Dispatcher

```kotlin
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
```

## SettingsRepository Additions

All five settings default to `true` and use the repository's existing `Flow<Boolean>` / suspend-save pattern:

```kotlin
private const val KEY_MASTER_NOTIFICATIONS_ENABLED = "master_notifications_enabled"
private const val KEY_CHAT_NOTIFICATIONS_ENABLED = "chat_notifications_enabled"
private const val KEY_WISHLIST_NOTIFICATIONS_ENABLED = "wishlist_notifications_enabled"
private const val KEY_ALARMS_NOTIFICATIONS_ENABLED = "alarms_notifications_enabled"
private const val KEY_GENERAL_NOTIFICATIONS_ENABLED = "general_notifications_enabled"

fun getMasterNotificationsEnabledFlow(): Flow<Boolean> =
    storageManager.getBooleanFlow(KEY_MASTER_NOTIFICATIONS_ENABLED).map { it ?: true }
suspend fun saveMasterNotificationsEnabled(enabled: Boolean) =
    storageManager.saveBoolean(KEY_MASTER_NOTIFICATIONS_ENABLED, enabled)

fun getChatNotificationsEnabledFlow(): Flow<Boolean> =
    storageManager.getBooleanFlow(KEY_CHAT_NOTIFICATIONS_ENABLED).map { it ?: true }
suspend fun saveChatNotificationsEnabled(enabled: Boolean) =
    storageManager.saveBoolean(KEY_CHAT_NOTIFICATIONS_ENABLED, enabled)

fun getWishlistNotificationsEnabledFlow(): Flow<Boolean> =
    storageManager.getBooleanFlow(KEY_WISHLIST_NOTIFICATIONS_ENABLED).map { it ?: true }
suspend fun saveWishlistNotificationsEnabled(enabled: Boolean) =
    storageManager.saveBoolean(KEY_WISHLIST_NOTIFICATIONS_ENABLED, enabled)

fun getAlarmsNotificationsEnabledFlow(): Flow<Boolean> =
    storageManager.getBooleanFlow(KEY_ALARMS_NOTIFICATIONS_ENABLED).map { it ?: true }
suspend fun saveAlarmsNotificationsEnabled(enabled: Boolean) =
    storageManager.saveBoolean(KEY_ALARMS_NOTIFICATIONS_ENABLED, enabled)

fun getGeneralNotificationsEnabledFlow(): Flow<Boolean> =
    storageManager.getBooleanFlow(KEY_GENERAL_NOTIFICATIONS_ENABLED).map { it ?: true }
suspend fun saveGeneralNotificationsEnabled(enabled: Boolean) =
    storageManager.saveBoolean(KEY_GENERAL_NOTIFICATIONS_ENABLED, enabled)
```

## NotificationViewModel Refactor

The ViewModel collects dispatcher banner events for its lifetime, applies the existing in-app banner preference, and queues accepted events for the existing five-second display/dismiss cycle:

```kotlin
init {
    viewModelScope.launch {
        NotificationDispatcher.inAppBannerFlow.collect { data ->
            if (repository.getInAppBannersEnabledFlow().first()) {
                queue.add(data)
                viewModelScope.launch { processQueue() }
            }
        }
    }
}
```

The former `showInAppNotification(data)` entry point remains deprecated for compatibility with `NotificationCenter`; new notification emitters use `NotificationDispatcher`.

## Emitter Refactors

### WishlistRepository

**Before:**

```kotlin
notificationViewModel?.showInAppNotification(
    NotificationData(
        title = "$senderName added a new wish",
        body = text,
        avatarUrl = senderAvatar,
        featureType = "wishlist",
        route = "Wishlist"
    )
)
```

**After:**

```kotlin
scope.launch(Dispatchers.IO) {
    NotificationDispatcher.dispatch(
        context = appContext,
        data = NotificationData(
            title = "$senderName added a new wish",
            body = text,
            avatarUrl = senderAvatar,
            featureType = "wishlist",
            route = "Wishlist"
        ),
        category = NotificationCategory.WISHLIST
    )
}
```

The injected ViewModel reference was removed. The existing `MainActivity` setter call was left untouched because that file is outside the authorized edit scope; a deprecated no-op setter remains temporarily for source compatibility.

### FCMService

**Before:**

```kotlin
notificationManager.showSystemNotification(notificationData)
```

**After:**

```kotlin
val category = when (data["feature_type"]?.lowercase()) {
    "messages", "message", "chat", "friday" -> NotificationCategory.CHAT
    "wishlist" -> NotificationCategory.WISHLIST
    else -> NotificationCategory.GENERAL
}
scope.launch {
    NotificationDispatcher.dispatch(
        context = applicationContext,
        data = notificationData,
        category = category
    )
}
```

### AlarmReceiver

**Before:** `AlarmReceiver` built and posted a system notification directly with `notificationManager.notify(...)`, then called `NotificationCenter.show(...)` for an in-app banner.

**After:**

```kotlin
val pendingResult = goAsync()
CoroutineScope(Dispatchers.IO).launch {
    try {
        NotificationDispatcher.dispatch(
            context = context,
            data = NotificationData(
                title = title,
                body = body,
                featureType = "clock"
            ),
            category = NotificationCategory.ALARMS,
            isAlarm = true
        )
    } catch (e: Exception) {
        Log.e("AlarmReceiver", "Failed to dispatch alarm notification", e)
    } finally {
        pendingResult.finish()
    }
}
```

Sound, vibration, and the optional delayed timer TTS announcement still run before dispatcher submission. Alarm dispatcher behavior is system notification always, plus a banner when foregrounded.

## Notification Settings UI Fix

The five category/master controls now call a top-level composable with explicit `title`, `subtitle`, and Boolean callback parameters. For example:

```kotlin
NotificationToggleRow(
    title = "Master Notifications",
    subtitle = "Enable or disable all alerts",
    checked = masterNotificationsEnabled,
    onCheckedChange = { isEnabled ->
        settingsScope.launch {
            notificationSettings.saveMasterNotificationsEnabled(isEnabled)
        }
    }
)
```

`NotificationToggleRow` is declared at file scope, after `NotificationSettingsPage`; it is not a local function:

```kotlin
@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val accentColor = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = accentColor,
                uncheckedBorderColor = Color.White.copy(alpha = 0.3f)
            )
        )
    }
}
```

This extraction fixes the nested `private` function error; explicit `isEnabled` callback parameters eliminate the unresolved `it` references.

## Scope Confirmation

Implementation changes are limited to the requested application sources: `MainApplication`, `SettingsRepository`, `NotificationViewModel`, `NotificationSettingsPage`, `WishlistRepository`, `FCMService`, `AlarmReceiver`, plus the two new utility files `AppLifecycleTracker` and `NotificationDispatcher`. This report is the requested documentation deliverable. No chat/wishlist UI, `NotificationManager`, `InAppNotification`, `TopWarningBanner`, Toast, media service, quote, or other out-of-scope source was modified. `MainActivity` was not modified.

## Build Results

| Stage | Result |
|---|---|
| 1 — Lifecycle tracker | `:app:assembleDebug` succeeded. Initial invocation could not start because the configured `JAVA_HOME` path was invalid; rerun succeeded using the installed JDK at `C:\Users\user\.jdks\jbr-17.0.14`. |
| 2 — Notification preferences | `:app:assembleDebug` succeeded. |
| 3 — Dispatcher and ViewModel | `:app:assembleDebug` succeeded; the compiler reported deprecation warnings for the not-yet-refactored old call sites. |
| 4 — Wishlist, FCM, and alarm emitters | `:app:assembleDebug` succeeded. |
| 5 — Settings UI | Initial build failed because the helper was nested with a `private` modifier and callbacks used unresolved implicit `it`. After moving the helper to top-level and making lambda parameters explicit, `:app:assembleDebug` succeeded. |

## Manual Verification Checklist

- [ ] Force-stop the app. Open Settings → Notifications. Verify all five new toggles appear.
- [ ] Turn off Master Notifications. Trigger a wishlist update from the other phone while this app is backgrounded. Verify no system notification appears.
- [ ] Turn off Wishlist Notifications while keeping Master on. Trigger a wishlist update. Verify no notification appears.
- [ ] Turn both toggles back on. Have the other phone add a wish while the app is foregrounded. Verify an in-app banner appears.
- [ ] Put the app in the background. Have the other phone add a wish. Verify a system notification appears.
- [ ] Trigger an alarm while the app is foregrounded. Verify a system notification and an in-app banner both appear.

## Debug Test Tools

Added debug-only notification controls at the bottom of `NotificationSettingsPage`. The block is guarded by `BuildConfig.DEBUG`, so the buttons are not included in release builds. The immediate test uses the `GENERAL` category and respects both Master Notifications and System & General settings. The delayed test waits five seconds before dispatching so the app can be backgrounded.

Exact added block:

```kotlin
if (BuildConfig.DEBUG) {
    Spacer(modifier = Modifier.height(24.dp))
    Text(
        text = "DEBUG TOOLS",
        color = Color.White.copy(alpha = 0.5f),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(modifier = Modifier.height(8.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            modifier = Modifier.weight(1f),
            onClick = {
                settingsScope.launch {
                    NotificationDispatcher.dispatch(
                        context = context,
                        data = NotificationData(
                            title = "Test Alert",
                            body = "This is a foreground test",
                            featureType = "general"
                        ),
                        category = NotificationCategory.GENERAL
                    )
                }
            }
        ) {
            Text("Test Now", fontSize = 12.sp)
        }

        Button(
            modifier = Modifier.weight(1f),
            onClick = {
                Toast.makeText(context, "Backgrounding in 5s...", Toast.LENGTH_SHORT).show()
                settingsScope.launch {
                    delay(5000)
                    NotificationDispatcher.dispatch(
                        context = context,
                        data = NotificationData(
                            title = "Test Alert",
                            body = "This is a background test",
                            featureType = "general"
                        ),
                        category = NotificationCategory.GENERAL
                    )
                }
            }
        ) {
            Text("Test in 5s", fontSize = 12.sp)
        }
    }
}
```

Debug build result: `:app:assembleDebug` succeeded.

### Manual Test Procedure

1. Toggle Master Notifications off, then tap **Test Now**. Verify no banner appears.
2. Toggle Master Notifications on and System & General off, then tap **Test Now**. Verify no banner appears.
3. Toggle System & General on, then tap **Test Now**. Verify a banner appears.
4. Tap **Test in 5s**, press Home immediately, and wait five seconds. Verify a system notification appears in the status bar.
