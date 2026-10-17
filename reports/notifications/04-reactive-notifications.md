# Reactive Notification System — Implementation

## Status Bar Silhouette Icon

Created `app/src/main/res/drawable/ic_notification_logo.xml` and switched `NotificationManager` to `R.drawable.ic_notification_logo`. The transparent vector draws a white circular frame with a stylized face/head silhouette and facial details; it is monochrome and contains no bell or full-color artwork.

## NotificationActionReceiver

Registered `.receiver.NotificationActionReceiver` as a non-exported receiver in the app manifest. It handles `ACTION_MARK_READ`, `ACTION_REPLY`, `ACTION_STOP`, and `ACTION_SNOOZE` asynchronously using `goAsync()` and an IO coroutine.

- **Mark chat read:** loads the referenced Room message, updates its existing `readAt` field, and calls `ChatRepository.markMessagesAsRead()` for the conversation.
- **Reply:** extracts `key_text_reply` with `RemoteInput.getResultsFromIntent()`, finds the referenced message in Room to identify its conversation, calls `ChatRepository.sendMessage()`, and cancels the notification.
- **Alarm Stop/Snooze:** forwards action and extras to the existing `AlarmReceiver.ACTION_DISMISS` and `ACTION_SNOOZE` handling.
- **Wishlist Mark as Seen:** cancels the notification and records the seen notification identifier in local preferences. Wishlist Room records have no read/seen field, and database schema changes were explicitly excluded; therefore this action does not mutate the wishlist row.

The receiver uses a unique notification ID passed as an extra to cancel the correct notification. Inline reply PendingIntents are mutable so Android can attach `RemoteInput` results; other action PendingIntents remain immutable.

## Chat MessagingStyle and Reply

`NotificationData` now carries optional `messageId`, populated from FCM `message_id` and the Wishlist realtime item's `clientUuid`. Chat notifications (feature type `messages`, `message`, or `chat`) use `NotificationCompat.MessagingStyle` with a sender `Person` named from the notification title. They include inline Reply and Mark Read actions when a message ID is available. Sender avatars are loaded asynchronously with Coil and applied as the notification large icon when available.

The FCM `notify-trigger` function now sends a high-priority data-only message containing title, body, route, feature type, avatar URL, and message ID. This ensures background messages reach `FCMService` and are constructed by the app as MessagingStyle notifications instead of being auto-rendered by Android without app actions.

```kotlin
val sender = Person.Builder()
    .setName(data.title)
    .build()
builder.setStyle(
    NotificationCompat.MessagingStyle(sender)
        .addMessage(data.body, data.timestamp, sender)
)

val remoteInput = RemoteInput.Builder(NotificationActionReceiver.EXTRA_REPLY_TEXT)
    .setLabel("Reply...")
    .build()
val replyAction = NotificationCompat.Action.Builder(
    R.drawable.ic_reply,
    "Reply",
    broadcastPendingIntent(replyIntent, notificationId xor 0x5231, mutable = true)
)
    .addRemoteInput(remoteInput)
    .setAllowGeneratedReplies(true)
    .build()
```

## Wishlist Mark as Seen

Wishlist notifications add **Mark as Seen** when `messageId` is available. The action is sent to `NotificationActionReceiver.ACTION_MARK_READ` with the `wishlist` feature type; the receiver stores the seen ID locally and dismisses that notification. There is no wishlist read-state column in the existing Room model, and no database schema was changed.

Alarm notifications retain their Stop and Snooze actions, now routed through `NotificationActionReceiver` and forwarded to `AlarmReceiver`.

## Build

`.\gradlew.bat :app:assembleDebug` succeeded (`BUILD SUCCESSFUL`).
