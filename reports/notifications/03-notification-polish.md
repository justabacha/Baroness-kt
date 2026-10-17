# Notification Engine — Post-Testing Fixes and Polish

## 1. Reminder Diagnosis and Fix

Friday command actions already flow through `LocalCommandExecutor` to `ClockCommandHandler`, then `BaronessClockManager`. The clock handler previously registered only `set_timer` and `set_alarm`; a `set_reminder` intent therefore had no matching handler and did not schedule anything. `FridayChatViewModel` itself does not schedule reminders.

Added `set_reminder` to `ClockCommandHandler`. It reads the requested `minutes` (or legacy `length`) and optional `label`, then calls `BaronessClockManager.setReminder()`. That method persists a `REMINDER` clock item and schedules it through the same `AlarmManager.setExactAndAllowWhileIdle` path used by timers. `AlarmReceiver` now distinguishes `REMINDER` from `TIMER` and `ALARM`, plays the timer chime and vibration, retains the optional Friday voice announcement, and submits it as an `ALARMS` notification with `featureType = "clock"` through `NotificationDispatcher`. Snoozing a reminder preserves its type.

The separate chat context-menu `remindMe()` remains an existing placeholder; no feature repository or chat UI was changed.

## 2. System Notification Silhouette Icon

Added `app/src/main/res/drawable/ic_notification.xml`, a solid white bell silhouette on a transparent 24dp vector canvas. `NotificationManager` now uses `R.drawable.ic_notification` for status bar notifications instead of the full-color app launcher image.

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="#FFFFFFFF"
        android:pathData="M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.9,2 2,2zM18,16v-5c0,-3.07 -1.63,-5.64 -4.5,-6.32V4a1.5,1.5 0,0 0,-3 0v0.68C7.64,5.36 6,7.92 6,11v5l-2,2v1h16v-1z" />
</vector>
```

## 3. Alarm Notification Actions

`NotificationManager` routes `featureType = "clock"` to the existing high-importance `baroness_clock_channel` and adds actions to the alarm notification:

```kotlin
builder
    .setCategory(NotificationCompat.CATEGORY_ALARM)
    .addAction(0, "Stop", stopPendingIntent)
    .addAction(0, "Snooze 5m", snoozePendingIntent)
```

The Stop `PendingIntent` sends `AlarmReceiver.ACTION_DISMISS` with the notification ID; the receiver cancels the notification and stops the sound. Snooze sends `ACTION_SNOOZE`, clock type, and label to the receiver, which stops the current sound and calls `BaronessClockManager.snooze(..., 5)` to schedule a replacement in five minutes.

Before dispatch, `AlarmReceiver` creates the alarm/reminder channel with high importance, the selected alarm-versus-reminder ringtone, alarm usage sound attributes, and vibration. This preserves the existing channel sound behavior while allowing `NotificationManager` to post the notification and its actions.

## 4. In-App Banner Avatar and Padding

`InAppNotification` now checks `avatarUrl` for null or blank values. When absent, it renders `R.drawable.icon` in the avatar container instead of leaving an empty circle. Banner outer padding was tightened from `16.dp` to `12.dp` horizontal and `8.dp` vertical; internal row padding uses the same compact dimensions.

## 5. Settings UI Consolidation

The redundant notification controls card was removed. The category and master toggles now live in the existing notifications card, whose header is simply **NOTIFICATIONS**. The existing In-App Banner Overlays setting remains in that same card, separated from the category toggles by a divider. Card shape, background, border, and typography follow the AVIS card pattern; switch colors now match the Sound & Haptics toggles.

The four category switches remain checked according to their saved preferences, but become disabled and visually muted while Master Notifications is off:

```kotlin
NotificationToggleRow(
    title = "Chat & Friday",
    subtitle = "Messages and Friday notifications",
    checked = chatNotificationsEnabled,
    enabled = masterNotificationsEnabled,
    onCheckedChange = { isEnabled ->
        settingsScope.launch {
            notificationSettings.saveChatNotificationsEnabled(isEnabled)
        }
    }
)
```

The same `enabled = masterNotificationsEnabled` binding is used for Wishlist, Alarms & Reminders, and System & General.

## 6. Build

`.\gradlew.bat :app:assembleDebug` completed successfully (`BUILD SUCCESSFUL`).
