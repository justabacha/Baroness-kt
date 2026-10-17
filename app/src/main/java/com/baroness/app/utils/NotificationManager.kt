package com.baroness.app.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.Person
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.baroness.app.MainActivity
import com.baroness.app.R
import com.baroness.app.data.models.NotificationData
import com.baroness.app.receiver.AlarmReceiver
import com.baroness.app.receiver.NotificationActionReceiver
import coil.imageLoader
import coil.request.ImageRequest

class NotificationManager(private val context: Context) {

    companion object {
        private const val TAG = "NotificationManager"
        private val GROUPING_LOCK = Any()
        private const val ID_CHAT_SUMMARY = 1000
        private const val ID_CHAT_PHESTY = 1001
        private const val ID_CHAT_FRIDAY = 1002
        private const val ID_WISHLIST = 2000
        private const val ID_ALARM = 3000
        private const val ID_GENERAL = 4000
        private val activeChatThreads = mutableMapOf<String, String>()
        private val activeWishlistUpdates = mutableListOf<String>()
        const val CHANNEL_WISHLIST = "wishlist_notifications"
        const val CHANNEL_MESSAGES = "messages_notifications"
        const val CHANNEL_GENERAL = "general_notifications"
        const val CHANNEL_ALARMS = "baroness_clock_channel"
    }

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channels = listOf(
                NotificationChannel(CHANNEL_WISHLIST, "Wishlist", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_GENERAL, "General", NotificationManager.IMPORTANCE_LOW)
            )
            notificationManager.createNotificationChannels(channels)
        }
    }

    fun showSystemNotification(data: NotificationData) {
        val featureType = data.featureType?.lowercase()
        val isChat = featureType == "messages" || featureType == "message" ||
            featureType == "chat" || featureType == "friday"
        val isWishlist = featureType == "wishlist"
        val channelId = when {
            isWishlist -> CHANNEL_WISHLIST
            isChat -> CHANNEL_MESSAGES
            featureType == "clock" -> CHANNEL_ALARMS
            else -> CHANNEL_GENERAL
        }
        val isAlarm = featureType == "clock"
        val isFriday = data.route?.contains("friday", ignoreCase = true) == true ||
            featureType == "friday" || data.title.contains("friday", ignoreCase = true)
        val notificationId = when {
            isWishlist -> ID_WISHLIST
            isAlarm -> ID_ALARM
            isChat && isFriday -> ID_CHAT_FRIDAY
            isChat -> ID_CHAT_PHESTY
            else -> ID_GENERAL
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("route", data.route)
        }

        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.icon)
            .setLargeIcon(
                requireNotNull(ContextCompat.getDrawable(context, R.drawable.icon)) {
                    "App icon drawable is missing"
                }.toBitmap()
            )
            .setContentTitle(data.title)
            .setContentText(data.body)
            .setPriority(if (isAlarm) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        if (isChat) {
            val sender = Person.Builder()
                .setName(data.title)
                .build()
            builder.setStyle(
                NotificationCompat.MessagingStyle(sender)
                    .addMessage(data.body, data.timestamp, sender)
            )
            builder.setGroup("group_chat")

            val messageId = data.messageId
            if (!messageId.isNullOrBlank()) {
                val replyIntent = actionIntent(
                    NotificationActionReceiver.ACTION_REPLY,
                    notificationId,
                    messageId,
                    featureType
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
                val markReadAction = NotificationCompat.Action.Builder(
                    R.drawable.ic_check,
                    "Mark Read",
                    broadcastPendingIntent(
                        actionIntent(
                            NotificationActionReceiver.ACTION_MARK_READ,
                            notificationId,
                            messageId,
                            featureType
                        ),
                        notificationId xor 0x4D52
                    )
                ).build()
                builder.addAction(replyAction)
                builder.addAction(markReadAction)
            }
        } else if (isWishlist) {
            synchronized(GROUPING_LOCK) {
                activeWishlistUpdates.add("${data.title}: ${data.body}")
                while (activeWishlistUpdates.size > 5) {
                    activeWishlistUpdates.removeAt(0)
                }
            }
            builder.setStyle(
                NotificationCompat.InboxStyle().also { style ->
                    synchronized(GROUPING_LOCK) {
                        activeWishlistUpdates.forEach(style::addLine)
                    }
                    style
                        .setBigContentTitle("Wishlist Updates")
                        .setSummaryText("Baroness App")
                }
            )
            val messageId = data.messageId
            if (!messageId.isNullOrBlank()) {
                val markSeenIntent = actionIntent(
                    NotificationActionReceiver.ACTION_MARK_READ,
                    notificationId,
                    messageId,
                    featureType
                )
                builder.addAction(
                    NotificationCompat.Action.Builder(
                        R.drawable.ic_check,
                        "Mark as Seen",
                        broadcastPendingIntent(markSeenIntent, notificationId xor 0x5753)
                    ).build()
                )
            }
        }

        if (isAlarm) {
            builder.setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("${data.title}: ${data.body}")
            )
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                val soundType = if (data.title.contains("Timer", ignoreCase = true) ||
                    data.title.contains("Reminder", ignoreCase = true)
                ) {
                    RingtoneManager.TYPE_NOTIFICATION
                } else {
                    RingtoneManager.TYPE_ALARM
                }
                builder.setSound(RingtoneManager.getDefaultUri(soundType))
            }

            val type = when {
                data.title.contains("reminder", ignoreCase = true) -> "REMINDER"
                data.title.contains("timer", ignoreCase = true) -> "TIMER"
                else -> "ALARM"
            }
            val stopIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_STOP
                putExtra("notification_id", notificationId)
            }
            val stopPendingIntent = broadcastPendingIntent(stopIntent, notificationId + 100000)
            val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_SNOOZE
                putExtra("notification_id", notificationId)
                putExtra(AlarmReceiver.EXTRA_CLOCK_ID, -1L)
                putExtra(AlarmReceiver.EXTRA_CLOCK_TYPE, type)
                putExtra(AlarmReceiver.EXTRA_CLOCK_LABEL, data.body)
            }
            val snoozePendingIntent = broadcastPendingIntent(snoozeIntent, notificationId + 200000)
            builder
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .addAction(0, "Stop", stopPendingIntent)
                .addAction(0, "Snooze 5m", snoozePendingIntent)
        }

        synchronized(GROUPING_LOCK) {
            if (isChat) {
                val senderName = if (isFriday) "Friday" else "Phesty"
                activeChatThreads[senderName] = data.body
                notificationManager.notify(notificationId, builder.build())
                postChatSummary(channelId)
            } else {
                notificationManager.notify(notificationId, builder.build())
            }
        }
        if (isChat && !data.avatarUrl.isNullOrBlank()) {
            val request = ImageRequest.Builder(context)
                .data(data.avatarUrl)
                .allowHardware(false)
                .target(
                    onSuccess = { drawable: Drawable ->
                        builder.setLargeIcon(drawable.toBitmap())
                        notificationManager.notify(notificationId, builder.build())
                    },
                    onError = {
                        Log.w(TAG, "Unable to load chat sender avatar for notification $notificationId")
                    }
                )
                .build()
            context.imageLoader.enqueue(request)
        }
    }

    private fun postChatSummary(channelId: String) {
        val appIcon = requireNotNull(ContextCompat.getDrawable(context, R.drawable.icon)) {
            "App icon drawable is missing"
        }.toBitmap()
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
    }

    private fun actionIntent(
        action: String,
        notificationId: Int,
        messageId: String,
        featureType: String?
    ): Intent = Intent(context, NotificationActionReceiver::class.java).apply {
        this.action = action
        putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        putExtra(NotificationActionReceiver.EXTRA_MESSAGE_ID, messageId)
        putExtra(NotificationActionReceiver.EXTRA_FEATURE_TYPE, featureType)
    }

    private fun broadcastPendingIntent(
        intent: Intent,
        requestCode: Int,
        mutable: Boolean = false
    ): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
        )
}
