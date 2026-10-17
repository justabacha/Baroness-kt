package com.baroness.app.repository

import android.content.Context
import com.baroness.app.models.UserProfile
import com.baroness.app.utils.StorageManager
import com.baroness.app.voice.VoiceRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json

class SettingsRepository(context: Context) {
    private val storageManager = StorageManager(context.applicationContext)
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        private const val KEY_THEME = "selected_theme"
        private const val KEY_FONT = "selected_font"
        private const val KEY_WALLPAPER = "selected_wallpaper"
        private const val KEY_RECENT_EMOJIS = "recent_emojis"
        private const val KEY_USER_PROFILE = "userProfile"
        
        // Voice Settings
        private const val KEY_VOICE_ENABLED = "voice_enabled"
        private const val LEGACY_KEY_VOICE_PROVIDER = "voice_provider"
        private const val KEY_VOICE_ID = "voice_id"
        private const val KEY_VOICE_SPEED = "voice_speed"
        private const val KEY_VOICE_PITCH = "voice_pitch"
        private const val KEY_USE_PERSONA_VOICES = "use_persona_voices"
        private const val KEY_VOICE_DIRECTOR_NOTE = "voice_director_note"

        // Clock Settings
        private const val KEY_CLOCK_VOICE_ANNOUNCE = "clock_voice_announce"
        private const val KEY_ALARM_SOUND_OPTION = "alarm_sound_option"
        private const val KEY_TIMER_CHIME_OPTION = "timer_chime_option"
        private const val KEY_ALARM_VIBRATION_PATTERN = "alarm_vibration_pattern"

        // Notification Settings
        private const val KEY_IN_APP_BANNERS_ENABLED = "in_app_banners_enabled"
        private const val KEY_MASTER_NOTIFICATIONS_ENABLED = "master_notifications_enabled"
        private const val KEY_CHAT_NOTIFICATIONS_ENABLED = "chat_notifications_enabled"
        private const val KEY_WISHLIST_NOTIFICATIONS_ENABLED = "wishlist_notifications_enabled"
        private const val KEY_ALARMS_NOTIFICATIONS_ENABLED = "alarms_notifications_enabled"
        private const val KEY_GENERAL_NOTIFICATIONS_ENABLED = "general_notifications_enabled"

        private const val DEFAULT_EMOJIS = "❤️,👍,👎,😂,‼️,❓,🤌"

        private val VALID_WALLPAPER_IDS = setOf(
            "sunrise", "light_hours", "accent_bulb", "green_street",
            "sky_street", "beautiful_skies", "mountain_view", "phesty_point", "user_wallpaper"
        )

        private fun sanitizeWallpaper(rawId: String?): String {
            if (rawId == null) return "sunrise"
            return if (rawId in VALID_WALLPAPER_IDS) rawId else "sunrise"
        }

