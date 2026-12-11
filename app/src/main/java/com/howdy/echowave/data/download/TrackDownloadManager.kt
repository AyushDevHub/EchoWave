package com.howdy.echowave.data.download

import android.content.Context
import android.os.Environment
import com.howdy.echowave.core.common.AppResult
import com.howdy.echowave.data.local.DownloadedTrackDao
import com.howdy.echowave.data.local.DownloadedTrackEntity
import com.howdy.echowave.domain.repository.LocalAudioRepository
import com.howdy.echowave.domain.source.StreamInfo
import com.howdy.echowave.domain.source.StreamResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.UUID

/**
 * Downloads resolved stream URLs to app-specific storage and registers them
 * in Room so they play back through the existing local-audio path
 * ([LocalAudioRepository.TRACK_ID_PREFIX]).
 *
 * Concurrency is bounded by a Semaphore so low-RAM devices aren't overwhelmed.
 * Each download holds one socket + buffer for its lifetime.
 */
class TrackDownloadManager(
    private val context: Context,
    private val streamResolver: StreamResolver,
    private val downloadedTrackDao: DownloadedTrackDao,
    private val applicationScope: CoroutineScope,
) {
    private val appCtx = context.applicationContext

    internal val downloadClient = OkHttpClient.Builder()
        .dispatcher(okhttp3.Dispatcher().apply {
            maxRequests = 20
            maxRequestsPerHost = 8
        })
        .connectionPool(okhttp3.ConnectionPool(10, 5, TimeUnit.MINUTES))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.MINUTES)
        .build()

    internal val activeKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    internal val activeJobs = ConcurrentHashMap<String, Job>()
    internal val downloadSlots = Semaphore(3)
    internal val _downloads = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadProgress>> = _downloads.asStateFlow()

    internal val notificationManager: android.app.NotificationManager? by lazy {
        runCatching {
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
        }.getOrNull()
    }

    init {
        DownloadNotifications.createNotificationChannel(context)
    }

    /** Unique key for a track download. */
    fun makeDownloadKey(title: String, artist: String): String =
        "${artist.trim().lowercase()}_${title.trim().lowercase()}"

    /** Returns true if a download for [title]/[artist] is currently in flight. */
    fun isDownloading(title: String, artist: String): Boolean {
        val key = makeDownloadKey(title, artist)
        val progress = _downloads.value[key]
        return activeKeys.contains(key) ||
            (progress != null && !progress.isFinished && progress.error == null)
    }

    /** Returns true if the track is already downloaded and the file still exists. */
    suspend fun isTrackDownloaded(title: String, artist: String): Boolean {
        val key = makeDownloadKey(title, artist)
        val existing = runCastingCatchNull { downloadedTrackDao.findByTrackKey(key) }
        if (existing != null) {
            return runCatching {
                File(existing.filePath).exists() && File(existing.filePath).length() > 0
            }.getOrDefault(false)
        }
        return false
    }

    /**
     * Starts downloading [title]/[artist] from the catalog.
     * The stream URL is resolved via [streamResolver], then the bytes are
     * written to app-specific external storage with a `local-audio:` ID so
     * playback reuses the existing local-audio path.
     */
    fun downloadTrack(
        title: String,
        artist: String,
        trackId: String,
        album: String? = null,
        artworkUrl: String? = null,
        durationMs: Long? = null,
    ) {
        val key = makeDownloadKey(title, artist)
        synchronized(this) {
            if (!activeKeys.add(key)) return
            val job = applicationScope.launch(Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.LAZY) {
                runDownloadJob(key, title, artist, trackId, album, artworkUrl, durationMs)
            }
            activeJobs[key] = job
            job.start()
        }
    }

    fun cancelDownload(key: String) {
        activeKeys.remove(key)
        val job = activeJobs.remove(key)
        job?.cancel()
        _downloads.update { it - key }
    }

    fun cancelDownload(title: String, artist: String) {
        cancelDownload(makeDownloadKey(title, artist))
    }

    fun cancelAllDownloads() {
        val allKeys = (activeKeys + _downloads.value.keys).toSet()
        allKeys.forEach { cancelDownload(it) }
    }

    private suspend fun CoroutineScope.runDownloadJob(
        key: String,
        title: String,
        artist: String,
        trackId: String,
        album: String?,
        artworkUrl: String?,
        durationMs: Long?,
    ) {
        try {
            downloadSlots.acquire()
        } catch (e: java.util.concurrent.CancellationException) {
            forgetDownloadKey(key)
            return
        }

        // Already downloaded? Skip.
        val existing = runCastingCatchNull { downloadedTrackDao.findByTrackKey(key) }
        if (existing != null) {
            val fileStillPresent = runCatching {
                File(existing.filePath).exists() && File(existing.filePath).length() > 0
            }.getOrDefault(false)
            if (fileStillPresent) {
                downloadSlots.release()
                forgetDownloadKey(key)
                return
            }
        }

        val notifId = key.hashCode()
        updateProgress(
            DownloadProgress(key = key, title = title, artist = artist, progressPercent = 0, artworkUrl = artworkUrl),
        )
        runCatching {
            showDownloadNotification(notifId, key, title, artist, 0, false, "Preparing download...")
        }

        var destinationFile: File? = null
        try {
            // 1. Resolve the stream URL from the catalog.
            when (val result = streamResolver.resolve(trackId)) {
                is AppResult.Err -> {
                    updateProgress(
                        DownloadProgress(
                            key = key, title = title, artist = artist,
                            error = result.message ?: "Stream resolution failed.",
                            artworkUrl = artworkUrl,
                        ),
                    )
                    runCatching {
                        showErrorNotification(notifId, key, title, artist,
                            result.message ?: "Stream resolution failed.")
                    }
                    return
                }
                is AppResult.Ok -> {
                    val streamInfo = result.value
                    destinationFile = prepareDestinationFile(title, artist)
                    if (destinationFile == null) {
                        updateProgress(
                            DownloadProgress(
                                key = key, title = title, artist = artist,
                                error = "Could not create download location.",
                            ),
                        )
                        return
                    }

                    // 2. Download the bytes.
                    downloadSingleStream(
                        downloadKey = key,
                        url = streamInfo.url,
                        target = destinationFile!!,
                        expectedContentLength = null,
                    ) { downloadedBytes, totalBytes ->
                        val total = totalBytes.takeIf { it > 0L } ?: -1L
                        val progress = if (total > 0L) ((downloadedBytes * 100) / total).toInt().coerceIn(0, 100) else 0
                        updateProgress(
                            DownloadProgress(
                                key = key, title = title, artist = artist,
                                progressPercent = progress,
                                bytesDownloaded = downloadedBytes,
                                totalBytes = total,
                                artworkUrl = artworkUrl,
                            ),
                        )
                    }

                    // 3. Register in Room with a local-audio: ID so playback
                    // reuses the existing local file path.
                    val fileName = destinationFile!!.name
                    downloadedTrackDao.insert(
                        DownloadedTrackEntity(
                            trackKey = key,
                            title = title,
                            artist = artist,
                            album = album,
                            artworkUrl = artworkUrl,
                            filePath = destinationFile!!.absolutePath,
                            mimeType = streamInfo.mimeType ?: "audio/mpeg",
                            durationMs = durationMs,
                            sizeBytes = destinationFile!!.length(),
                            quality = "standard",
                            downloadedAt = System.currentTimeMillis(),
                        ),
                    )

                    updateProgress(
                        DownloadProgress(
                            key = key, title = title, artist = artist,
                            progressPercent = 100,
                            bytesDownloaded = destinationFile!!.length(),
                            totalBytes = destinationFile!!.length(),
                            isFinished = true,
                            artworkUrl = artworkUrl,
                        ),
                    )
                    runCatching {
                        showCompleteNotification(notifId, key, title, artist)
                    }
                }
            }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            android.util.Log.e("TrackDownloadManager", "Download failed for $key", e)
            updateProgress(
                DownloadProgress(
                    key = key, title = title, artist = artist,
                    error = e.message ?: "Download failed.",
                    artworkUrl = artworkUrl,
                ),
            )
            runCatching {
                showErrorNotification(notifId, key, title, artist, e.message ?: "Download failed.")
            }
        } finally {
            downloadSlots.release()
        }
    }

    private suspend fun prepareDestinationFile(title: String, artist: String): File? {
        val directory = audioDirectory()
        if (!directory.exists() && !directory.mkdirs()) return null
        val baseName = sanitizeFileName("${artist.trim()} - ${title.trim()}")
            .takeIf { it.isNotBlank() } ?: "Audio"
        val file = File(directory, "$baseName-${java.util.UUID.randomUUID()}.mp3")
        return if (file.createNewFile()) file else null
    }

    private suspend fun downloadSingleStream(
        downloadKey: String,
        url: String,
        target: File,
        expectedContentLength: Long?,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ) {
        val request = Request.Builder().url(url).build()
        downloadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw java.io.IOException("HTTP ${response.code}")
            }
            val body = response.body
                ?: throw java.io.IOException("Empty response body")
            val contentLength = body.contentLength()
            val totalBytes = if (contentLength != -1L) contentLength else expectedContentLength ?: -1L

            FileOutputStream(target).use { output ->
                var bytesRead = 0L
                val buffer = ByteArray(64 * 1024)
                var read: Int
                while (true) {
                    read = body.source().read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    bytesRead += read.toLong()
                    onProgress(bytesRead, totalBytes)
                }
                output.flush()
            }
        }
    }

    private fun updateProgress(progress: DownloadProgress) {
        _downloads.update { it + (progress.key to progress) }
    }

    private fun forgetDownloadKey(key: String) {
        activeKeys.remove(key)
        activeJobs.remove(key)
    }

    private fun audioDirectory(): File {
        val musicRoot = appCtx.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            ?: File(appCtx.filesDir, Environment.DIRECTORY_MUSIC)
        return File(musicRoot, "EchoWave/Downloads")
    }

    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .trim('.')

    /* ---------- Notifications (best-effort, never throw) ---------- */

    private fun showDownloadNotification(
        notifId: Int, key: String, title: String, artist: String,
        percent: Int, isWaiting: Boolean, stage: String,
    ) = runCatching {
        val channel = DownloadNotifications.CHANNEL_ID
        val cancelIntent = android.app.PendingIntent.getBroadcast(
            context, notifId,
            android.content.Intent(context, DownloadCancelReceiver::class.java).apply {
                action = DownloadNotifications.ACTION_CANCEL_DOWNLOAD
                putExtra(DownloadNotifications.EXTRA_DOWNLOAD_KEY, key)
            },
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = androidx.core.app.NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setContentTitle(title)
            .setContentText(artist)
            .setContentIntent(cancelIntent)
            .setAutoCancel(false)
            .setOngoing(true)
            .setProgress(100, percent, false)
            .addAction(androidx.core.app.NotificationCompat.Action(
                android.R.drawable.ic_menu_delete,
                "Cancel", cancelIntent
            ))
        if (isWaiting) builder.setContentText("$artist — waiting for connection")
        notificationManager?.notify(notifId, builder.build())
    }

    private fun showCompleteNotification(
        notifId: Int, key: String, title: String, artist: String,
    ) = runCatching {
        val builder = androidx.core.app.NotificationCompat.Builder(context, DownloadNotifications.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setContentTitle(title)
            .setContentText("Download complete")
            .setAutoCancel(true)
            .setOngoing(false)
        notificationManager?.notify(notifId, builder.build())
    }

    private fun showErrorNotification(
        notifId: Int, key: String, title: String, artist: String, error: String,
    ) = runCatching {
        val builder = androidx.core.app.NotificationCompat.Builder(context, DownloadNotifications.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(error)
            .setAutoCancel(true)
            .setOngoing(false)
        notificationManager?.notify(notifId, builder.build())
    }

    private inline fun <reified T : Any> runCastingCatchNull(block: () -> T?): T? =
        runCatching { block() }.getOrNull()
}
