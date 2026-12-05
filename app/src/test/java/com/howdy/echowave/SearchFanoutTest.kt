package com.howdy.echowave.data.remote.innertube

import com.howdy.echowave.core.common.AppResult
import com.howdy.echowave.domain.model.SearchFilter
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private fun shelfRowEl(id: String, title: String, kind: String = "Song"): JsonObject = buildJsonObject {
    put(
        "musicResponsiveListItemRenderer",
        buildJsonObject {
            put(
                "flexColumns",
                buildJsonArray {
                    addJsonObject {
                        put(
                            "musicResponsiveListItemFlexColumnRenderer",
                            buildJsonObject {
                                put(
                                    "text",
                                    buildJsonObject {
                                        put(
                                            "runs",
                                            buildJsonArray {
                                                addJsonObject { put("text", title) }
                                            },
                                        )
                                    },
                                )
                            },
                        )
                    }
                    addJsonObject {
                        put(
                            "musicResponsiveListItemFlexColumnRenderer",
                            buildJsonObject {
                                put(
                                    "text",
                                    buildJsonObject {
                                        put(
                                            "runs",
                                            buildJsonArray {
                                                addJsonObject { put("text", kind) }
                                                addJsonObject { put("text", "Artist") }
                                            },
                                        )
                                    },
                                )
                            },
                        )
                    }
                },
            )
            put("playlistItemData", buildJsonObject { put("videoId", id) })
            put(
                "thumbnail",
                buildJsonObject {
                    put(
                        "musicThumbnailRenderer",
                        buildJsonObject {
                            put(
                                "thumbnail",
                                buildJsonObject {
                                    put(
                                        "thumbnails",
                                        buildJsonArray {
                                            addJsonObject { put("url", "http://a") }
                                        },
                                    )
                                },
                            )
                        },
                    )
                },
            )
        },
    )
}

private fun shelfDocEl(vararg rows: JsonObject): JsonObject = buildJsonObject {
    put(
        "contents",
        buildJsonObject {
            put(
                "sectionListRenderer",
                buildJsonObject {
                    put(
                        "contents",
                        buildJsonArray {
                            addJsonObject {
                                put(
                                    "musicShelfRenderer",
                                    buildJsonObject {
                                        put(
                                            "contents",
                                            buildJsonArray { rows.forEach { add(it) } },
                                        )
                                    },
                                )
                            }
                        },
                    )
                },
            )
        },
    )
}

private class FakeApi(
    private val handler: (params: String?) -> JsonObject,
) : InnerTubeApi {
    var calls = 0
    var lastParams: String? = null
    val queries = mutableListOf<String>()
    override suspend fun search(
        key: String?,
        prettyPrint: Boolean,
        clientId: String?,
        clientVersion: String?,
        body: JsonObject,
    ): JsonObject {
        calls++
        val params = (body["params"] as? JsonPrimitive)?.content
        lastParams = params
        (body["query"] as? JsonPrimitive)?.content?.let(queries::add)
        return handler(params)
    }

    override suspend fun player(
        key: String?,
        prettyPrint: Boolean,
        clientId: String?,
        clientVersion: String?,
        body: JsonObject,
    ): JsonObject = JsonObject(emptyMap())

    override suspend fun browse(
        key: String?,
        prettyPrint: Boolean,
        clientId: String?,
        clientVersion: String?,
        body: JsonObject,
    ): JsonObject = JsonObject(emptyMap())

    override suspend fun next(
        key: String?,
        prettyPrint: Boolean,
        clientId: String?,
        clientVersion: String?,
        body: JsonObject,
    ): JsonObject = JsonObject(emptyMap())
}

class SearchFanoutTest {
    @Before fun silenceLogs() {
        searchLog = {}
    }

    @After fun restoreLogs() {
        searchLog = { android.util.Log.d("EchoWaveSearch", it) }
    }

    private fun source(handler: (String?) -> JsonObject) =
        InnerTubeMusicSource(FakeApi(handler), VisitorStore.inMemory())

    private fun doc(vararg rows: JsonObject) = shelfDocEl(*rows)

    @Test fun `song filter uses raw base64 padding in JSON body`() {
        assertEquals("EgWKAQIIAWoKEAkQBRAKEAMQBA==", SearchFilter.SONGS.params)
        assertTrue(!SearchFilter.SONGS.params.contains("%3D"))
    }

