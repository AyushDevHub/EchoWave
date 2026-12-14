package com.howdy.echowave.data.remote.innertube

import com.howdy.echowave.core.common.AppResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamPipelineTest {
    @Test fun `registry excludes refused client per track with expiry`() {
        var now = 0L
        val reg = StreamRegistry(clockMs = { now })
        reg.record("http://u1", "v1", "visionos")
        assertEquals("v1", reg.onRefused("http://u1"))
        assertEquals(setOf("visionos"), reg.excludedFor("v1"))
        assertEquals(emptySet<String>(), reg.excludedFor("v2"))
        now = 10 * 60 * 1000L + 1
        assertEquals(emptySet<String>(), reg.excludedFor("v1"))
    }

    @Test fun `registry ignores unknown urls`() {
        val reg = StreamRegistry()
        assertEquals(null, reg.onRefused("http://unknown"))
    }

    @Test fun `registry evicts oldest entry in insertion order when capacity exceeded`() {
        val reg = StreamRegistry()
        for (i in 0..64) {
            reg.record("http://u$i", "v$i", "client$i")
        }
        // First entry (u0) should have been evicted
        assertEquals(null, reg.onRefused("http://u0"))
        // Subsequent entries should still exist
        assertEquals("v1", reg.onRefused("http://u1"))
        assertEquals("v64", reg.onRefused("http://u64"))
    }

    @Test fun `probe accept rules`() {
        assertTrue(StreamProbe.acceptHttpCode(200))
        assertTrue(StreamProbe.acceptHttpCode(206))
        assertTrue(StreamProbe.acceptHttpCode(405))
        assertEquals(false, StreamProbe.acceptHttpCode(403))
        assertEquals(false, StreamProbe.acceptHttpCode(410))
        assertEquals(false, StreamProbe.acceptHttpCode(500))
    }

    @Test fun `donor client bodies carry pinned identities`() {
        val vr = playerBodyAndroidVr("v", "VIS")
        val vrClient = vr["context"]!!.jsonObject["client"]!!.jsonObject
        assertEquals("ANDROID_VR", vrClient["clientName"]!!.jsonPrimitive.content)
        assertEquals("1.65.10", vrClient["clientVersion"]!!.jsonPrimitive.content)
        assertEquals("VIS", vrClient["visitorData"]!!.jsonPrimitive.content)

        val tv = playerBodyTv("v", null)
        val tvClient = tv["context"]!!.jsonObject["client"]!!.jsonObject
        assertEquals("TVHTML5", tvClient["clientName"]!!.jsonPrimitive.content)
        assertEquals(false, tvClient.containsKey("visitorData"))

        val vis = playerBodyVisionOs("v", null)
        assertEquals(
            "VISIONOS",
            vis["context"]!!.jsonObject["client"]!!.jsonObject["clientName"]!!.jsonPrimitive.content,
        )
    }

    @Test fun `probe rejects a last-byte 403 preview`() {
        assertEquals(
            StreamProbe.Verdict.Reject(403),
            StreamProbe.validateResponse(
                code = 403,
                contentRange = null,
                contentLength = -1L,
                expectedTotal = 100L,
                requestedLastByte = 99L,
            ),
        )
    }

    @Test fun `probe accepts only the requested last byte`() {
        assertEquals(
            StreamProbe.Verdict.Accept,
            StreamProbe.validateResponse(
                code = 206,
                contentRange = "bytes 99-99/100",
                contentLength = 1L,
                expectedTotal = 100L,
                requestedLastByte = 99L,
            ),
        )
        // A 206 that serves a prefix instead of the requested last byte is
        // another flavour of truncated preview.
        assertEquals(
            StreamProbe.Verdict.Reject(206),
            StreamProbe.validateResponse(
                code = 206,
                contentRange = "bytes 0-49/100",
                contentLength = 50L,
                expectedTotal = 100L,
                requestedLastByte = 99L,
            ),
        )
        assertEquals(
            StreamProbe.Verdict.Reject(206),
            StreamProbe.validateResponse(
                code = 206,
                contentRange = "bytes 99-99/50",
                contentLength = 1L,
                expectedTotal = 100L,
                requestedLastByte = 99L,
            ),
        )
    }

    @Test fun `probe rejects a short ignored-range body`() {
        assertEquals(
            StreamProbe.Verdict.Reject(200),
            StreamProbe.validateResponse(
                code = 200,
                contentRange = null,
                contentLength = 50L,
                expectedTotal = 100L,
                requestedLastByte = 99L,
            ),
        )
        assertEquals(
            StreamProbe.Verdict.Accept,
            StreamProbe.validateResponse(
                code = 200,
                contentRange = null,
                contentLength = 100L,
                expectedTotal = 100L,
                requestedLastByte = 99L,
            ),
        )
    }

    @Test fun `registry reset forgets refusals after visitor rotation`() {
        val reg = StreamRegistry()
        reg.record("http://u1", "v1", "visionos")
        assertEquals("v1", reg.onRefused("http://u1"))
        assertEquals(setOf("visionos"), reg.excludedFor("v1"))
        reg.resetExclusions("v1")
        assertEquals(emptySet<String>(), reg.excludedFor("v1"))
    }

    @Test fun `resolver rotates a stale visitor instead of returning a preview url`() = runBlocking {
        val store = VisitorStore.inMemory().apply { offer("stale") }
        val registry = StreamRegistry()
        var refreshes = 0
        val resolver = InnerTubeStreamResolver(
            api = UrlByVisitorApi { visitor ->
                "https://media.test/v?c=VISIONOS&clen=100&visitor=$visitor"
            },
            visitors = store,
            probe = previewProbe(previewVisitor = "stale"),
            registry = registry,
            refreshVisitor = {
                refreshes++
                "fresh"
            },
        )

        val result = resolver.resolve("v1")

        assertTrue(result is AppResult.Ok)
        val url = (result as AppResult.Ok).value.url
        assertTrue(url.contains("visitor=fresh"))
        assertEquals("fresh", store.current())
        assertEquals(1, refreshes)
        // Recording under the real minting label means a later 403 excludes
        // visionos itself, not a pseudo-label no attempt filter matches.
        assertEquals("v1", registry.onRefused(url))
        assertEquals(setOf("visionos"), registry.excludedFor("v1"))
    }

    @Test fun `resolver never returns a probe-rejected url`() = runBlocking {
        val store = VisitorStore.inMemory().apply { offer("stale") }
        val resolver = InnerTubeStreamResolver(
            api = UrlByVisitorApi { visitor ->
                "https://media.test/v?c=VISIONOS&clen=100&visitor=$visitor"
            },
            visitors = store,
            probe = previewProbe(previewVisitor = "stale"),
            refreshVisitor = { null },
        )

        assertTrue(resolver.resolve("v1") is AppResult.Err)
    }
}

