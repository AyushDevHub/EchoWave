package com.howdy.echowave.data.download

import com.howdy.echowave.data.local.DownloadedTrackDao
import com.howdy.echowave.data.local.DownloadedTrackEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class DownloadLifecycleTest {
    private lateinit var tempDir: File
    private val dayMs = TimeUnit.DAYS.toMillis(1)

    @Before
    fun setUp() {
        tempDir = File.createTempFile("echowave-downloads", "").apply {
            delete()
            mkdirs()
        }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `cache expiry deletes only expired cache`() = runTest {
        val now = 10 * dayMs
        val dao = FakeDownloadedTrackDao()
        val expiredCache = entity("cache", tempDir, cacheExpiresAtMs = now - 1)
        val freshCache = entity("fresh", tempDir, cacheExpiresAtMs = now + dayMs)
        val permanent = entity("permanent", tempDir, cacheExpiresAtMs = null)
        dao.rows[expiredCache.trackKey] = expiredCache
        dao.rows[freshCache.trackKey] = freshCache
        dao.rows[permanent.trackKey] = permanent

        CacheExpiryCleaner(dao, this, nowMillis = { now }).cleanupNow()

        assertFalse(File(expiredCache.filePath).exists())
        assertNull(dao.rows[expiredCache.trackKey])
        assertTrue(File(freshCache.filePath).exists())
        assertNotNull(dao.rows[freshCache.trackKey])
        assertTrue(File(permanent.filePath).exists())
        assertNotNull(dao.rows[permanent.trackKey])
    }

    @Test
    fun `cache expiry skips the file currently playing`() = runTest {
        val now = 10 * dayMs
        val dao = FakeDownloadedTrackDao()
        val playing = entity("playing", tempDir, cacheExpiresAtMs = now - 1)
        val idle = entity("idle", tempDir, cacheExpiresAtMs = now - 1)
        dao.rows[playing.trackKey] = playing
        dao.rows[idle.trackKey] = idle

        CacheExpiryCleaner(dao, this, nowMillis = { now })
            .cleanupNow(activeFilePath = playing.filePath)

        assertTrue(File(playing.filePath).exists())
        assertNotNull(dao.rows[playing.trackKey])
        assertFalse(File(idle.filePath).exists())
        assertNull(dao.rows[idle.trackKey])
    }

    @Test
    fun `stale cleanup removes only unplayed permanent downloads`() = runTest {
        val now = 30 * dayMs
        val dao = FakeDownloadedTrackDao()
        val stale = entity("stale", tempDir, lastPlayed = now - 15 * dayMs)
        val recent = entity("recent", tempDir, lastPlayed = now - 13 * dayMs)
        val neverPlayedOld = entity("never-old", tempDir, lastPlayed = 0L, downloadedAt = now - 20 * dayMs)
        val cache = entity("cache", tempDir, lastPlayed = now - 20 * dayMs, cacheExpiresAtMs = now - dayMs)
        dao.rows[stale.trackKey] = stale
        dao.rows[recent.trackKey] = recent
        dao.rows[neverPlayedOld.trackKey] = neverPlayedOld
        dao.rows[cache.trackKey] = cache

        StaleDownloadCleaner(dao, this, nowMillis = { now }).cleanupNow()

        assertFalse(File(stale.filePath).exists())
        assertNull(dao.rows[stale.trackKey])
        assertFalse(File(neverPlayedOld.filePath).exists())
        assertNull(dao.rows[neverPlayedOld.trackKey])
        assertTrue(File(recent.filePath).exists())
        assertNotNull(dao.rows[recent.trackKey])
        // Cache retention belongs to CacheExpiryCleaner, not the 14-day rule.
        assertTrue(File(cache.filePath).exists())
        assertNotNull(dao.rows[cache.trackKey])
    }

    @Test
    fun `stale cleanup skips the file currently playing`() = runTest {
        val now = 30 * dayMs
        val dao = FakeDownloadedTrackDao()
        val playing = entity("playing", tempDir, lastPlayed = now - 15 * dayMs)
        dao.rows[playing.trackKey] = playing

        StaleDownloadCleaner(dao, this, nowMillis = { now })
            .cleanupNow(activeFilePath = playing.filePath)

        assertTrue(File(playing.filePath).exists())
        assertNotNull(dao.rows[playing.trackKey])
    }

    @Test
    fun `promotion keeps the same file and clears the cache expiry`() = runTest {
        val dao = FakeDownloadedTrackDao()
        val cache = entity("promote", tempDir, cacheExpiresAtMs = 5L)
        dao.rows[cache.trackKey] = cache

        val updated = dao.promoteToPermanent(cache.trackKey, nowMs = 99L)

        assertEquals(1, updated)
        val promoted = dao.rows.getValue(cache.trackKey)
        assertNull(promoted.cacheExpiresAtMs)
        assertEquals(99L, promoted.lastPlayedAtMs)
        assertEquals(cache.filePath, promoted.filePath)
        assertTrue(File(cache.filePath).exists())
    }

    private fun entity(
        name: String,
        directory: File,
        lastPlayed: Long = 0L,
        downloadedAt: Long = 0L,
        cacheExpiresAtMs: Long? = null,
    ): DownloadedTrackEntity {
        val file = File(directory, "$name.mp4").apply { writeBytes(ByteArray(16)) }
        return DownloadedTrackEntity(
            trackKey = name,
            title = name,
            artist = "EchoWave",
            filePath = file.absolutePath,
            mimeType = "audio/mp4",
            sizeBytes = 16L,
            quality = "standard",
            downloadedAt = downloadedAt,
            lastPlayedAtMs = lastPlayed,
            cacheExpiresAtMs = cacheExpiresAtMs,
        )
    }

    private class FakeDownloadedTrackDao : DownloadedTrackDao {
        val rows = linkedMapOf<String, DownloadedTrackEntity>()

        override suspend fun findByTrackKey(key: String) = rows[key]
        override suspend fun findByTitleAndArtist(title: String, artist: String) =
            rows.values.firstOrNull { it.title == title && it.artist == artist }
        override suspend fun getAllList() = rows.values.toList()
        override fun observeAll(): Flow<List<DownloadedTrackEntity>> =
            MutableStateFlow(rows.values.toList())
        override suspend fun insert(entity: DownloadedTrackEntity): Long {
            rows[entity.trackKey] = entity
            return 1L
        }
        override suspend fun delete(entity: DownloadedTrackEntity): Int =
            if (rows.remove(entity.trackKey) != null) 1 else 0
        override suspend fun deleteAll(): Int {
            val count = rows.size
            rows.clear()
            return count
        }
        override suspend fun updateLastPlayedAt(key: String, ts: Long) {
            rows[key]?.let { rows[key] = it.copy(lastPlayedAtMs = ts) }
        }
        override suspend fun findStaleDownloads(cutoffMs: Long) = rows.values.filter { entity ->
            entity.cacheExpiresAtMs == null &&
                (entity.lastPlayedAtMs < cutoffMs ||
                    (entity.lastPlayedAtMs == 0L && entity.downloadedAt < cutoffMs))
        }
        override suspend fun deleteByTrackKey(key: String): Int =
            if (rows.remove(key) != null) 1 else 0
        override suspend fun deleteByFilePath(filePath: String): Int {
            val key = rows.values.firstOrNull { it.filePath == filePath }?.trackKey ?: return 0
            rows.remove(key)
            return 1
        }
        override suspend fun promoteToPermanent(key: String, nowMs: Long): Int {
            val entity = rows[key] ?: return 0
            if (entity.cacheExpiresAtMs == null) return 1
            rows[key] = entity.copy(cacheExpiresAtMs = null, lastPlayedAtMs = nowMs)
            return 1
        }
        override suspend fun findExpiredCache(cutoffMs: Long) = rows.values.filter { entity ->
            entity.cacheExpiresAtMs != null && entity.cacheExpiresAtMs < cutoffMs
        }
    }
}