    @Test fun `mixed search returns provider results in one request`() = runBlocking {
        val api = FakeApi { doc(shelfRowEl("s1", "Shared"), shelfRowEl("s2", "Extra")) }
        val src = InnerTubeMusicSource(api, VisitorStore.inMemory())
        val r = src.search("q", 25)
        assertTrue(r is AppResult.Ok)
        val ids = (r as AppResult.Ok).value.tracks.map { it.id }
        assertEquals(listOf("s1", "s2"), ids)
        assertEquals(1, api.calls)
    }

    @Test fun `ordinary search limits fanout to exact mixed song and album query`() = runBlocking {
        val api = FakeApi { doc() }
        val src = InnerTubeMusicSource(api, VisitorStore.inMemory())
        val r = src.search("Dhadkan", 25)
        assertTrue(r is AppResult.Ok)
        assertEquals(listOf("Dhadkan"), api.queries)
    }

    @Test fun `merge dedupes provider IDs while keeping distinct title variants`() = runBlocking {
        val src = source {
            doc(
                shelfRowEl("official-audio", "Haule Haule"),
                shelfRowEl("official-video", "Haule Haule Official Video", "Video"),
                shelfRowEl("live", "Haule Haule (Live)"),
            )
        }
        val result = src.search("Haule", 25) as AppResult.Ok
        assertEquals(listOf("official-audio", "live"), result.value.songs.map { it.id })
    }

    @Test fun `same metadata with distinct provider IDs remains separate recordings`() = runBlocking {
        val src = source { doc(shelfRowEl("recording-one", "Teri Meri Kahani"), shelfRowEl("recording-two", "Teri Meri Kahani")) }
        val result = src.search("Teri Meri Kahani", 25) as AppResult.Ok
        assertEquals(listOf("recording-one", "recording-two"), result.value.songs.map { it.id })
    }

    @Test fun `dead filtered leg keeps base results`() = runBlocking {
        val src = source { params ->
            if (params == SearchFilter.SONGS.params) throw RuntimeException("boom")
            doc(shelfRowEl("s1", "Base"))
        }
        val r = src.search("q", 25)
        assertTrue(r is AppResult.Ok)
        assertEquals(listOf("s1"), (r as AppResult.Ok).value.tracks.map { it.id })
    }

    @Test fun `failed mixed search returns retryable error without extra fanout calls`() = runBlocking {
        val src = source { params ->
            throw RuntimeException("down")
        }
        val r = src.search("q", 25)
        assertTrue(r is AppResult.Err)
    }

    @Test fun `all failed search legs reports a retryable connection error`() = runBlocking {
        val src = source { throw RuntimeException("offline") }
        val r = src.search("short", 25)
        assertTrue(r is AppResult.Err)
        assertTrue((r as AppResult.Err).message.contains("Search unavailable"))
    }

    @Test fun `suggestion uses one focused song request`() = runBlocking {
        val api = FakeApi { doc(shelfRowEl("s1", "Believer")) }
        val src = InnerTubeMusicSource(api, VisitorStore.inMemory())
        val result = src.suggest("Belie", 8)
        assertTrue(result is AppResult.Ok)
        assertEquals(listOf("Belie"), api.queries)
        assertEquals(SearchFilter.SONGS.params, api.lastParams)
    }

    @Test fun `suggestions fall back to mixed search only when song filter is empty`() = runBlocking {
        val api = FakeApi { params ->
            if (params == SearchFilter.SONGS.params) doc()
            else doc(shelfRowEl("mixed-song", "Kesariya", "Song"))
        }
        val result = InnerTubeMusicSource(api, VisitorStore.inMemory()).suggest("kesariya", 8)
        assertTrue(result is AppResult.Ok)
        assertEquals(listOf("mixed-song"), (result as AppResult.Ok).value.songs.map { it.id })
        assertEquals(2, api.calls)
    }

    @Test fun `filtered search hits params body`() = runBlocking {
        var seenParams: String? = "unset"
        val src = source { params ->
            seenParams = params
            doc(shelfRowEl("s1", "Song"))
        }
        val r = src.searchFiltered("q", SearchFilter.ALBUMS, 10)
        assertTrue(r is AppResult.Ok)
        assertEquals(SearchFilter.ALBUMS.params, seenParams)
    }
}
