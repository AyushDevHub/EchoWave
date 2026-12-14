package com.howdy.echowave.data.remote.innertube

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Pre-flight URL check mirroring the media request (donor: validateStatus).
 * GET with a byte range, dressed with the minting client's headers. Some
 * media hosts reject HEAD even when the same ranged GET is playable. Never throws.
 */
class StreamProbe(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build(),
    private val ioDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
) {
    sealed interface Verdict {
        data object Accept : Verdict
        data class Reject(val code: Int) : Verdict
    }

    suspend fun probe(url: String): Verdict = withContext(ioDispatcher) {
        val headers = PlayerClient.forStreamUrl(url).mediaHeaders()
        // Donor rule: a preview-only URL serves its first chunk fine and 403s
        // past ~1 MiB, so probe the LAST byte when clen is known. A URL that
        // serves its final byte is not a truncated preview.
        val total = runCatching {
            url.toHttpUrlOrNull()?.queryParameter("clen")?.toLongOrNull()?.takeIf { it > 0 }
        }.getOrNull()
        val range = if (total != null && total > 0) {
            // HTTP byte-range endpoints are inclusive. Keep the probe inside
            // the resource; asking for `total` is one byte beyond its end.
            "bytes=${total - 1}-${total - 1}"
        } else {
            "bytes=0-${PROBE_BYTES - 1}"
        }
        android.util.Log.d("EchoWaveProbe", "probe range=$range clenKnown=${total != null}")
        try {
            val req = Request.Builder().get().url(url)
                .header("Range", range)
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .build()
            http.newCall(req).execute().use { resp ->
                val verdict = validateResponse(
                    code = resp.code,
                    contentRange = resp.header("Content-Range"),
                    contentLength = resp.body?.contentLength() ?: -1L,
                    expectedTotal = total,
                    requestedLastByte = total?.minus(1),
                )
                android.util.Log.d("EchoWaveProbe", "probe verdict=$verdict")
                verdict
            }
        } catch (_: IOException) {
            // Timeout/reset: ExoPlayer has its own retry; don't burn a client.
            Verdict.Accept
        } catch (_: Exception) {
            Verdict.Reject(-1)
        }
    }

    companion object {
        const val PROBE_BYTES = 512L * 1024

        /** 2xx + 405 (HEAD refused outright; GET will follow) accept. */
        fun acceptHttpCode(code: Int): Boolean = (code in 200..299) || code == 405

        /**
         * Decides whether a ranged probe response proves the whole resource is
         * fetchable. A preview URL serves the first ~1 MiB and 403s the last
         * byte; some hosts instead answer a last-byte range with a 206 prefix,
         * which the Content-Range check catches. Pure for unit tests.
         */
        fun validateResponse(
            code: Int,
            contentRange: String?,
            contentLength: Long,
            expectedTotal: Long?,
            requestedLastByte: Long?,
        ): Verdict {
            if (!acceptHttpCode(code)) return Verdict.Reject(code)
            if (code == 405) return Verdict.Accept
            if (expectedTotal == null || expectedTotal <= 0L || requestedLastByte == null) {
                return Verdict.Accept
            }
            if (code == 206) {
                val parsed = parseContentRange(contentRange) ?: return Verdict.Accept
                if (parsed.total != expectedTotal) return Verdict.Reject(code)
                // Serving a prefix when the last byte was requested is a
                // truncated preview even though the status looks healthy.
                if (parsed.start != requestedLastByte || parsed.endInclusive != requestedLastByte) {
                    return Verdict.Reject(code)
                }
                return Verdict.Accept
            }
            // 200 to a ranged request: the server ignored Range. Only a
            // full-size body is safe; a short body is another preview flavour.
            if (contentLength in 1 until expectedTotal) return Verdict.Reject(code)
            return Verdict.Accept
        }

        private data class Range(val start: Long, val endInclusive: Long, val total: Long)

        private fun parseContentRange(header: String?): Range? {
            val match = header?.trim()?.let { CONTENT_RANGE_PATTERN.matchEntire(it) } ?: return null
            val start = match.groupValues[1].toLongOrNull() ?: return null
            val endInclusive = match.groupValues[2].toLongOrNull() ?: return null
            val total = match.groupValues[3].toLongOrNull() ?: return null
            return Range(start, endInclusive, total)
        }

        private val CONTENT_RANGE_PATTERN = Regex("""bytes\s+(\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE)
    }
}
