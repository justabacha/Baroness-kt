# Notification System — Nested Grouping and Fixed IDs

## Fixed Notification IDs

Notifications now use stable IDs instead of per-event timestamps:

```kotlin
private const val ID_CHAT_SUMMARY = 1000
private const val ID_CHAT_PHESTY = 1001
private const val ID_CHAT_FRIDAY = 1002
private const val ID_WISHLIST = 2000
private const val ID_ALARM = 3000
private const val ID_GENERAL = 4000
```

The ID selection routes wishlist and alarm notifications to their single persistent pills, and uses separate stable chat child IDs:

```kotlin
val isFriday = data.route?.contains("friday", ignoreCase = true) == true ||
    featureType == "friday" || data.title.contains("friday", ignoreCase = true)
val notificationId = when {
    isWishlist -> ID_WISHLIST
    isAlarm -> ID_ALARM
    isChat && isFriday -> ID_CHAT_FRIDAY
    isChat -> ID_CHAT_PHESTY
    else -> ID_GENERAL
}
```

## Chat Threads and Summary

Both chat children use `group_chat`; fixed IDs let each sender's child update independently. Latest sender text is retained in a shared in-memory map because the dispatcher constructs a new `NotificationManager` for each dispatch:

```kotlin
private val activeChatThreads = mutableMapOf<String, String>()

// For each chat notification:
val senderName = if (isFriday) "Friday" else "Phesty"
activeChatThreads[senderName] = data.body
notificationManager.notify(notificationId, builder.build())
postChatSummary(channelId)
```

The stable summary ID `ID_CHAT_SUMMARY` posts an InboxStyle roof containing the latest message per sender:

```kotlin
val inboxStyle = NotificationCompat.InboxStyle()
activeChatThreads.forEach { (sender, body) ->
    inboxStyle.addLine("$sender: $body")
}
val summary = NotificationCompat.Builder(context, channelId)
    .setSmallIcon(R.drawable.icon)
    .setLargeIcon(appIcon)
    .setStyle(
        inboxStyle
            .setBigContentTitle("New Messages")
            .setSummaryText("Baroness App")
    )
    .setGroup("group_chat")
    .setGroupSummary(true)
    .setSilent(true)
    .setOnlyAlertOnce(true)
    .setAutoCancel(true)
    .build()
notificationManager.notify(ID_CHAT_SUMMARY, summary)
```

## Wishlist and Alarm Single-Pill Updates

Wishlist notifications use `ID_WISHLIST`, do not use a notification group, and replace the existing wishlist notification on every update. The manager retains the most recent five lines in memory and rebuilds the same notification with InboxStyle:

```kotlin
activeWishlistUpdates.add("${data.title}: ${data.body}")
while (activeWishlistUpdates.size > 5) {
    activeWishlistUpdates.removeAt(0)
}
// InboxStyle receives each current line and is posted using ID_WISHLIST.
```

All alarm/timer notifications use `ID_ALARM`, are ungrouped, and replace the same pill using `BigTextStyle`.

## Debug Tests

The delayed background row now tests the fixed-ID behavior with **Phesty Msg (5s)** (`featureType = "chat"`, route `chat`), **Friday Msg (5s)** (`featureType = "friday"`, route `friday`), and **Wishlist (5s)** (`featureType = "wishlist"`). Each test displays “Backgrounding in 5s...” before dispatch.

## Build

`:app:assembleDebug` succeeded (`BUILD SUCCESSFUL`).
