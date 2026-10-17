package com.baroness.app.receiver

import android.app.NotificationManager
import android.app.NotificationChannel
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import com.baroness.app.clock.BaronessClockManager
import com.baroness.app.clock.ClockSoundPlayer
import com.baroness.app.data.local.database.AppDatabase
import com.baroness.app.data.models.NotificationData
import com.baroness.app.repository.SettingsRepository
import com.baroness.app.utils.NotificationCategory
import com.baroness.app.utils.NotificationDispatcher
import com.baroness.app.voice.VoiceCenter
import com.baroness.app.voice.VoiceConfig
import com.baroness.app.voice.VoiceContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val EXTRA_CLOCK_ID = "extra_clock_id"
        const val EXTRA_CLOCK_TYPE = "extra_clock_type"
        const val EXTRA_CLOCK_LABEL = "extra_clock_label"
        const val CHANNEL_ID = "baroness_clock_channel"
        const val ACTION_DISMISS = "com.baroness.app.ACTION_DISMISS_ALARM"
        const val ACTION_SNOOZE = "com.baroness.app.ACTION_SNOOZE_ALARM"
    }

    override fun onReceive(context: Context, intent: Intent) {
        Log.i("AlarmReceiver", "Received alarm/timer broadcast intent: ${intent.action}")

        val notificationId = intent.getIntExtra("notification_id", -1)
        val clockId = intent.getLongExtra(EXTRA_CLOCK_ID, -1)
        val type = intent.getStringExtra(EXTRA_CLOCK_TYPE) ?: "ALARM"
        val label = intent.getStringExtra(EXTRA_CLOCK_LABEL) ?: "Friday Alert"

        if (intent.action == ACTION_DISMISS) {
            if (notificationId != -1) {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.cancel(notificationId)
            }
            ClockSoundPlayer.stopSound()
            return
        }

        if (intent.action == ACTION_SNOOZE) {
            if (notificationId != -1) {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.cancel(notificationId)
            }
            ClockSoundPlayer.stopSound()
            val clockManager = BaronessClockManager(context)
            clockManager.snooze(clockId, type, label, 5)
            Log.i("AlarmReceiver", "Snoozed $type (ID=$clockId) for 5 minutes")
            return
        }

        Log.i("AlarmReceiver", "Alarm Fired! ID=$clockId, Type=$type, Label=$label")

        if (clockId != -1L) {
            CoroutineScope(Dispatchers.IO).launch {
                AppDatabase.getInstance(context).clockDao().deactivateClockItem(clockId)
            }
        }

        triggerAlarmNotification(context, type, label)
    }

    private fun triggerAlarmNotification(context: Context, type: String, label: String) {
        val settingsRepo = SettingsRepository(context)
        val voiceAnnounce = settingsRepo.getInitialClockVoiceAnnounce()
        val vibrationPatternName = settingsRepo.getInitialAlarmVibrationPattern()
        val soundUri = RingtoneManager.getDefaultUri(
            if (type == "ALARM") RingtoneManager.TYPE_ALARM else RingtoneManager.TYPE_NOTIFICATION
        ) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val soundOption = if (type == "ALARM") {
            settingsRepo.getInitialAlarmSoundOption()
        } else {
            settingsRepo.getInitialTimerChimeOption()
        }
        val title = when (type) {
            "TIMER" -> "Timer Finished!"
            "REMINDER" -> "Reminder!"
            else -> "Alarm Ringing!"
        }
        val body = label.ifEmpty { if (type == "REMINDER") "Friday reminder" else "Friday alert" }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val alarmChannel = NotificationChannel(
                CHANNEL_ID,
                "Alarms & Timers",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Friday Alarms and Timers"
                setSound(
                    soundUri,
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .build()
                )
                enableVibration(true)
            }
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(alarmChannel)
        }

        // Play Sound and Vibration using ClockSoundPlayer
        // For ALARMS: play for 60 seconds (1 minute continuous ring/loop)
        // For TIMERS: play single chime/tone
        val durationMs = if (type == "ALARM") 60000L else 1500L
        ClockSoundPlayer.playSound(context, soundOption, isAlarm = (type == "ALARM"), loopDurationMs = durationMs)
        ClockSoundPlayer.playVibration(context, vibrationPatternName)

        // Voice Readout using Friday's AI Voice if enabled for Timer/Reminder - 2 second delay so voice doesn't rush after chime
        if ((type == "TIMER" || type == "REMINDER") && voiceAnnounce) {
            CoroutineScope(Dispatchers.Main).launch {
                kotlinx.coroutines.delay(2000)
                speakVoiceAnnouncement(context, label)
            }
        }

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
    }

    private fun speakVoiceAnnouncement(context: Context, label: String) {
        val settingsRepo = SettingsRepository(context)
        val voiceConfig = VoiceConfig(
            voiceId = settingsRepo.getInitialVoiceId(),
            speed = settingsRepo.getInitialVoiceSpeed(),
            pitch = settingsRepo.getInitialVoicePitch(),
            directorNote = settingsRepo.getInitialDirectorNote()
        )
        val voiceCenter = VoiceCenter(context.applicationContext)
        val announcementText = "Yoo mate, your $label timer is finished!"
        Log.i("AlarmReceiver", "Friday speaking timer announcement with AI voice (${voiceConfig.provider}/${voiceConfig.voice.id}): $announcementText")
        voiceCenter.speak(announcementText, VoiceContext(voiceConfig))
    }
}
