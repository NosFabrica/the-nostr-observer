package com.nosfabrica.observer.service

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FallbackWriterTest {
    private val owner = "ab".repeat(32)

    /** What [request] looks like once [EndUserField] has passed it on: method and body as sent. */
    private fun sent(request: Request): Pair<String, String?> {
        var seen: Pair<String, String?>? = null
        val client =
            OkHttpClient
                .Builder()
                .addInterceptor(EndUserField(owner))
                .addInterceptor(
                    Interceptor { chain ->
                        val r = chain.request()
                        seen = r.method to r.body?.let { Buffer().also { b -> it.writeTo(b) }.readUtf8() }
                        Response
                            .Builder()
                            .request(r)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("ok")
                            .body("{}".toResponseBody("application/json".toMediaType()))
                            .build()
                    },
                ).build()
        client.newCall(request).execute().close()
        return seen!!
    }

    @Test
    fun aChatCallGetsTheOwnerAsUserAndKeepsEverythingElse() {
        val body = """{"model":"brainstorm-observer","messages":[{"role":"user","content":"hi"}],"max_tokens":12000,"stream":true}"""
        val (_, out) =
            sent(
                Request
                    .Builder()
                    .url(
                        "https://fallback.example/v1/chat/completions",
                    ).post(body.toRequestBody("application/json".toMediaType()))
                    .build(),
            )
        val json =
            kotlinx.serialization.json.Json
                .parseToJsonElement(out!!)
                .toString()
        assertTrue(json.contains(""""user":"$owner""""), json)
        assertTrue(json.contains(""""model":"brainstorm-observer""""))
        assertTrue(json.contains(""""max_tokens":12000"""))
        assertTrue(json.contains(""""role":"user""""))
    }

    @Test
    fun aUserAlreadyInTheBodyIsReplacedByTheOwner() {
        val body = """{"model":"m","messages":[],"user":"someone-else"}"""
        val (_, out) =
            sent(
                Request
                    .Builder()
                    .url(
                        "https://fallback.example/v1/chat/completions",
                    ).post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build(),
            )
        assertTrue(out!!.contains(""""user":"$owner""""), out)
        assertFalse(out.contains("someone-else"))
    }

    @Test
    fun aGetOrANonJsonBodyPassesAsItIs() {
        val (method, body) = sent(Request.Builder().url("https://fallback.example/v1/models").build())
        assertEquals("GET", method)
        assertNull(body)
        val (_, text) =
            sent(
                Request
                    .Builder()
                    .url("https://fallback.example/x")
                    .post("plain".toRequestBody("text/plain".toMediaType()))
                    .build(),
            )
        assertEquals("plain", text)
        val (_, array) =
            sent(
                Request
                    .Builder()
                    .url("https://fallback.example/x")
                    .post("[1]".toRequestBody("application/json".toMediaType()))
                    .build(),
            )
        assertEquals("[1]", array)
    }

    private fun env(vararg pairs: Pair<String, String>) = ServiceConfig.fromEnv(mapOf(*pairs))

    @Test
    fun noFallbackUnlessConfigured() {
        assertNull(env().fallback)
    }

    @Test
    fun theFallbackFromTheEnvironment() {
        val f =
            env(
                "FALLBACK_URL" to "https://fallback.example/v1/",
                "FALLBACK_KEY" to "sk-fallback-secret-5150",
                "FALLBACK_MODEL" to "brainstorm-observer",
            ).fallback!!
        assertEquals("https://fallback.example/v1", f.key.url)
        assertEquals("sk-fallback-secret-5150", f.key.key)
        assertEquals("brainstorm-observer", f.model)
        assertEquals(FallbackWriter.DEFAULT_MAX_OUTPUT_TOKENS, f.maxOutputTokens)
        assertEquals(FallbackWriter.DEFAULT_PARALLELISM, f.parallelism)
        assertEquals("fallback.example", f.host)
        assertFalse(f.toString().contains("sk-fallback-secret-5150"))

        val tuned =
            env(
                "FALLBACK_URL" to "https://fallback.example/v1",
                "FALLBACK_KEY" to "k",
                "FALLBACK_MODEL" to "m",
                "FALLBACK_MAX_TOKENS" to "16000",
                "FALLBACK_PARALLELISM" to "3",
            ).fallback!!
        assertEquals(16_000L, tuned.maxOutputTokens)
        assertEquals(3, tuned.parallelism)
    }

    @Test
    fun aFallbackThatIsWrongStopsTheStartWithoutShowingTheKey() {
        val secret = "sk-fallback-secret-5150"
        val good = mapOf("FALLBACK_URL" to "https://fallback.example/v1", "FALLBACK_KEY" to secret, "FALLBACK_MODEL" to "m")
        for (bad in listOf(
            good - "FALLBACK_KEY",
            good - "FALLBACK_MODEL",
            good - "FALLBACK_URL",
            good + ("FALLBACK_URL" to "http://fallback.example/v1"),
            good + ("FALLBACK_URL" to "https://soundai.svc.cluster.local/v1"),
            good + ("FALLBACK_URL" to "https://10.0.0.5/v1"),
            good + ("FALLBACK_URL" to "https://user:pw@fallback.example/v1"),
            good + ("FALLBACK_KEY" to "sk with space"),
            good + ("FALLBACK_MAX_TOKENS" to "0"),
            good + ("FALLBACK_PARALLELISM" to "65"),
        )) {
            val e = assertFailsWith<IllegalArgumentException>(bad.toString()) { ServiceConfig.fromEnv(bad) }
            assertFalse(e.message.orEmpty().contains(secret), "the key is in the message")
            assertFalse(e.message.orEmpty().contains("sk with space"), "the key is in the message")
        }
    }
}