private fun playerResponse(url: String): JsonObject = buildJsonObject {
    put("playabilityStatus", buildJsonObject { put("status", "OK") })
    put("streamingData", buildJsonObject {
        put("adaptiveFormats", buildJsonArray {
            add(buildJsonObject {
                put("itag", 251)
                put("mimeType", "audio/webm; codecs=\"opus\"")
                put("bitrate", 128_000)
                put("url", url)
            })
        })
    })
}

private class UrlByVisitorApi(
    private val urlFor: (String?) -> String,
) : InnerTubeApi {
    override suspend fun search(
        key: String?,
        prettyPrint: Boolean,
        clientId: String?,
        clientVersion: String?,
        body: JsonObject,
    ): JsonObject = error("unused")

    override suspend fun player(
        key: String?,
        prettyPrint: Boolean,
        clientId: String?,
        clientVersion: String?,
        body: JsonObject,
    ): JsonObject {
        val visitor = body["context"]?.jsonObject
            ?.get("client")?.jsonObject
            ?.get("visitorData")?.jsonPrimitive?.content
        return playerResponse(urlFor(visitor))
    }

    override suspend fun browse(
        key: String?,
        prettyPrint: Boolean,
        clientId: String?,
        clientVersion: String?,
        body: JsonObject,
    ): JsonObject = error("unused")

    override suspend fun next(
        key: String?,
        prettyPrint: Boolean,
        clientId: String?,
        clientVersion: String?,
        body: JsonObject,
    ): JsonObject = error("unused")
}

/**
 * OkHttp interceptor fake: URLs minted under [previewVisitor] 403 on the
 * last-byte probe, every other visitor serves a valid partial range.
 */
private fun previewProbe(previewVisitor: String): StreamProbe {
    val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request()
            val visitor = request.url.queryParameter("visitor")
            val total = request.url.queryParameter("clen")?.toLongOrNull() ?: 100L
            val preview = visitor == previewVisitor
            val builder = Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(if (preview) 403 else 206)
                .message(if (preview) "Forbidden" else "Partial Content")
                .body("".toResponseBody(null))
            if (!preview) {
                builder.header("Content-Range", "bytes ${total - 1}-${total - 1}/$total")
            }
            builder.build()
        }
        .build()
    return StreamProbe(http = client)
}
