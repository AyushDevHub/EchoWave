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
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.min
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URI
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

    /** Browser User-Agent sent on download requests so googlevideo doesn't throttle the stream. */
    internal val DOWNLOAD_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36"

    /** Number of parallel range chunks for googlevideo/YouTube downloads. */
    internal val PARALLEL_YOUTUBE_PARTS = 4

    /** Range chunk size for parallel YouTube downloads. */
    internal val YOUTUBE_RANGE_BYTES = 512L * 1024

    internal val activeKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    internal val activeJobs = ConcurrentHashMap<String, Job>()
    /** Manual "Keep"/Download requests that arrived while a cache was being written. */
    internal val pendingPromotions = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    internal val downloadSlots = Semaphore(3)
    internal val _downloads = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val downloads: StateFlow<Map<String, DownloadProgress>> = _downloads.asStateFlow()

    /** Reactive, persisted Downloads + Cache entries for the On-device UI. */
    val offlineEntries: StateFlow<List<DownloadedTrackEntity>> =
        downloadedTrackDao.observeAll()
            .stateIn(applicationScope, SharingStarted.Eagerly, emptyList())

    /** Reactive total of managed audio files, used for cap status banners. */
    val managedBytes: StateFlow<Long> =
        downloadedTrackDao.observeAll()
            .map { entries ->
                entries.sumOf { entity ->
                    val file = File(entity.filePath)
                    if (file.exists()) file.length() else entity.sizeBytes ?: 0L
                }
            }
            .stateIn(applicationScope, SharingStarted.Eagerly, 0L)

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
        val existing = runCatching { downloadedTrackDao.findByTrackKey(key) }.getOrNull()
        if (existing != null) {
            return fileStillPresent(existing)
        }
        return false
    }

    /**
     * Total bytes occupied by app-managed offline audio (permanent downloads +
     * temporary cache). Imported user audio is not part of this budget.
     */
    suspend fun managedStorageBytes(): Long =
        downloadedTrackDao.getAllList().sumOf { entity ->
            val file = File(entity.filePath)
            if (file.exists()) file.length() else entity.sizeBytes ?: 0L
        }

    /**
     * Promotes a temporary cache entry to a permanent download without moving
     * or re-downloading the file. Returns true when the track is now permanent.
     */
    suspend fun promoteCache(trackKey: String): Boolean {
        val existing = runCatching { downloadedTrackDao.findByTrackKey(trackKey) }.getOrNull()
            ?: return false
        if (!fileStillPresent(existing)) return false
        if (existing.cacheExpiresAtMs == null) return true
        val updated = downloadedTrackDao.promoteToPermanent(trackKey, System.currentTimeMillis())
        if (updated > 0) {
            updateCompletedProgress(existing, permanent = true)
        }
        return updated > 0
    }

    suspend fun promoteCache(title: String, artist: String): Boolean =
        promoteCache(makeDownloadKey(title, artist))

    /**
     * Promotes an existing cache or, if its download is still in flight,
     * defers the promotion until the file is registered.
     */
    fun requestPromotion(title: String, artist: String) {
        val key = makeDownloadKey(title, artist)
        synchronized(this) {
            if (activeKeys.contains(key)) {
                pendingPromotions.add(key)
                return
            }
        }
        applicationScope.launch(Dispatchers.IO) { promoteCache(key) }
    }

    /** Deletes a managed file and its Room row. */
    suspend fun deleteOfflineEntry(trackKey: String) {
        val existing = runCatching { downloadedTrackDao.findByTrackKey(trackKey) }.getOrNull()
        if (existing != null) {
            runCatching { File(existing.filePath).delete() }
            downloadedTrackDao.deleteByTrackKey(trackKey)
        }
        _downloads.update { it - trackKey }
    }

    /**
     * Manual Download / Keep action. Promotes an existing cache in place;
     * otherwise starts a permanent download. Manual downloads are never
     * blocked by the automatic storage cap.
     */
    fun downloadOrPromote(
        title: String,
        artist: String,
        trackId: String,
        album: String? = null,
        artworkUrl: String? = null,
        durationMs: Long? = null,
    ) {
        downloadTrack(
            title = title,
            artist = artist,
            trackId = trackId,
            album = album,
            artworkUrl = artworkUrl,
            durationMs = durationMs,
            cacheExpiresAtMs = null,
            promoteExistingCache = true,
        )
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
        cacheExpiresAtMs: Long? = null,
        promoteExistingCache: Boolean = false,
    ) {
        val key = makeDownloadKey(title, artist)
        synchronized(this) {
            if (!activeKeys.add(key)) {
                if (promoteExistingCache) pendingPromotions.add(key)
                return
            }
            if (promoteExistingCache) pendingPromotions.add(key)
            val job = applicationScope.launch(Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.LAZY) {
                runDownloadJob(
                    key = key,
                    title = title,
                    artist = artist,
                    trackId = trackId,
                    album = album,
                    artworkUrl = artworkUrl,
                    durationMs = durationMs,
                    cacheExpiresAtMs = cacheExpiresAtMs,
                    promoteExistingCache = promoteExistingCache,
                )
            }
            activeJobs[key] = job
            job.start()
        }
    }

    fun cancelDownload(key: String) {
        activeKeys.remove(key)
        pendingPromotions.remove(key)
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
        cacheExpiresAtMs: Long? = null,
        promoteExistingCache: Boolean = false,
    ) {
        try {
            downloadSlots.acquire()
        } catch (e: java.util.concurrent.CancellationException) {
            forgetDownloadKey(key)
            return
        }

        // Already downloaded or cached? Reuse the existing file. An explicit
        // manual Download requests promotion instead of starting a second copy.
        val existing = runCatching { downloadedTrackDao.findByTrackKey(key) }.getOrNull()
        if (existing != null && fileStillPresent(existing)) {
            val promote = promoteExistingCache || promoteNow(key)
            if (promote) {
                if (existing.cacheExpiresAtMs != null) {
                    downloadedTrackDao.promoteToPermanent(key, System.currentTimeMillis())
                }
                updateCompletedProgress(existing, permanent = true)
            }
            downloadSlots.release()
            forgetDownloadKey(key)
            return
        }

        val effectiveCacheExpiry = if (cacheExpiresAtMs != null && promoteNow(key)) null else cacheExpiresAtMs

        val notifId = key.hashCode()
        updateProgress(
            DownloadProgress(
                key = key, title = title, artist = artist, progressPercent = 0,
                artworkUrl = artworkUrl, cacheExpiresAtMs = effectiveCacheExpiry,
            ),
        )
        runCatching {
            showDownloadNotification(notifId, key, title, artist, 0, false, "Preparing download...")
        }

        var destinationFile: File? = null
        var registered = false
        try {
            // 1. Resolve the stream URL from the catalog.
            when (val result = streamResolver.resolve(trackId)) {
                is AppResult.Err -> {
                    updateProgress(
                        DownloadProgress(
                            key = key, title = title, artist = artist,
                            error = result.message ?: "Stream resolution failed.",
                            artworkUrl = artworkUrl,
                            cacheExpiresAtMs = effectiveCacheExpiry,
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
                                cacheExpiresAtMs = effectiveCacheExpiry,
                            ),
                        )
                        return
                    }

                    // 2. Download the bytes.
                    // 2. Download the bytes. Googlevideo/YouTube streams use parallel
                    // range downloads (up to 4 x 512 KB chunks) so a throttled or
                    // stalled single socket can't drag a song out to minutes.
                    val downloadHeaders = mapOf("User-Agent" to DOWNLOAD_USER_AGENT)
                    val dlUrl = streamInfo.url
                    if (isGoogleVideoUrl(dlUrl)) {
                        val knownLength = probeContentLength(dlUrl, downloadHeaders)
                            ?: declaredContentLength(dlUrl)
                        if (knownLength != null) {
                            downloadInRanges(
                                url = dlUrl,
                                target = destinationFile!!,
                                headers = downloadHeaders,
                                totalLength = knownLength,
                                rangeSize = YOUTUBE_RANGE_BYTES,
                                downloadKey = key,
                                onProgress = { downloadedBytes, totalBytes ->
                                    val total = totalBytes.takeIf { it > 0L } ?: -1L
                                    val progress = if (total > 0L) ((downloadedBytes * 100) / total).toInt().coerceIn(0, 100) else 0
                                    updateProgress(
                                        DownloadProgress(
                                            key = key, title = title, artist = artist,
                                            progressPercent = progress,
                                            bytesDownloaded = downloadedBytes,
                                            totalBytes = total,
                                            artworkUrl = artworkUrl,
                                            cacheExpiresAtMs = effectiveCacheExpiry,
                                        ),
                                    )
                                },
                            )
                        } else {
                            downloadSingleStream(
                                downloadKey = key,
                                url = dlUrl,
                                target = destinationFile!!,
                                expectedContentLength = declaredContentLength(dlUrl),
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
                                        cacheExpiresAtMs = effectiveCacheExpiry,
                                    ),
                                )
                            }
                        }
                    } else {
                        downloadSingleStream(
                            downloadKey = key,
                            url = dlUrl,
                            target = destinationFile!!,
                            expectedContentLength = declaredContentLength(dlUrl),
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
                                    cacheExpiresAtMs = effectiveCacheExpiry,
                                ),
                            )
                        }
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
                            cacheExpiresAtMs = effectiveCacheExpiry,
                        ),
                    )
                    registered = true

                    updateProgress(
                        DownloadProgress(
                            key = key, title = title, artist = artist,
                            progressPercent = 100,
                            bytesDownloaded = destinationFile!!.length(),
                            totalBytes = destinationFile!!.length(),
                            isFinished = true,
                            artworkUrl = artworkUrl,
                            cacheExpiresAtMs = effectiveCacheExpiry,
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
                    cacheExpiresAtMs = effectiveCacheExpiry,
                ),
            )
            runCatching {
                showErrorNotification(notifId, key, title, artist, e.message ?: "Download failed.")
            }
        } finally {
            downloadSlots.release()
            if (!registered) {
                // Never leave a partial file behind: offline-first would
                // otherwise find it later and replay a truncated track.
                runCatching { destinationFile?.delete() }
            } else if (pendingPromotions.remove(key)) {
                // A manual Download arrived while the cache was being written.
                runCatching {
                    downloadedTrackDao.promoteToPermanent(key, System.currentTimeMillis())
                    downloadedTrackDao.findByTrackKey(key)?.let { entity ->
                        updateCompletedProgress(entity, permanent = true)
                    }
                }
            }
            forgetDownloadKey(key)
        }
    }

    private fun fileStillPresent(entity: DownloadedTrackEntity): Boolean =
        runCatching {
            File(entity.filePath).exists() && File(entity.filePath).length() > 0L
        }.getOrDefault(false)

    /** Reads and clears a pending manual promotion request for [key]. */
    private fun promoteNow(key: String): Boolean = pendingPromotions.remove(key)

    private fun updateCompletedProgress(entity: DownloadedTrackEntity, permanent: Boolean) {
        val length = runCatching { File(entity.filePath).length() }.getOrDefault(entity.sizeBytes ?: 0L)
        updateProgress(
            DownloadProgress(
                key = entity.trackKey,
                title = entity.title,
                artist = entity.artist,
                progressPercent = 100,
                bytesDownloaded = length,
                totalBytes = length,
                isFinished = true,
                artworkUrl = entity.artworkUrl,
                cacheExpiresAtMs = if (permanent) null else entity.cacheExpiresAtMs,
            ),
        )
    }

    private suspend fun prepareDestinationFile(title: String, artist: String): File? {
        val directory = audioDirectory()
        if (!directory.exists() && !directory.mkdirs()) return null
        val baseName = sanitizeFileName("${artist.trim()} - ${title.trim()}")
            .takeIf { it.isNotBlank() } ?: "Audio"
        val file = File(directory, "$baseName-${java.util.UUID.randomUUID()}.mp3")
        return if (file.createNewFile()) file else null
    }

    /**
     * Downloads [url] to [target] with a browser User-Agent, bounded retries on
     * transient transfer failures, and resume-from-offset so a stalled socket
     * doesn't force a full restart.
     */
    private suspend fun downloadSingleStream(
        downloadKey: String,
        url: String,
        target: File,
        expectedContentLength: Long?,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ) {
        var attempt = 0
        while (true) {
            attempt++
            try {
                return downloadSingleStreamAttempt(
                    downloadKey = downloadKey,
                    url = url,
                    target = target,
                    expectedContentLength = expectedContentLength,
                    onProgress = onProgress,
                )
            } catch (e: IOException) {
                if (!isReconnectableTransferFailure(e) || attempt > 6) throw e
                // Wait briefly and retry; a fresh resolve URL may be needed by the caller.
                delay(1_000L * (1 shl (attempt - 1).coerceIn(0, 5)))
            }
        }
    }

    private suspend fun downloadSingleStreamAttempt(
        downloadKey: String,
        url: String,
        target: File,
        expectedContentLength: Long?,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ) {
        val resumeOffset = target.length().coerceAtLeast(0L)
        val builder = Request.Builder().url(url)
            .header("User-Agent", DOWNLOAD_USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
        if (resumeOffset > 0L) {
            builder.header("Range", "bytes=$resumeOffset-")
        }
        val request = builder.build()
        downloadClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful && response.code != 206) {
                throw java.io.IOException("HTTP ${response.code}")
            }
            val body = response.body
                ?: throw java.io.IOException("Empty response body")
            val contentLength = body.contentLength()
            val totalBytes = if (contentLength != -1L) contentLength else expectedContentLength ?: -1L

            val append = resumeOffset > 0L
            FileOutputStream(target, append).use { output ->
                var bytesRead = resumeOffset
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
                if (expectedContentLength != null && expectedContentLength > 0L &&
                    bytesRead != expectedContentLength
                ) {
                    throw java.io.IOException(
                        "Truncated download: received $bytesRead of $expectedContentLength bytes",
                    )
                }
            }
        }
    }

    internal fun isReconnectableTransferFailure(e: IOException): Boolean {
        return generateSequence<Throwable>(e) { it.cause }
            .take(8)
            .any {
                it is java.io.EOFException ||
                    it is java.net.ConnectException ||
                    it is java.net.NoRouteToHostException ||
                    it is java.net.SocketException ||
                    it is java.net.UnknownHostException ||
                    it is java.io.InterruptedIOException
            }
    }

    internal fun isGoogleVideoUrl(url: String): Boolean =
        runCatching { URI(url).host.orEmpty() }.getOrDefault("").let { host ->
            host == "googlevideo.com" || host.endsWith(".googlevideo.com")
        }

    /** Full resource length advertised by the URL's clen param, when present. */
    internal fun declaredContentLength(url: String): Long? =
        url.toHttpUrlOrNull()?.queryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }

    /**
     * Probes the total content length of a googlevideo URL via a 1-byte range request.
     * Returns null if the server doesn't support resumable ranges.
     */
    private suspend fun probeContentLength(url: String, headers: Map<String, String>): Long? {
        val builder = Request.Builder().url(url)
        headers.forEach { (k, v) -> builder.header(k, v) }
        builder.header("User-Agent", DOWNLOAD_USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
            .header("Range", "bytes=0-0")
        return downloadClient.newCall(builder.build()).execute().use { response ->
            if (response.code != 206) return@use null
            val range = response.header("Content-Range") ?: return@use null
            val total = range.substringAfterLast("/").toLongOrNull()
            if (total == null || total <= 0L) return@use null
            total
        }
    }

    private data class DownloadRange(val start: Long, val endInclusive: Long, val total: Long = -1L) {
        val length: Long get() = endInclusive - start + 1
    }

    /**
     * Downloads [totalLength] bytes as consecutive [rangeSize] ranges, up to
     * [PARALLEL_YOUTUBE_PARTS] in flight, each written at its own offset and
     * retried independently from the byte it reached.
     */
    private suspend fun downloadInRanges(
        url: String,
        target: File,
        headers: Map<String, String>,
        totalLength: Long,
        rangeSize: Long,
        downloadKey: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ) = coroutineScope {
        val ranges = generateSequence(0L) { it + rangeSize }
            .takeWhile { it < totalLength }
            .map { start -> DownloadRange(start, min(totalLength - 1L, start + rangeSize - 1L)) }
            .toList()
        val inFlight = Semaphore(PARALLEL_YOUTUBE_PARTS)
        RandomAccessFile(target, "rw").use { it.setLength(totalLength) }

        val downloadedBytes = java.util.concurrent.atomic.AtomicLong(0L)
        val contentTypes = ranges.map { range ->
            async { inFlight.withPermit {
                var downloadedBytesInRange = 0L
                var rangeAttempt = 0
                while (true) {
                    rangeAttempt++
                    try {
                        return@withPermit downloadRange(
                            url = url,
                            target = target,
                            headers = headers,
                            range = DownloadRange(range.start + downloadedBytesInRange, range.endInclusive),
                            expectedTotal = totalLength,
                            onBytesRead = { delta ->
                                downloadedBytesInRange += delta
                                onProgress(downloadedBytes.addAndGet(delta.toLong()), totalLength)
                            },
                        )
                    } catch (e: IOException) {
                        if (!isReconnectableTransferFailure(e) || rangeAttempt > 6) throw e
                        delay(1_000L * (1 shl (rangeAttempt - 1).coerceIn(0, 5)))
                    }
                }
            } }
        }.awaitAll()

        val finalLength = downloadedBytes.get()
        if (finalLength != totalLength || target.length() != totalLength) {
            throw java.io.IOException("Range download truncated: received $finalLength of $totalLength bytes")
        }
        RandomAccessFile(target, "rw").use { it.fd.sync() }
    }

    private suspend fun downloadRange(
        url: String,
        target: File,
        headers: Map<String, String>,
        range: DownloadRange,
        expectedTotal: Long,
        onBytesRead: (Int) -> Unit,
    ): String = kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
        val builder = Request.Builder().url(url)
        headers.forEach { (k, v) -> builder.header(k, v) }
        builder.header("User-Agent", DOWNLOAD_USER_AGENT)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
            .header("Range", "bytes=${range.start}-${range.endInclusive}")
        val call = downloadClient.newCall(builder.build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, error: java.io.IOException) {
                if (continuation.isActive) continuation.resumeWithException(error)
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                try {
                    val contentType = response.use { currentResponse ->
                        if (currentResponse.code != 206) {
                            throw java.io.IOException("HTTP ${currentResponse.code}")
                        }
                        val parsedRange = currentResponse.header("Content-Range")
                            ?.let { parseContentRange(it) }
                            ?: throw java.io.IOException("Missing Content-Range for parallel download")
                        if (parsedRange.start != range.start ||
                            parsedRange.endInclusive != range.endInclusive ||
                            parsedRange.total != expectedTotal
                        ) {
                            throw java.io.IOException("Mismatched Content-Range ${currentResponse.header("Content-Range")}")
                        }
                        val body = currentResponse.body
                            ?: throw java.io.IOException("Empty range response body")
                        val bodyLength = body.contentLength()
                        if (bodyLength > 0L && bodyLength != range.length) {
                            throw java.io.IOException("Range length mismatch: received $bodyLength of ${range.length} bytes")
                        }
                        RandomAccessFile(target, "rw").use { output ->
                            output.seek(range.start)
                            body.byteStream().use { input ->
                                val buffer = ByteArray(64 * 1024)
                                var remaining = range.length
                                while (remaining > 0L) {
                                    if (!continuation.isActive) throw java.util.concurrent.CancellationException("Download cancelled")
                                    val read = try {
                                        input.read(buffer, 0, min(buffer.size.toLong(), remaining).toInt())
                                    } catch (error: java.io.IOException) {
                                        throw java.io.IOException("Connection interrupted while reading audio", error)
                                    }
                                    if (read < 0) {
                                        throw java.io.IOException("Range truncated with $remaining bytes remaining")
                                    }
                                    output.write(buffer, 0, read)
                                    remaining -= read
                                    onBytesRead(read)
                                }
                            }
                        }
                        currentResponse.header("Content-Type").orEmpty()
                    }
                    if (continuation.isActive) continuation.resume(contentType)
                } catch (error: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                }
            }
        })
    }

    private fun parseContentRange(header: String?): DownloadRange? {
        val match = header?.trim()?.let { CONTENT_RANGE_PATTERN.matchEntire(it) } ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val endInclusive = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[3].toLongOrNull() ?: return null
        return DownloadRange(start, endInclusive, total)
    }

    companion object {
        internal val CONTENT_RANGE_PATTERN = Regex("""bytes\s+(\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE)
    }

    private fun updateProgress(progress: DownloadProgress) {
        _downloads.update { it + (progress.key to progress) }
    }

    private fun forgetDownloadKey(key: String) {
        activeKeys.remove(key)
        activeJobs.remove(key)
        pendingPromotions.remove(key)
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