        private fun sanitizeTheme(rawId: String?): String {
            if (rawId == null) return "lavender"
            return if (com.baroness.app.models.SettingsOptions.themes.any { it.id == rawId }) rawId else "lavender"
        }
    }

    fun getInitialTheme(): String = runBlocking { sanitizeTheme(storageManager.getString(KEY_THEME)) }
    fun getThemeFlow(): Flow<String> = storageManager.getStringFlow(KEY_THEME).map { sanitizeTheme(it) }
    suspend fun saveTheme(id: String) = storageManager.saveString(KEY_THEME, sanitizeTheme(id))

    fun getInitialFont(): String = runBlocking { storageManager.getString(KEY_FONT) ?: "playfairdisplay_regular" }
    fun getFontFlow(): Flow<String> = storageManager.getStringFlow(KEY_FONT).map { it ?: "playfairdisplay_regular" }
    suspend fun saveFont(id: String) = storageManager.saveString(KEY_FONT, id)

    fun getInitialWallpaper(): String = runBlocking { sanitizeWallpaper(storageManager.getString(KEY_WALLPAPER)) }
    fun getWallpaperFlow(): Flow<String> = storageManager.getStringFlow(KEY_WALLPAPER).map { sanitizeWallpaper(it) }
    suspend fun saveWallpaper(id: String) = storageManager.saveString(KEY_WALLPAPER, sanitizeWallpaper(id))

    fun getRecentEmojisFlow(): Flow<String> = storageManager.getStringFlow(KEY_RECENT_EMOJIS).map { it ?: DEFAULT_EMOJIS }
    suspend fun saveRecentEmojis(emojis: String) = storageManager.saveString(KEY_RECENT_EMOJIS, emojis)

    fun getPersonaNameFlow(): Flow<String> = storageManager.getStringFlow(KEY_USER_PROFILE).map { profileJson ->
        profileJson?.let {
            try {
                json.decodeFromString<UserProfile>(it).displayName
            } catch (e: Exception) {
                "Phesty"
            }
        } ?: "Phesty"
    }

    // Voice Settings Accessors
    fun getInitialVoiceEnabled(): Boolean = runBlocking { storageManager.getBoolean(KEY_VOICE_ENABLED) ?: true }
    fun getVoiceEnabledFlow(): Flow<Boolean> = storageManager.getBooleanFlow(KEY_VOICE_ENABLED).map { it ?: true }
    suspend fun saveVoiceEnabled(enabled: Boolean) = storageManager.saveBoolean(KEY_VOICE_ENABLED, enabled)

    fun getInitialVoiceId(): String = runBlocking {
        val storedId = storageManager.getString(KEY_VOICE_ID)
        val voiceId = VoiceRegistry.sanitize(storedId)
        if (storedId != voiceId) storageManager.saveString(KEY_VOICE_ID, voiceId)
        storageManager.remove(LEGACY_KEY_VOICE_PROVIDER)
        voiceId
    }
    fun getVoiceIdFlow(): Flow<String> = storageManager.getStringFlow(KEY_VOICE_ID).map {
        VoiceRegistry.sanitize(it)
    }
    suspend fun saveVoiceId(id: String) {
        storageManager.saveString(KEY_VOICE_ID, VoiceRegistry.sanitize(id))
        storageManager.remove(LEGACY_KEY_VOICE_PROVIDER)
    }

    fun getInitialVoiceSpeed(): Float = runBlocking { storageManager.getFloat(KEY_VOICE_SPEED) ?: 1.0f }
    fun getVoiceSpeedFlow(): Flow<Float> = storageManager.getFloatFlow(KEY_VOICE_SPEED).map { it ?: 1.0f }
    suspend fun saveVoiceSpeed(speed: Float) = storageManager.saveFloat(KEY_VOICE_SPEED, speed)

    fun getInitialVoicePitch(): Float = runBlocking { storageManager.getFloat(KEY_VOICE_PITCH) ?: 1.0f }
    fun getVoicePitchFlow(): Flow<Float> = storageManager.getFloatFlow(KEY_VOICE_PITCH).map { it ?: 1.0f }
    suspend fun saveVoicePitch(pitch: Float) = storageManager.saveFloat(KEY_VOICE_PITCH, pitch)

    fun getInitialUsePersonaVoices(): Boolean = runBlocking { storageManager.getBoolean(KEY_USE_PERSONA_VOICES) ?: true }
    fun getUsePersonaVoicesFlow(): Flow<Boolean> = storageManager.getBooleanFlow(KEY_USE_PERSONA_VOICES).map { it ?: true }
    suspend fun saveUsePersonaVoices(use: Boolean) = storageManager.saveBoolean(KEY_USE_PERSONA_VOICES, use)

    fun getInitialDirectorNote(): String = runBlocking { storageManager.getString(KEY_VOICE_DIRECTOR_NOTE) ?: "Speak in a clear, natural, and expressive tone." }
    fun getDirectorNoteFlow(): Flow<String> = storageManager.getStringFlow(KEY_VOICE_DIRECTOR_NOTE).map { it ?: "Speak in a clear, natural, and expressive tone." }
    suspend fun saveDirectorNote(note: String) = storageManager.saveString(KEY_VOICE_DIRECTOR_NOTE, note)

    // Clock Settings Accessors
    fun getInitialClockVoiceAnnounce(): Boolean = runBlocking { storageManager.getBoolean(KEY_CLOCK_VOICE_ANNOUNCE) ?: true }
    fun getClockVoiceAnnounceFlow(): Flow<Boolean> = storageManager.getBooleanFlow(KEY_CLOCK_VOICE_ANNOUNCE).map { it ?: true }
    suspend fun saveClockVoiceAnnounce(enabled: Boolean) = storageManager.saveBoolean(KEY_CLOCK_VOICE_ANNOUNCE, enabled)

    fun getInitialAlarmSoundOption(): String = runBlocking { storageManager.getString(KEY_ALARM_SOUND_OPTION) ?: "default_alarm" }
    fun getAlarmSoundOptionFlow(): Flow<String> = storageManager.getStringFlow(KEY_ALARM_SOUND_OPTION).map { it ?: "default_alarm" }
    suspend fun saveAlarmSoundOption(option: String) = storageManager.saveString(KEY_ALARM_SOUND_OPTION, option)

    fun getInitialTimerChimeOption(): String = runBlocking { storageManager.getString(KEY_TIMER_CHIME_OPTION) ?: "chime_chime" }
    fun getTimerChimeOptionFlow(): Flow<String> = storageManager.getStringFlow(KEY_TIMER_CHIME_OPTION).map { it ?: "chime_chime" }
    suspend fun saveTimerChimeOption(option: String) = storageManager.saveString(KEY_TIMER_CHIME_OPTION, option)

    fun getInitialAlarmVibrationPattern(): String = runBlocking { storageManager.getString(KEY_ALARM_VIBRATION_PATTERN) ?: "wave" }
    fun getAlarmVibrationPatternFlow(): Flow<String> = storageManager.getStringFlow(KEY_ALARM_VIBRATION_PATTERN).map { it ?: "wave" }
    suspend fun saveAlarmVibrationPattern(pattern: String) = storageManager.saveString(KEY_ALARM_VIBRATION_PATTERN, pattern)

    // Notification Settings Accessors
    fun getInitialInAppBannersEnabled(): Boolean = runBlocking { storageManager.getBoolean(KEY_IN_APP_BANNERS_ENABLED) ?: true }
    fun getInAppBannersEnabledFlow(): Flow<Boolean> = storageManager.getBooleanFlow(KEY_IN_APP_BANNERS_ENABLED).map { it ?: true }
    suspend fun saveInAppBannersEnabled(enabled: Boolean) = storageManager.saveBoolean(KEY_IN_APP_BANNERS_ENABLED, enabled)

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
}
