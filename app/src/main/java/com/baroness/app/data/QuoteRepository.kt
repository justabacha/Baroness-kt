package com.baroness.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.baroness.app.models.VibeQuote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.*

/* ---------------------------------------------------------------------------
 * 1. Stable picker: rendezvous (highest-random-weight) hashing (Emergency Fallback).
 * ------------------------------------------------------------------------- */
object DailyQuotePicker {

    fun pickId(date: String, ids: Collection<String>): String? =
        ids.maxWithOrNull(compareBy<String> { score(date, it) }.thenBy { it })

    private fun score(date: String, id: String): Long {
        var h = -3750763034362895579L
        for (b in "$date|$id".toByteArray(Charsets.UTF_8)) {
            h = (h xor (b.toLong() and 0xff)) * 0x100000001b3L
        }
        h = (h xor (h ushr 30)) * -4658895280553007687L
        h = (h xor (h ushr 27)) * -7723592293110705685L
        return h xor (h ushr 31)
    }
}

class QuoteRepository private constructor(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    private val baseUrl = "https://pub-f2be0b8ca1034680b78c597ec12c2ad1.r2.dev/quotes"
    private val catalogFile = File(context.filesDir, "quotes_catalog.json")
    private val scheduleFile = File(context.filesDir, "quote_schedule.json")
    private val imagesDir = File(context.filesDir, "quote_images").apply { mkdirs() }

    companion object {
        private const val TAG = "QuoteRepository"
        @Volatile private var INSTANCE: QuoteRepository? = null

        fun getInstance(context: Context): QuoteRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: QuoteRepository(context.applicationContext).also { INSTANCE = it }
            }
    }

    private val _cachedQuoteSnapshot = MutableStateFlow<VibeQuote?>(null)
    val cachedQuoteSnapshot: StateFlow<VibeQuote?> = _cachedQuoteSnapshot.asStateFlow()

    private val _cachedImage1 = MutableStateFlow<Bitmap?>(null)
    val cachedImage1: StateFlow<Bitmap?> = _cachedImage1.asStateFlow()

    private val _cachedImage2 = MutableStateFlow<Bitmap?>(null)
    val cachedImage2: StateFlow<Bitmap?> = _cachedImage2.asStateFlow()

    fun getCachedQuoteSnapshot(): VibeQuote? = _cachedQuoteSnapshot.value
    fun getCachedImage1(): Bitmap? = _cachedImage1.value
    fun getCachedImage2(): Bitmap? = _cachedImage2.value

    fun warmLocalCache() {
        try {
            loadToday()
        } catch (e: Exception) {
            Log.e(TAG, "warmLocalCache error: ${e.message}", e)
        }
    }

    suspend fun getTodayQuote(forceRefresh: Boolean = false): VibeQuote {
        return if (forceRefresh) {
            refresh()
        } else {
            val todayQuote = loadToday()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    refresh()
                } catch (e: Exception) {
                    Log.w(TAG, "Background refresh error: ${e.message}")
                }
            }
            todayQuote
        }
    }

    /* ----------------------------- READ PATH ------------------------------ */

    @Synchronized
    fun loadToday(): VibeQuote {
        val today = dateFormat.format(Date())
        val catalog = readCatalog()
        val schedule = readSchedule()

        // 1. Look up today's ID from schedule.json, with rendezvous fallback if schedule is missing
        val id = schedule[today] ?: DailyQuotePicker.pickId(today, catalog.map { it.id })

        // 2. Find live quote from catalog (ensures typo fixes flow through immediately)
        val quote = catalog.firstOrNull { it.id == id } ?: SignatureLoops.quotes.first()

        // 3. Resolve local image files and update flows
        val f1 = imageFileFor(quote.photo1)
        val f2 = imageFileFor(quote.photo2)
        if (f1 != null) _cachedImage1.value = decodeImageFile(f1)
        if (f2 != null) _cachedImage2.value = decodeImageFile(f2)
        _cachedQuoteSnapshot.value = quote

        return quote
    }

    fun imageFileFor(photo: String): File? =
        imageFile(resolveUrl(photo)).takeIf { it.exists() && it.length() > 0 }

    private fun readCatalog(): List<VibeQuote> {
        val fromDisk = runCatching {
            if (catalogFile.length() > 0) json.decodeFromString<List<VibeQuote>>(catalogFile.readText()) else null
        }.getOrNull()
        return if (!fromDisk.isNullOrEmpty()) fromDisk else SignatureLoops.quotes
    }

    private fun readSchedule(): Map<String, String> = runCatching {
        if (scheduleFile.length() > 0) json.decodeFromString<Map<String, String>>(scheduleFile.readText()) else emptyMap()
    }.getOrDefault(emptyMap())

    /* ---------------------------- NETWORK PATH ---------------------------- */

    suspend fun refresh(): VibeQuote {
        syncCatalog()
        syncSchedule()
        val quote = loadToday()
        syncImages(quote)
        return loadToday()
    }

    private suspend fun syncCatalog() = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("$baseUrl/quotes.json").header("Cache-Control", "no-cache").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val body = resp.body?.string().orEmpty()
                val parsed = json.decodeFromString<List<VibeQuote>>(body)
                if (parsed.isNotEmpty()) writeAtomic(catalogFile, body)
            }
        } catch (e: Exception) {
            Log.w(TAG, "catalog sync failed: ${e.message}")
        }
    }

    private suspend fun syncSchedule() = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("$baseUrl/schedule.json").header("Cache-Control", "no-cache").build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val body = resp.body?.string().orEmpty()
                val parsed = json.decodeFromString<Map<String, String>>(body)
                if (parsed.isNotEmpty()) writeAtomic(scheduleFile, body)
            }
        } catch (e: Exception) {
            Log.w(TAG, "schedule sync failed: ${e.message}")
        }
    }

    private suspend fun syncImages(q: VibeQuote) = withContext(Dispatchers.IO) {
        listOf(q.photo1, q.photo2).forEach { photo ->
            val url = resolveUrl(photo)
            val file = imageFile(url)
            val etagFile = File(file.path + ".etag")
            try {
                val rb = Request.Builder().url(url)
                if (file.exists() && etagFile.exists()) rb.header("If-None-Match", etagFile.readText())
                client.newCall(rb.build()).execute().use { resp ->
                    if (resp.code == 304 || !resp.isSuccessful) return@use
                    val bytes = resp.body?.bytes() ?: return@use
                    if (bytes.isEmpty()) return@use
                    val tmp = File(file.path + ".tmp").also { it.writeBytes(bytes) }
                    tmp.renameTo(file)
                    resp.header("ETag")?.let { etagFile.writeText(it) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "image sync failed for $url: ${e.message}")
            }
        }
        pruneImages(keep = listOf(q.photo1, q.photo2).map { imageFile(resolveUrl(it)).name })
    }

    private fun pruneImages(keep: List<String>) {
        val keepAll = keep + keep.map { "$it.etag" }
        imagesDir.listFiles()?.filter { it.name !in keepAll }?.forEach { it.delete() }
    }

    /* ------------------------------ helpers ------------------------------- */

    private fun resolveUrl(path: String) =
        if (path.startsWith("http")) path else "$baseUrl/${path.removePrefix("/")}"

    private fun imageFile(url: String): File {
        val md5 = MessageDigest.getInstance("MD5").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(imagesDir, "$md5.${url.substringAfterLast('.', "jpg").lowercase()}")
    }

    private fun writeAtomic(target: File, text: String) {
        val tmp = File(target.path + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
    }

    private fun decodeImageFile(file: File, targetWidthPx: Int = 800, targetHeightPx: Int = 1000): Bitmap? {
        return try {
            if (!file.exists() || file.length() == 0L) return null
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(file.absolutePath, boundsOptions)
            val width = boundsOptions.outWidth
            val height = boundsOptions.outHeight
            if (width <= 0 || height <= 0) return null

            var sampleSize = 1
            while (width / (sampleSize * 2) >= targetWidthPx && height / (sampleSize * 2) >= targetHeightPx) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }
            BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode quote image file: ${file.name}", e)
            null
        }
    }
}
