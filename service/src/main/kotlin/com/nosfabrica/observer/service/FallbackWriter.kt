package com.nosfabrica.observer.service

import com.vitorpamplona.quartz.nip01Core.core.HexKey
import com.vitorpamplona.quartz.nip5aStaticWebsites.observer.ObserverParams
import com.vitorpamplona.quartz.nipFAAgentKeys.tags.AgentKeyTag
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Interceptor
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.Buffer
import java.net.URI

/**
 * Brainstorm's own writer ("Brainstorm AI"), for an owner whose schedule names it ([NAMED_URL]),
 * or who has **no AI model yet**: neither their Assistant's NIP-FA list (kind 12000) nor their own
 * holds one, and their schedule names no key. Everyone else prints with their own key, as before;
 * a key that fails is never replaced by this one.
 *
 * It is an OpenAI-compatible endpoint the deployment configures (brainstorm_server's metered AI
 * gateway, `/ai/v1`, in front of GetSoundAI's `brainstorm-observer`), never a URL a reader gave,
 * and Brainstorm pays for it. The gateway's refusals are read by [GatewayRefusals]. Such endpoints ask for the end
 * user's id in OpenAI's `user` field: the owner's pubkey ([EndUserField]).
 *
 * [key] holds the secret: [toString] never shows it, and nothing logs it.
 */
class FallbackWriter(
    /** The endpoint (`https://host/v1`) and its secret, in the shape the engine's writer takes. */
    val key: AgentKeyTag,
    val model: String,
    /** The most one call may ask for (`max_tokens`): the endpoint's own cap. */
    val maxOutputTokens: Long = DEFAULT_MAX_OUTPUT_TOKENS,
    /** Fallback prints at once in this process; past them a wake is told to come back. */
    val parallelism: Int = DEFAULT_PARALLELISM,
) {
    /** The endpoint's host, the only part of it a log line names. */
    val host: String get() = URI(key.url).host.orEmpty()

    override fun toString() = "FallbackWriter(host=$host, model=$model, maxOutputTokens=$maxOutputTokens, parallelism=$parallelism)"

    companion object {
        /**
         * The schedule's `key` param value that names Brainstorm AI, this writer, by name: a
         * reserved name, never an endpoint (nothing is called there, and no NIP-FA key is at it,
         * so an app without this writer finds no key to print with rather than another one).
         * Brainstorm-UI writes it (`HOUSE_KEY_URL`, lib/frontPage/observerSchedule.ts).
         */
        const val NAMED_URL = "https://brainstorm.world/ai"

        /** How a log line says the schedule named it. */
        const val NAMED = "brainstorm-ai"

        /** Whether the schedule's `key` choice names Brainstorm AI ([NAMED_URL], trimmed, without a trailing `/`). */
        fun isNamedBy(choice: ObserverParams.KeyChoice?): Boolean = choice?.url?.trim()?.trimEnd('/') == NAMED_URL

        /** GetSoundAI's cap on `max_tokens` (its rules, 2026-12), which the gateway keeps too. */
        const val DEFAULT_MAX_OUTPUT_TOKENS = 32_000L

        /** GetSoundAI's staging key takes one call at a time. */
        const val DEFAULT_PARALLELISM = 1

        /**
         * The fallback from the environment: `FALLBACK_URL`, `FALLBACK_KEY` and `FALLBACK_MODEL`
         * together, or none of them (no fallback: an owner with no key stays `NO_KEY`). A setting
         * that is wrong stops the start; its message never carries the key.
         */
        fun fromEnv(
            value: (String) -> String?,
            number: (String, LongRange) -> Long?,
        ): FallbackWriter? {
            val url = value("FALLBACK_URL")
            val secret = value("FALLBACK_KEY")
            val model = value("FALLBACK_MODEL")
            if (url == null && secret == null && model == null) return null
            require(url != null && secret != null && model != null) { "FALLBACK_URL, FALLBACK_KEY and FALLBACK_MODEL go together" }
            // Configured, never a reader's: still held to the guard, so a typo can't point it inside the cluster.
            UrlGuard.refusal(url, setOf("https"))?.let { throw IllegalArgumentException("FALLBACK_URL is refused: $it") }
            // It goes in a header: printable ASCII only, so it can't split one.
            require(secret.all { it in '!'..'~' }) { "FALLBACK_KEY must be printable ASCII without spaces" }
            return FallbackWriter(
                key = AgentKeyTag(secret, url.trimEnd('/')),
                model = model,
                maxOutputTokens = number("FALLBACK_MAX_TOKENS", 1L..200_000L) ?: DEFAULT_MAX_OUTPUT_TOKENS,
                parallelism = number("FALLBACK_PARALLELISM", 1L..64L)?.toInt() ?: DEFAULT_PARALLELISM,
            )
        }
    }
}

/**
 * Adds OpenAI's `user` field, [user], to every JSON object a client posts: the fallback's
 * endpoint refuses a chat call without the end user's id. Other requests pass as they are. It goes
 * first among the client's interceptors, so what any later one sees (or a fake answers) is the
 * body as sent.
 */
class EndUserField(
    private val user: HexKey,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val body = request.body
        if (request.method != "POST" || body == null || body.contentType()?.subtype != "json") return chain.proceed(request)
        val sent = Buffer().also { body.writeTo(it) }.readUtf8()
        val json =
            try {
                Json.parseToJsonElement(sent) as? JsonObject
            } catch (e: Exception) {
                null
            } ?: return chain.proceed(request.newBuilder().post(sent.toRequestBody(body.contentType())).build())
        val withUser = JsonObject(json + ("user" to JsonPrimitive(user)))
        return chain.proceed(request.newBuilder().post(withUser.toString().toRequestBody(body.contentType())).build())
    }
}
