# Notification System — Icon Restoration, Grouping, and Test Tools

## Icon Restoration

Restored `R.drawable.icon` as the notification small/status-bar icon and removed the placeholder `ic_notification_logo.xml`. All notification types now receive the app artwork as a large icon using the drawable bitmap conversion:

```kotlin
.setSmallIcon(R.drawable.icon)
.setLargeIcon(
    requireNotNull(ContextCompat.getDrawable(context, R.drawable.icon)) {
        "App icon drawable is missing"
    }.toBitmap()
)
```

For chat notifications with an avatar URL, Coil continues to load the sender image asynchronously and replaces the app icon as the large icon when loading succeeds. Wishlist, alarm, and avatar-less notifications retain the app icon fallback.

## Notification Grouping

Each notification receives the appropriate group key:

```kotlin
val groupKey = when {
    isWishlist -> "group_wishlist"
    isAlarm -> "group_alarms"
    else -> "group_chat"
}
```

The child builder calls `.setGroup(groupKey)`. Before posting the child, the notification manager checks active notifications for an existing member of the group. If none exists, it posts a silent summary using the same channel, the app icon, InboxStyle summary text, and `.setGroupSummary(true)`:

```kotlin
val groupAlreadyHasNotifications = hasActiveGroupNotification(groupKey)
notificationManager.notify(notificationId, builder.build())
if (!groupAlreadyHasNotifications) {
    postSummaryNotification(groupKey, channelId, groupTitle(groupKey))
}
```

## Debug Test Tools

Replaced the generic/delayed debug actions with three immediate `BuildConfig.DEBUG`-only buttons:

- **Test Chat** — Chat notification: “Phesty” / “Are you there?”
- **Test Chat (2)** — Chat notification: “Baroness” / “Yes I am here!”
- **Test Wishlist** — Wishlist notification: “Phesty” / “Added a new wish”

Each action dispatches through the existing `NotificationDispatcher` with its matching category and feature type, so the buttons exercise notification rendering, grouping, and foreground/background routing without bypassing user notification preferences. The debug controls are compiled only when `BuildConfig.DEBUG` is true.

## Build

`.\gradlew.bat :app:assembleDebug` succeeded (`BUILD SUCCESSFUL`).

## Restored Delayed Debug Tests

The `BuildConfig.DEBUG` section now has two rows: immediate tests labelled **Chat 1**, **Chat 2**, and **Wishlist**, plus delayed tests labelled **Chat 1 (5s)**, **Chat 2 (5s)**, and **Wishlist (5s)**. Each delayed button shows the “Backgrounding in 5s...” Toast, waits five seconds, and dispatches through the matching category. The updated block is:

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
                            title = "Phesty",
                            body = "Are you there?",
                            featureType = "chat",
                            messageId = "msg1"
                        ),
                        category = NotificationCategory.CHAT
                    )
                }
            }
        ) { Text("Chat 1", fontSize = 11.sp, maxLines = 1) }

        Button(
            modifier = Modifier.weight(1f),
            onClick = {
                settingsScope.launch {
                    NotificationDispatcher.dispatch(
                        context = context,
                        data = NotificationData(
                            title = "Baroness",
                            body = "Yes I am here!",
                            featureType = "chat",
                            messageId = "msg2"
                        ),
                        category = NotificationCategory.CHAT
                    )
                }
            }
        ) { Text("Chat 2", fontSize = 11.sp, maxLines = 1) }

        Button(
            modifier = Modifier.weight(1f),
            onClick = {
                settingsScope.launch {
                    NotificationDispatcher.dispatch(
                        context = context,
                        data = NotificationData(
                            title = "Phesty",
                            body = "Added a new wish",
                            featureType = "wishlist",
                            messageId = "wish1"
                        ),
                        category = NotificationCategory.WISHLIST
                    )
                }
            }
        ) { Text("Wishlist", fontSize = 11.sp, maxLines = 1) }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            modifier = Modifier.weight(1f),
            onClick = {
                Toast.makeText(context, "Backgrounding in 5s...", Toast.LENGTH_SHORT).show()
                settingsScope.launch {
                    delay(5000)
                    NotificationDispatcher.dispatch(
                        context = context,
                        data = NotificationData(
                            title = "Phesty",
                            body = "Delayed Chat 1",
                            featureType = "chat",
                            messageId = "msg_delayed_1"
                        ),
                        category = NotificationCategory.CHAT
                    )
                }
            }
        ) { Text("Chat 1 (5s)", fontSize = 11.sp, maxLines = 1) }

        Button(
            modifier = Modifier.weight(1f),
            onClick = {
                Toast.makeText(context, "Backgrounding in 5s...", Toast.LENGTH_SHORT).show()
                settingsScope.launch {
                    delay(5000)
                    NotificationDispatcher.dispatch(
                        context = context,
                        data = NotificationData(
                            title = "Baroness",
                            body = "Delayed Chat 2",
                            featureType = "chat",
                            messageId = "msg_delayed_2"
                        ),
                        category = NotificationCategory.CHAT
                    )
                }
            }
        ) { Text("Chat 2 (5s)", fontSize = 11.sp, maxLines = 1) }

        Button(
            modifier = Modifier.weight(1f),
            onClick = {
                Toast.makeText(context, "Backgrounding in 5s...", Toast.LENGTH_SHORT).show()
                settingsScope.launch {
                    delay(5000)
                    NotificationDispatcher.dispatch(
                        context = context,
                        data = NotificationData(
                            title = "Phesty",
                            body = "Delayed Wishlist",
                            featureType = "wishlist",
                            messageId = "wish_delayed_1"
                        ),
                        category = NotificationCategory.WISHLIST
                    )
                }
            }
        ) { Text("Wishlist (5s)", fontSize = 11.sp, maxLines = 1) }
    }
}
```

### Manual Test Procedure

1. Tap **Chat 1** while the app is open; verify an in-app banner appears.
2. Tap **Chat 1 (5s)** and press Home immediately; wait five seconds and verify a system notification appears in the status bar.
3. Repeat with **Chat 2 (5s)** to verify chat notifications group together.
4. Tap **Wishlist (5s)** and press Home immediately; after five seconds verify the wishlist system notification appears.

Build after restoring the delayed tests: `:app:assembleDebug` succeeded (`BUILD SUCCESSFUL`).
