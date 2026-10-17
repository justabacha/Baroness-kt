# Notification System — Robust Grouping and Test Cleanup

## Group Summary Updates

Removed the active-notification lookup and the conditional summary-posting path. Child notification and summary updates are now posted together under a shared lock, and the summary uses a stable ID derived from the group key. Each new notification therefore replaces the group's summary rather than creating another summary or leaving a newly posted child without one.

Group selection remains `group_chat`, `group_wishlist`, or `group_alarms`. The child builder sets `.setGroup(groupKey)`. The summary uses `InboxStyle` with the latest notification line, an app-icon large icon, a group-specific expanded title, and the “Baroness App” summary text:

```kotlin
synchronized(GROUPING_LOCK) {
    notificationManager.notify(notificationId, builder.build())
    postSummaryNotification(groupKey, channelId, data)
}

private fun postSummaryNotification(
    groupKey: String,
    channelId: String,
    data: NotificationData
) {
    val appIcon = requireNotNull(ContextCompat.getDrawable(context, R.drawable.icon)) {
        "App icon drawable is missing"
    }.toBitmap()
    val summary = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.icon)
        .setLargeIcon(appIcon)
        .setStyle(
            NotificationCompat.InboxStyle()
                .addLine("${data.title}: ${data.body}")
                .setBigContentTitle(groupTitle(groupKey))
                .setSummaryText("Baroness App")
        )
        .setGroup(groupKey)
        .setGroupSummary(true)
        .setSilent(true)
        .setOnlyAlertOnce(true)
        .setAutoCancel(true)
        .build()
    notificationManager.notify(groupKey.hashCode(), summary)
}
```

Chat summaries display **New Messages**, wishlist summaries **New Wishlist Updates**, and alarm summaries **Alarm Updates**.

## Debug UI

The `BuildConfig.DEBUG` block is divided into an immediate foreground row and a delayed background row. Immediate buttons dispatch Chat 1 (“Phesty” / “Chat 1”) and Chat 2 (“Baroness” / “Chat 2”); delayed buttons dispatch those chats and Wishlist after displaying “Backgrounding in 5s...” and waiting five seconds. All dispatches retain the appropriate category so user settings continue to gate tests.

```kotlin
if (BuildConfig.DEBUG) {
    Spacer(modifier = Modifier.height(24.dp))
    Text(
        "DEBUG TOOLS",
        color = Color.White.copy(alpha = 0.5f),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold
    )
    Text(
        "Foreground (In-App Banner)",
        fontSize = 12.sp,
        modifier = Modifier.padding(top = 8.dp)
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            modifier = Modifier.weight(1f),
            onClick = {
                settingsScope.launch {
                    NotificationDispatcher.dispatch(
                        context,
                        NotificationData(
                            title = "Phesty",
                            body = "Chat 1",
                            featureType = "chat",
                            messageId = "m1"
                        ),
                        NotificationCategory.CHAT
                    )
                }
            }
        ) { Text("Chat 1", fontSize = 11.sp) }

        Button(
            modifier = Modifier.weight(1f),
            onClick = {
                settingsScope.launch {
                    NotificationDispatcher.dispatch(
                        context,
                        NotificationData(
                            title = "Baroness",
                            body = "Chat 2",
                            featureType = "chat",
                            messageId = "m2"
                        ),
                        NotificationCategory.CHAT
                    )
                }
            }
        ) { Text("Chat 2", fontSize = 11.sp) }
    }

    Text(
        "Background (5s Delay)",
        fontSize = 12.sp,
        modifier = Modifier.padding(top = 8.dp)
    )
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
                        context,
                        NotificationData(
                            title = "Phesty",
                            body = "Delayed Chat 1",
                            featureType = "chat",
                            messageId = "d1"
                        ),
                        NotificationCategory.CHAT
                    )
                }
            }
        ) { Text("Chat 1 (5s)", fontSize = 11.sp) }

        Button(
            modifier = Modifier.weight(1f),
            onClick = {
                Toast.makeText(context, "Backgrounding in 5s...", Toast.LENGTH_SHORT).show()
                settingsScope.launch {
                    delay(5000)
                    NotificationDispatcher.dispatch(
                        context,
                        NotificationData(
                            title = "Baroness",
                            body = "Delayed Chat 2",
                            featureType = "chat",
                            messageId = "d2"
                        ),
                        NotificationCategory.CHAT
                    )
                }
            }
        ) { Text("Chat 2 (5s)", fontSize = 11.sp) }

        Button(
            modifier = Modifier.weight(1f),
            onClick = {
                Toast.makeText(context, "Backgrounding in 5s...", Toast.LENGTH_SHORT).show()
                settingsScope.launch {
                    delay(5000)
                    NotificationDispatcher.dispatch(
                        context,
                        NotificationData(
                            title = "Phesty",
                            body = "Delayed Wishlist",
                            featureType = "wishlist",
                            messageId = "w1"
                        ),
                        NotificationCategory.WISHLIST
                    )
                }
            }
        ) { Text("Wishlist (5s)", fontSize = 11.sp) }
    }
}
```

## Manual Verification Checklist

- [ ] Fire **Chat 1 (5s)** and **Chat 2 (5s)** while backgrounded. Verify they group under one **New Messages** header and the header shows the latest line.
- [ ] Fire **Wishlist (5s)**. Verify it groups separately under its own **New Wishlist Updates** header.

## Build

`.\gradlew.bat :app:assembleDebug` succeeded (`BUILD SUCCESSFUL`).

## Thread-Based Grouping

Chat group identity now distinguishes Friday AI from human chat while wishlist and alarm groups remain separate:

```kotlin
val groupKey = when {
    isWishlist -> "group_wishlist"
    isAlarm -> "group_alarms"
    data.route?.contains("friday", ignoreCase = true) == true || featureType == "friday" ->
        "group_chat_friday"
    else -> "group_chat_human"
}
```

The group titles are distinct: `group_chat_human` uses **New Messages** and `group_chat_friday` uses **Friday AI**.

The delayed second chat debug button now simulates Friday directly:

```kotlin
Toast.makeText(context, "Backgrounding in 5s...", Toast.LENGTH_SHORT).show()
settingsScope.launch {
    delay(5000)
    NotificationDispatcher.dispatch(
        context = context,
        data = NotificationData(
            title = "Friday",
            body = "Delayed AI Message",
            featureType = "friday",
            route = "friday",
            messageId = "f1"
        ),
        category = NotificationCategory.CHAT
    )
}
```

Its button label is **Friday (5s)**. **Chat 1 (5s)** continues to simulate Phesty/HumanChat, and **Wishlist (5s)** remains available.

Build after the thread-grouping update: `:app:assembleDebug` succeeded (`BUILD SUCCESSFUL`).

### Manual Thread-Isolation Verification

1. Tap **Chat 1 (5s)** and background the app.
2. Tap **Friday (5s)** and background the app.
3. Verify two distinct stacks appear in the notification shade: **New Messages** containing Phesty and **Friday AI** containing Friday. Confirm they do not mix.
