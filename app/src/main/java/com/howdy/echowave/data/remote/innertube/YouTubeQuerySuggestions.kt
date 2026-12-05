package com.howdy.echowave.data.remote.innertube

import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/** Small, cancellable query-completion client kept separate from catalog search. */
fun interface QuerySuggestionProvider {
    suspend fun suggestions(query: String): List<String>
}

internal class YouTubeQuerySuggestionProvider(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build(),
) : QuerySuggestionProvider {
    override suspend fun suggestions(query: String): List<String> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(clean, Charsets.UTF_8.name())
        val urls = listOf(
            "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=$encoded",
            "https://suggestqueries-clients6.youtube.com/complete/search?client=firefox&ds=yt&q=$encoded",
        )
        for (url in urls) {
            val request = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0",
                )
                .build()
            val body = executeCancellable(client.newCall(request)) ?: continue
            val completions = parseQueryCompletions(body)
            if (completions.isNotEmpty()) return completions
        }
        return emptyList()
    }
}

internal fun parseQueryCompletions(body: String): List<String> = runCatching {
    val array = Json.parseToJsonElement(body) as? JsonArray ?: return emptyList()
    val values = array.getOrNull(1) as? JsonArray ?: return emptyList()
    values.mapNotNull { (it as? JsonPrimitive)?.content }
        .map(String::trim)
        .filter(String::isNotBlank)
        .distinctBy(String::lowercase)
        .take(8)
}.getOrDefault(emptyList())

private suspend fun executeCancellable(call: Call): String? =
    suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                resumeIfActive(continuation, null)
            }

            override fun onResponse(call: Call, response: Response) {
                val body = response.use { result ->
                    if (result.isSuccessful) result.body?.string() else null
                }
                resumeIfActive(continuation, body)
            }
        })
    }

private fun <T> resumeIfActive(continuation: CancellableContinuation<T>, value: T) {
    if (!continuation.isActive) return
    runCatching { continuation.resume(value) }
}
