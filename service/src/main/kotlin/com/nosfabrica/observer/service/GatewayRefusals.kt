package com.nosfabrica.observer.service

import com.nosfabrica.observer.frontpage.WriterException
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * What Brainstorm's AI gateway (brainstorm_server's `/ai/v1`, the [FallbackWriter]'s endpoint) said
 * when it refused a call before the model saw it: its `X-Reason` and, when sent, its `Retry-After`.
 */
class GatewayRefusal(
    /** One of [GatewayRefusals.REASONS]: never what the endpoint sent beyond those words. */
    val reason: String,
    val status: Int,
    /** Seconds until the gateway expects to take the call; null when it sent none. */
    val retryAfterSeconds: Long?,
) {
    /** The owner's Policy has no AI tokens left in its window (or allows none). */
    val isQuota: Boolean get() = reason == QUOTA

    override fun toString() = "GatewayRefusal($reason, $status, retryAfter=$retryAfterSeconds)"

    companion object {
        const val QUOTA = "ai-token-quota"
    }
}

/**
 * Notes the first refusal of Brainstorm's AI gateway in one print, and answers every later call of
 * that print itself, with the same refusal, without sending it: the engine falls back from a failed
 * plan to the page call, which the gateway would refuse just the same (an owner over their limit
 * was two refused calls every [ObserverRunner.FALLBACK_RETRY_SECONDS]). One per print, on the
 * fallback's client only, after [EndUserField].
 *
 * A refusal is a non-2xx answer whose `X-Reason` is one of [REASONS]; anything else (the model's
 * own errors, which the gateway passes on without an `X-Reason`) passes as it is.
 */
class GatewayRefusals : Interceptor {
    @Volatile
    var first: GatewayRefusal? = null
        private set

    override fun intercept(chain: Interceptor.Chain): Response {
        first?.let { refused ->
            return Response
                .Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(refused.status)
                .message("refused earlier in this print")
                .header(X_REASON, refused.reason)
                .apply { refused.retryAfterSeconds?.let { header("Retry-After", it.toString()) } }
                .body("""{"detail":"refused earlier in this print"}""".toResponseBody("application/json".toMediaType()))
                .build()
        }
        val response = chain.proceed(chain.request())
        if (!response.isSuccessful) {
            response.header(X_REASON)?.trim()?.takeIf { it in REASONS }?.let { reason ->
                first = GatewayRefusal(reason, response.code, retryAfter(response.header("Retry-After")))
            }
        }
        return response
    }

    companion object {
        const val X_REASON = "X-Reason"

        /**
         * The gateway's refusals of `/ai/v1` (brainstorm_server `app/routers/ai_gateway/`), each
         * before the model: the owner's Policy is spent, the usage ledger can't be read, every slot
         * is busy, the model server is out of reach. The page call would meet the same one.
         */
        val REASONS = setOf(GatewayRefusal.QUOTA, "ai-usage-unavailable", "ai-gateway-busy", "soundai-unreachable")

        /** A `Retry-After` in seconds (the gateway sends no HTTP dates); anything else is none. */
        fun retryAfter(value: String?): Long? = value?.trim()?.toLongOrNull()?.takeIf { it >= 0 }
    }
}

/** A print's call that Brainstorm's AI gateway refused ([GatewayRefusals]), with what the engine made of it. */
class GatewayRefusedException(
    val refusal: GatewayRefusal,
    val writer: WriterException,
    /** An earlier call of the print was answered, and may have been billed. */
    val answered: Boolean,
) : Exception("gateway refused: ${refusal.reason}")
