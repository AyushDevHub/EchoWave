package com.howdy.echowave.data.remote.innertube

import com.howdy.echowave.BuildConfig
import com.howdy.echowave.core.common.AppResult
import com.howdy.echowave.core.network.EchoWaveError
import com.howdy.echowave.core.network.userMessage
import com.howdy.echowave.domain.source.NoOpPoTokenProvider
import com.howdy.echowave.domain.source.PoTokenProvider
import com.howdy.echowave.domain.source.StreamInfo
import com.howdy.echowave.domain.source.StreamResolver
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject

/**
 * Primary resolver. Donor-measured client order (Echo-Music
 * STREAM_FALLBACK_CLIENTS head): VISIONOS -> ANDROID_VR -> TVHTML5,
 * then ANDROID/WEB with pot. First playable + probe-accepted URL wins.
 * Pot mints concurrently so token-free clients never wait for BotGuard.
 */
class InnerTubeStreamResolver(
    private val api: InnerTubeApi,
    private val poTokens: PoTokenProvider = NoOpPoTokenProvider(),
    private val visitors: VisitorStore = VisitorStore.inMemory(),
    private val probe: StreamProbe = StreamProbe(),
    private val registry: StreamRegistry = StreamRegistry(),
    /** One-shot visitor rotation for stale/burned sessions. Injectable for tests. */
    private val refreshVisitor: suspend () -> String? = {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { VisitorBootstrap.fetch() }
    },
) : StreamResolver {
    override val name = "innertube-primary"

    override suspend fun resolve(trackId: String): AppResult<StreamInfo> {
        val visitor = visitors.current()
        android.util.Log.d("EchoWaveResolve", "visitorPresent=${visitor != null}")
        val first = attemptResolve(trackId, visitor)
        if (first is ResolveAttempt.Success) return AppResult.Ok(first.info)
        val failure = first as ResolveAttempt.Failure

        // A stale/burned visitorData makes googlevideo mint preview URLs that
        // serve ~1 MiB and then 403. The probe rejects them, so rotate the
        // visitor once rather than handing playback a URL we know is
        // truncated. All-clients-excluded means every refusal belongs to the
        // old session too, so the same rotation is the right recovery.
        if (failure.previewRejected || failure.allClientsExcluded) {
            val fresh = runCatching { refreshVisitor() }.getOrNull()
            if (fresh != null && fresh != visitor && visitors.offer(fresh)) {
                android.util.Log.d("EchoWaveResolve", "visitor rotated, retrying trackId=$trackId")
                // Refusals describe URLs minted under the old session and
                // must not hide every client from the fresh one.
                registry.resetExclusions(trackId)
                val second = attemptResolve(trackId, fresh)
                return when (second) {
                    is ResolveAttempt.Success -> AppResult.Ok(second.info)
                    is ResolveAttempt.Failure -> AppResult.Err(failureMessage(trackId, second.reasons))
                }
            }
        }
        return AppResult.Err(failureMessage(trackId, failure.reasons))
    }

    private sealed interface ResolveAttempt {
        data class Success(val info: StreamInfo) : ResolveAttempt
        data class Failure(
            val reasons: List<String>,
            val previewRejected: Boolean,
            val allClientsExcluded: Boolean,
        ) : ResolveAttempt
    }

    /**
     * One full pass over the client list. A URL is returned only after the
     * probe positively accepts it; probe-rejected URLs are never handed to
     * playback, even as a "last resort".
     */
    private suspend fun attemptResolve(trackId: String, visitor: String?): ResolveAttempt = coroutineScope {
        val skipped = registry.excludedFor(trackId)
        if (skipped.isNotEmpty()) {
            android.util.Log.d("EchoWaveResolve", "skipped refused clients: $skipped")
        }
        // Mint concurrently: fast clients must not wait 8 s for BotGuard.
        val potJob = async {
            try {
                poTokens.getPoToken(trackId)
            } catch (_: Exception) {
                null
            }
        }
        val reasons = mutableListOf<String>()
        var previewRejected = false
        val tokenless: List<PlayerAttempt> = listOf(
            PlayerAttempt("visionos", VISIONOS_CLIENT_ID, VISIONOS_CLIENT_VERSION, playerBodyVisionOs(trackId, visitor), apiKey = null),
            PlayerAttempt("androidvr", ANDROID_VR_CLIENT_ID, ANDROID_VR_CLIENT_VERSION, playerBodyAndroidVr(trackId, visitor)),
            PlayerAttempt("tv", TV_CLIENT_ID, TV_CLIENT_VERSION, playerBodyTv(trackId, visitor)),
        ).filter { it.label !in skipped }

        for (attempt in tokenless) {
            val parsed = playerAttempt(trackId, attempt)
            val info = parsed.getOrNull()
            if (info != null) {
                when (val verdict = probeVerdict(trackId, attempt.label, info.url)) {
                    is StreamProbe.Verdict.Accept -> {
                        registry.record(info.url, trackId, attempt.label)
                        potJob.cancel()
                        return@coroutineScope ResolveAttempt.Success(info)
                    }
                    is StreamProbe.Verdict.Reject -> {
                        if (verdict.code == 403) previewRejected = true
                        reasons += "${attempt.label}:probe-http-${verdict.code}"
                    }
                }
            }
            parsed.exceptionOrNull()?.let { reasons += "${attempt.label}:${it.message}" }
        }
        val token = potJob.await()
        if (token != null) {
            android.util.Log.d("EchoWaveResolve", "poToken available for trackId=$trackId")
        }
        val potted: List<PlayerAttempt> = listOf(
            PlayerAttempt("android", ANDROID_CLIENT_ID, ANDROID_CLIENT_VERSION, playerBodyAndroid(trackId, token?.playerRequestPoToken, visitor)),
            PlayerAttempt("web", INNERTUBE_CLIENT_ID, INNERTUBE_CLIENT_VERSION, playerBody(trackId, token?.playerRequestPoToken, visitor)),
        ).filter { it.label !in registry.excludedFor(trackId) }
        for (attempt in potted) {
            val parsed = playerAttempt(trackId, attempt)
            val info = parsed.getOrNull()
            if (info != null) {
                // Probe the URL WITH the pot attached — the media server
                // requires pot= for access, so probing without it can 403
                // a URL that would play fine once the token is attached.
                val infoToProbe = attachPoToken(
                    info.copy(poToken = token?.streamingDataPoToken ?: info.poToken),
                )
                when (val verdict = probeVerdict(trackId, attempt.label, infoToProbe.url)) {
                    is StreamProbe.Verdict.Accept -> {
                        logResolved(trackId, attempt.label, infoToProbe)
                        registry.record(infoToProbe.url, trackId, attempt.label)
                        return@coroutineScope ResolveAttempt.Success(infoToProbe)
                    }
                    is StreamProbe.Verdict.Reject -> {
                        if (verdict.code == 403) previewRejected = true
                        reasons += "${attempt.label}:probe-http-${verdict.code}"
                    }
                }
            }
            parsed.exceptionOrNull()?.let { reasons += "${attempt.label}:${it.message}" }
        }
        ResolveAttempt.Failure(
            reasons = reasons,
            previewRejected = previewRejected,
            allClientsExcluded = tokenless.isEmpty() && potted.isEmpty(),
        )
    }

    /** Player call + parse. Returns success, or failure with a short reason. */
    private data class PlayerAttempt(
        val label: String,
        val clientId: String,
        val clientVersion: String,
        val body: JsonObject,
        /** Null omits ?key=. Donor sends no key on main paths; VISIONOS 400s with it. */
        val apiKey: String? = BuildConfig.INNERTUBE_API_KEY,
    )

    private suspend fun playerAttempt(
        trackId: String,
        attempt: PlayerAttempt,
    ): Result<StreamInfo> {
        return try {
            val root = api.player(
                key = attempt.apiKey,
                clientId = attempt.clientId,
                clientVersion = attempt.clientVersion,
                body = attempt.body,
            )
            visitors.offer(extractVisitorData(root))
            when (val p = parsePlayerResponse(trackId, root)) {
                is PlayerParse.Playable -> {
                    logResolved(trackId, attempt.label, p.info)
                    Result.success(p.info)
                }
                is PlayerParse.Unplayable -> {
                    android.util.Log.e("EchoWaveResolve", "innerTube ${attempt.label} unplayable trackId=$trackId reason=${p.reason}")
                    Result.failure(Exception(p.reason))
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("EchoWaveResolve", "innerTube ${attempt.label} network fail")
            Result.failure(Exception(EchoWaveError.Network("resolve failed").userMessage(), e))
        }
    }

    private suspend fun probeVerdict(trackId: String, label: String, url: String): StreamProbe.Verdict {
        return when (val verdict = probe.probe(url)) {
            is StreamProbe.Verdict.Accept -> {
                android.util.Log.d("EchoWaveResolve", "probe accept trackId=$trackId via=$label")
                verdict
            }
            is StreamProbe.Verdict.Reject -> {
                android.util.Log.e("EchoWaveResolve", "probe reject trackId=$trackId via=$label code=${verdict.code}")
                verdict
            }
        }
    }

    private fun failureMessage(trackId: String, reasons: List<String>): String {
        val base = EchoWaveError.StreamUnavailable(trackId).userMessage()
        return if (reasons.isEmpty()) base else "$base (${reasons.joinToString(" | ")})"
    }

    private fun logResolved(trackId: String, label: String, info: StreamInfo) {
        android.util.Log.d(
            "EchoWaveResolve",
            "innerTube resolve OK trackId=$trackId via=$label " +
                "poTokenPresent=${info.poToken != null} " +
                "potAttached=${info.url.contains("pot=")}",
        )
    }
}

/**
 * Appends the Proof-of-Origin token as `pot`. Pure + unit-tested.
 * Token value is never logged anywhere.
 */
fun attachPoToken(info: StreamInfo): StreamInfo {
    val pot = info.poToken
    if (pot.isNullOrEmpty() || info.url.contains("pot=")) return info
    val sep = if (info.url.contains("?")) "&" else "?"
    return info.copy(url = info.url + sep + "pot=" + pot)
}
