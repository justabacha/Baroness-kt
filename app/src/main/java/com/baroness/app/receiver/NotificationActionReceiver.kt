package com.baroness.app.receiver

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.RemoteInput
import com.baroness.app.data.local.database.AppDatabase
import com.baroness.app.repository.ChatRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_MARK_READ = "com.baroness.app.ACTION_MARK_READ"
        const val ACTION_REPLY = "com.baroness.app.ACTION_REPLY"
        const val ACTION_STOP = "com.baroness.app.ACTION_STOP"
        const val ACTION_SNOOZE = "com.baroness.app.ACTION_SNOOZE"
        const val EXTRA_MESSAGE_ID = "extra_message_id"
        const val EXTRA_FEATURE_TYPE = "extra_feature_type"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_REPLY_TEXT = "key_text_reply"

        private const val TAG = "NotificationAction"
        private const val PREFS_NAME = "notification_actions"
        private const val KEY_SEEN_WISHLIST_IDS = "seen_wishlist_ids"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_MARK_READ -> markRead(appContext, intent)
                    ACTION_REPLY -> reply(appContext, intent)
                    ACTION_STOP -> forwardAlarmAction(appContext, intent, AlarmReceiver.ACTION_DISMISS)
                    ACTION_SNOOZE -> forwardAlarmAction(appContext, intent, AlarmReceiver.ACTION_SNOOZE)
                    else -> Log.w(TAG, "Ignoring unknown notification action: ${intent.action}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to handle notification action ${intent.action}", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun markRead(context: Context, intent: Intent) {
        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID)
        val featureType = intent.getStringExtra(EXTRA_FEATURE_TYPE)
        if (messageId.isNullOrBlank()) {
            Log.w(TAG, "Mark-read action did not include a message ID")
            return
        }

        if (featureType == "wishlist") {
            val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val seenIds = preferences.getStringSet(KEY_SEEN_WISHLIST_IDS, emptySet()).orEmpty().toMutableSet()
            seenIds.add(messageId)
            preferences.edit().putStringSet(KEY_SEEN_WISHLIST_IDS, seenIds).apply()
        } else {
            val messageDao = AppDatabase.getInstance(context).messageDao()
            val message = messageDao.getMessageById(messageId)
            if (message != null) {
                messageDao.updateMessage(message.copy(readAt = System.currentTimeMillis()))
                ChatRepository.getInstance(context).markMessagesAsRead(message.conversationId)
            } else {
                Log.w(TAG, "Cannot mark uncached message $messageId as read")
            }
        }

        cancelNotification(context, intent)
    }

    private suspend fun reply(context: Context, intent: Intent) {
        val replyText = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(EXTRA_REPLY_TEXT)
            ?.toString()
            ?.trim()
            .orEmpty()
        if (replyText.isEmpty()) {
            Log.w(TAG, "Ignoring empty notification reply")
            return
        }
        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID)
        if (messageId.isNullOrBlank()) {
            Log.w(TAG, "Reply action did not include a message ID")
            return
        }
        val message = AppDatabase.getInstance(context).messageDao().getMessageById(messageId)
        if (message == null) {
            Log.w(TAG, "Cannot reply to uncached message $messageId")
            return
        }

        ChatRepository.getInstance(context).sendMessage(message.conversationId, replyText)
        cancelNotification(context, intent)
    }

    private fun forwardAlarmAction(context: Context, intent: Intent, alarmAction: String) {
        context.sendBroadcast(
            Intent(context, AlarmReceiver::class.java).apply {
                action = alarmAction
                putExtras(intent)
            }
        )
    }

    private fun cancelNotification(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (notificationId != -1) {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .cancel(notificationId)
        }
    }
}
