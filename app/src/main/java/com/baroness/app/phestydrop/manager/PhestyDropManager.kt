package com.baroness.app.phestydrop.manager

import android.content.Context
import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.baroness.app.BuildConfig
import com.baroness.app.phestydrop.data.PhestyDropInfo
import com.baroness.app.utils.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

object PhestyDropManager {

    private const val TAG = "PhestyDropManager"
    private const val RELEASE_MANIFEST_URL = "https://pub-f2be0b8ca1034680b78c597ec12c2ad1.r2.dev/releases/latest.json"
    private const val DAY_IN_MILLIS = 24 * 60 * 60 * 1000L

    private val client = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile private var appContext: Context? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * Checks Cloudflare R2 `releases/latest.json` for a newer build version code.
     * Respects user's auto-check setting and throttles background checks to once per 24 hours.
     * Returns `PhestyDropInfo` if remote versionCode > local BuildConfig.VERSION_CODE, otherwise null.
     */
    suspend fun checkForDrop(forceCheck: Boolean = false): PhestyDropInfo? = withContext(Dispatchers.IO) {
        val context = appContext ?: return@withContext null
        val storage = StorageManager(context)

        try {
            val isAutoCheckEnabled = storage.getBoolean("phestydrop_auto_check") ?: true
            if (!forceCheck && !isAutoCheckEnabled) {
                Log.d(TAG, "PhestyDrop auto-check disabled by user setting. Skipping.")
                return@withContext null
            }

            val lastChecked = storage.getLong("phestydrop_last_checked") ?: 0L
            val now = System.currentTimeMillis()
            if (!forceCheck && (now - lastChecked) < DAY_IN_MILLIS) {
                Log.d(TAG, "PhestyDrop checked within last 24h. Skipping network call.")
                return@withContext null
            }

            val currentVersionCode = BuildConfig.VERSION_CODE
            Log.d(TAG, "Checking Cloudflare R2 for drop. Local versionCode=$currentVersionCode")

            val request = Request.Builder()
                .url("$RELEASE_MANIFEST_URL?t=$now")
                .header("Cache-Control", "no-cache, no-store, must-revalidate")
                .header("Pragma", "no-cache")
                .build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                Log.w(TAG, "PhestyDrop manifest fetch failed: ${response.code}")
                return@withContext null
            }

            val body = response.body?.string() ?: return@withContext null
            if (body.isBlank()) return@withContext null

            val latestDrop = json.decodeFromString<PhestyDropInfo>(body)
            storage.saveLong("phestydrop_last_checked", now)

            if (latestDrop.versionCode > currentVersionCode) {
                Log.d(TAG, "New PhestyDrop detected! Remote versionCode=${latestDrop.versionCode}")
                return@withContext latestDrop
            } else {
                Log.d(TAG, "App is up to date (remote=${latestDrop.versionCode}, local=$currentVersionCode).")
                return@withContext null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking for PhestyDrop: ${e.message}", e)
            return@withContext null
        }
    }

    /**
     * Launches the package installer for a DownloadManager-provided content URI.
     * Returns false when install permission is needed or no installer can handle the URI.
     */
    fun installDrop(context: Context, uri: Uri): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!context.packageManager.canRequestPackageInstalls()) {
                Log.w(TAG, "Unknown package install permission missing. Launching Settings gate.")
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
                return false
            }
        }

        return try {
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            true
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "No package installer is available", e)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Error launching package installer: ${e.message}", e)
            false
        }
    }
}
