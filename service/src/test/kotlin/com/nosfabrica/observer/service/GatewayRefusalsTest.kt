package com.nosfabrica.observer.service

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Brainstorm's AI gateway's refusals, read from its `X-Reason`, end a print's calls at the first one. */
class GatewayRefusalsTest {
    /** A gateway, faked: each call takes the next of [answers] (status, headers); [sent] counts the calls that reached it. */
    private class FakeGateway(
        vararg answers: Pair<Int, Map<String, String>>,
    ) {
        private val queue = answers.toMutableList()
        var sent = 0

        fun client(refusals: GatewayRefusals): OkHttpClient =
            OkHttpClient
                .Builder()
                .addInterceptor(refusals)
                .addInterceptor(
                    Interceptor { chain ->
                        sent++
                        val (code, headers) = queue.removeAt(0)
                        Response
                            .Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(code)
                            .message("x")
                            .apply { headers.forEach { (k, v) -> header(k, v) } }
                            .body("""{"detail":"refused"}""".toResponseBody("application/json".toMediaType()))
                            .build()
                    },
                ).build()
    }

    private fun call(client: OkHttpClient): Response =
        client
            .newCall(
                Request
                    .Builder()
                    .url("https://gateway.example/ai/v1/chat/completions")
                    .post("""{"model":"m","messages":[]}""".toRequestBody("application/json".toMediaType()))
                    .build(),
            ).execute()

    @Test
    fun aQuotaRefusalIsNotedAndTheNextCallIsAnsweredWithoutBeingSent() {
        val gateway = FakeGateway(429 to mapOf("X-Reason" to "ai-token-quota", "Retry-After" to "5400"), 200 to emptyMap())
        val refusals = GatewayRefusals()
        val client = gateway.client(refusals)
        call(client).use { assertEquals(429, it.code) }
        val refusal = refusals.first!!
        assertTrue(refusal.isQuota)
        assertEquals(5_400L, refusal.retryAfterSeconds)
        // The page call after the plan's refusal: answered here, with the same refusal, never sent.
        call(client).use {
            assertEquals(429, it.code)
            assertEquals("ai-token-quota", it.header("X-Reason"))
            assertEquals("5400", it.header("Retry-After"))
        }
        assertEquals(1, gateway.sent)
    }

    @Test
    fun everyGatewayReasonEndsThePrintsCallsButOnlyTheQuotaIsAQuota() {
        for ((status, reason) in listOf(503 to "ai-usage-unavailable", 429 to "ai-gateway-busy", 502 to "soundai-unreachable")) {
            val gateway = FakeGateway(status to mapOf("X-Reason" to reason))
            val refusals = GatewayRefusals()
            val client = gateway.client(refusals)
            call(client).close()
            call(client).use { assertEquals(status, it.code) }
            assertEquals(1, gateway.sent, reason)
            assertEquals(reason, refusals.first?.reason)
            assertEquals(false, refusals.first?.isQuota)
            assertNull(refusals.first?.retryAfterSeconds)
        }
    }

    @Test
    fun aRefusalWithoutAGatewayReasonPassesAsItIs() {
        // The model's own 429, passed on by the gateway without an X-Reason, and a reason that isn't the gateway's.
        val gateway =
            FakeGateway(
                429 to emptyMap(),
                422 to mapOf("X-Reason" to "something-else"),
                200 to mapOf("X-Reason" to "ai-token-quota"),
                200 to emptyMap(),
            )
        val refusals = GatewayRefusals()
        val client = gateway.client(refusals)
        repeat(4) { call(client).close() }
        assertEquals(4, gateway.sent)
        assertNull(refusals.first, "a 2xx is never a refusal, whatever its headers")
    }

    @Test
    fun aRetryAfterIsSecondsOrNothing() {
        assertEquals(60L, GatewayRefusals.retryAfter(" 60 "))
        assertEquals(0L, GatewayRefusals.retryAfter("0"))
        assertNull(GatewayRefusals.retryAfter("-1"))
        assertNull(GatewayRefusals.retryAfter("Wed, 21 Oct 2026 07:28:00 GMT"))
        assertNull(GatewayRefusals.retryAfter(null))
    }
}
