// A one-off benchmark of the Observer's writer: two writers print the same frozen day through
// the engine's own print loop (plan, page, up to three repairs, the page checks), and every call
// is timed. Kept out of the engine (which follows Amethyst): to build it, copy it to
// generator/src/main/kotlin/com/nosfabrica/observer/bench/ and run `./gradlew :generator:installDist`,
// then `java -cp "generator/build/install/generator/lib/*" com.nosfabrica.observer.bench.BenchKt …`.
// Used for the Claude vs GetSoundAI comparison of 2026-12-08.
//
//   bench capture <hex> <runDir> [<until unix s>]   pull a day once and freeze it (default: until now)
//   bench print <runDir> <label> --writer openai --url <v1 root> --model <id>
//         [--key-env VAR] [--user <64-hex>] [--max-tokens-cap N] [--effort deep]
//   bench print <runDir> <label> --writer mailbox   each call waits for a file answer
//
// The loop below is FrontPagePress.print() from the prefix on, unchanged in what it sends and
// checks; only the writer, the frozen corpus and the timing are the bench's. Never logs a key.
package com.nosfabrica.observer.bench

import com.nosfabrica.observer.frontpage.AgentModel
import com.nosfabrica.observer.frontpage.ChatMessage
import com.nosfabrica.observer.frontpage.Corpus
import com.nosfabrica.observer.frontpage.DaySize
import com.nosfabrica.observer.frontpage.EditionContext
import com.nosfabrica.observer.frontpage.FRONT_PAGE_WINDOW_SECONDS
import com.nosfabrica.observer.frontpage.FrontPagePress
import com.nosfabrica.observer.frontpage.MAX_REPAIR_ROUNDS
import com.nosfabrica.observer.frontpage.PLAN_INSTRUCTION
import com.nosfabrica.observer.frontpage.PaperLinkSet
import com.nosfabrica.observer.frontpage.ProbeVerdict
import com.nosfabrica.observer.frontpage.Profile
import com.nosfabrica.observer.frontpage.StreamReader
import com.nosfabrica.observer.frontpage.WriteCall
import com.nosfabrica.observer.frontpage.WriterException
import com.nosfabrica.observer.frontpage.WriterFailure
import com.nosfabrica.observer.frontpage.WritingEffort
import com.nosfabrica.observer.frontpage.Written
import com.nosfabrica.observer.frontpage.approxTokens
import com.nosfabrica.observer.frontpage.assemble
import com.nosfabrica.observer.frontpage.chatRequestBody
import com.nosfabrica.observer.frontpage.corpusPrefix
import com.nosfabrica.observer.frontpage.digest
import com.nosfabrica.observer.frontpage.editionHeader
import com.nosfabrica.observer.frontpage.extractDocument
import com.nosfabrica.observer.frontpage.fullBlock
import com.nosfabrica.observer.frontpage.insertHouseCss
import com.nosfabrica.observer.frontpage.keptInDigest
import com.nosfabrica.observer.frontpage.outputTokenLimit
import com.nosfabrica.observer.frontpage.paperBoundary
import com.nosfabrica.observer.frontpage.parsePlan
import com.nosfabrica.observer.frontpage.planTokenLimit
import com.nosfabrica.observer.frontpage.readModels
import com.nosfabrica.observer.frontpage.repairMessage
import com.nosfabrica.observer.frontpage.systemPrompt
import com.nosfabrica.observer.frontpage.writeMessage
import com.vitorpamplona.quartz.nip01Core.core.Event
import com.vitorpamplona.quartz.nip01Core.relay.client.NostrClient
import com.vitorpamplona.quartz.nip01Core.relay.normalizer.RelayUrlNormalizer
import com.vitorpamplona.quartz.nip01Core.relay.sockets.okhttp.BasicOkHttpWebSocket
import com.vitorpamplona.quartz.utils.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

private const val RELAY = "wss://search.brainstorm.world"
private val FLOOR = com.nosfabrica.observer.frontpage.DEFAULT_TRUST_FLOOR
val BRAINSTORM_LINKS = PaperLinkSet("https://brainstorm.world/e/", "https://brainstorm.world/p/")
private const val READER_NAME = "Brainstorm"
private val pretty = Json { prettyPrint = true }

fun main(args: Array<String>) {
    when (args.firstOrNull()) {
        "capture" -> capture(args.getOrNull(1) ?: usage(), File(args.getOrNull(2) ?: usage()), args.getOrNull(3)?.toLong())
        "print" -> print(File(args.getOrNull(1) ?: usage()), args.getOrNull(2) ?: usage(), args.drop(3))
        else -> usage()
    }
    exitProcess(0)
}

private fun usage(): Nothing {
    System.err.println("bench capture <hex> <runDir> | bench print <runDir> <label> --writer openai|mailbox [...]")
    exitProcess(2)
}

// --- the frozen day -------------------------------------------------------------

private fun capture(
    observer: String,
    dir: File,
    untilAt: Long?,
) {
    val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    val client = NostrClient(BasicOkHttpWebSocket.Builder { OkHttpClient() }, scope)
    val relay = RelayUrlNormalizer.normalizeOrNull(RELAY)!!
    val press =
        FrontPagePress(
            client,
            relay,
            paperBoundary()!!,
            { _, _ -> throw WriterException(WriterFailure.UNSUPPORTED) },
            floor = FLOOR,
            links = BRAINSTORM_LINKS,
        )
    try {
        runBlocking {
            val until = untilAt ?: TimeUtils.now()
            check(press.probe(observer, until - FRONT_PAGE_WINDOW_SECONDS) == ProbeVerdict.READY) { "ranking not projected" }
            val corpus = press.pull(observer, until)
            dir.mkdirs()
            val json =
                buildJsonObject {
                    put("observer", corpus.observer)
                    put("relay", corpus.relay)
                    put("floor", corpus.floor)
                    put("since", corpus.since)
                    put("until", corpus.until)
                    put("desks", JsonObject(corpus.desks.mapValues { (_, evs) -> events(evs) }))
                    put("control", events(corpus.control))
                    put(
                        "profiles",
                        JsonObject(
                            corpus.profiles.mapValues { (_, p) ->
                                buildJsonObject {
                                    put("name", p.name)
                                    put("nip05", p.nip05)
                                }
                            },
                        ),
                    )
                }
            File(dir, "corpus.json").writeText(json.toString())
            val again = load(dir)
            check(digest(again) == digest(corpus)) { "the frozen corpus doesn't give the same digest" }
            File(dir, "digest.md").writeText(digest(corpus))
            println("captured ${corpus.events.size} posts, ${corpus.art.size} pictures, code ${corpus.code} -> ${dir.path}")
        }
    } finally {
        client.disconnect()
        scope.cancel()
    }
}

private fun events(list: List<Event>) = JsonArray(list.map { Json.parseToJsonElement(it.toJson()) })

fun load(dir: File): Corpus {
    val j = Json.parseToJsonElement(File(dir, "corpus.json").readText()).jsonObject

    fun evs(a: JsonElement) = a.jsonArray.map { Event.fromJson(it.toString()) }
    return assemble(
        observer = j["observer"]!!.jsonPrimitive.content,
        relay = j["relay"]!!.jsonPrimitive.content,
        floor = j["floor"]!!.jsonPrimitive.int,
        since = j["since"]!!.jsonPrimitive.long,
        until = j["until"]!!.jsonPrimitive.long,
        desks = j["desks"]!!.jsonObject.mapValues { (_, v) -> evs(v) },
        control = evs(j["control"]!!),
        profiles =
            j["profiles"]!!.jsonObject.mapValues { (_, v) ->
                Profile(v.jsonObject["name"]?.jsonPrimitive?.contentOrNull, v.jsonObject["nip05"]?.jsonPrimitive?.contentOrNull)
            },
        links = BRAINSTORM_LINKS,
    )
}

// --- one call, timed --------------------------------------------------------------

class CallRecord(
    val n: Int,
    val purpose: String,
    val round: Int,
    val promptChars: Int,
    val maxTokens: Int?,
) {
    var startMs = 0L
    var firstByteMs: Long? = null
    var endMs = 0L
    var outChars = 0
    var promptTokens: Long? = null
    var completionTokens: Long? = null
    var error: String? = null

    fun toJson() =
        buildJsonObject {
            put("n", n)
            put("purpose", purpose)
            put("round", round)
            put("promptChars", promptChars)
            put("promptTokensEstimate", approxTokens(promptChars))
            put("maxTokens", maxTokens)
            put("seconds", (endMs - startMs) / 1000.0)
            put("firstByteSeconds", firstByteMs?.let { (it - startMs) / 1000.0 })
            put("outChars", outChars)
            put("promptTokens", promptTokens)
            put("completionTokens", completionTokens)
            val gen = (endMs - (firstByteMs ?: startMs)) / 1000.0
            put("completionTokensPerSecond", completionTokens?.takeIf { gen > 0 }?.let { Math.round(it / gen * 10) / 10.0 })
            put("error", error)
        }
}

interface Writer {
    val describe: JsonObject

    fun maxTokens(
        purpose: WriteCall.Purpose,
        promptChars: Int,
    ): Int?

    fun write(
        messages: List<ChatMessage>,
        record: CallRecord,
    ): Written
}

/** Any OpenAI Chat Completions endpoint, streamed, the way the engine's writers send it. */
class OpenAiWriter(
    private val url: String,
    private val model: String,
    private val key: String?,
    private val user: String?,
    private val cap: Int?,
    private val effort: WritingEffort,
) : Writer {
    private val http =
        OkHttpClient
            .Builder()
            .readTimeout(10, TimeUnit.MINUTES)
            .callTimeout(30, TimeUnit.MINUTES)
            .build()
    private val listed: AgentModel? =
        runCatching {
            val req =
                Request
                    .Builder()
                    .url("$url/models")
                    .apply { key?.let { header("Authorization", "Bearer $it") } }
                    .build()
            http.newCall(req).execute().use { r ->
                if (r.isSuccessful) readModels(r.body.string()).firstOrNull { it.id == model } else null
            }
        }.getOrNull()

    override val describe =
        buildJsonObject {
            put("writer", "openai")
            put("url", url)
            put("model", model)
            put("sendsUser", user != null)
            put("maxTokensCap", cap)
            put("effort", effort.name)
            put("listedMaxOutput", listed?.maxOutputTokens)
            put("listedContext", listed?.contextLength)
        }

    override fun maxTokens(
        purpose: WriteCall.Purpose,
        promptChars: Int,
    ): Int {
        val engine = if (purpose == WriteCall.Purpose.PLAN) planTokenLimit(listed) else outputTokenLimit(listed, approxTokens(promptChars))
        return cap?.let { minOf(it, engine) } ?: engine
    }

    override fun write(
        messages: List<ChatMessage>,
        record: CallRecord,
    ): Written {
        var body = Json.parseToJsonElement(chatRequestBody(url, model, messages, true, record.maxTokens, effort)).jsonObject
        if (user != null) body = JsonObject(body + ("user" to JsonPrimitive(user)))
        val req =
            Request
                .Builder()
                .url("$url/chat/completions")
                .apply { key?.let { header("Authorization", "Bearer $it") } }
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw WriterException(WriterFailure.HTTP, r.code, r.body.string().take(300))
            val reader = StreamReader { }
            val source = r.body.source()
            while (true) {
                val line = source.readUtf8Line() ?: break
                if (line.isBlank()) continue
                if (record.firstByteMs == null) record.firstByteMs = System.currentTimeMillis()
                if (reader.read(line)) break
            }
            return reader.finish()
        }
    }
}

/** Each call is written to <run>/<label>/mailbox/call-N.*; the answer is call-N.response.txt. */
class MailboxWriter(
    private val box: File,
) : Writer {
    override val describe = buildJsonObject { put("writer", "mailbox") }

    override fun maxTokens(
        purpose: WriteCall.Purpose,
        promptChars: Int,
    ): Int? = null

    override fun write(
        messages: List<ChatMessage>,
        record: CallRecord,
    ): Written {
        box.mkdirs()
        val stem = "call-${record.n}"
        File(box, "$stem.messages.md").writeText(
            messages.joinToString("\n\n") { "<<<<<<<<<< ${it.role.uppercase()} MESSAGE >>>>>>>>>>\n${it.text}" } +
                "\n\n<<<<<<<<<< END OF MESSAGES >>>>>>>>>>\n",
        )
        val answer = File(box, "$stem.response.txt")
        val done = File(box, "$stem.done")
        println("WAITING ${File(box, "$stem.messages.md").path} (${record.purpose} round ${record.round})")
        System.out.flush()
        while (!done.exists()) Thread.sleep(2_000)
        record.firstByteMs = done.lastModified()
        return Written(answer.readText(), null)
    }
}

// --- the print: FrontPagePress.print() from the prefix on -----------------------------

private fun print(
    dir: File,
    label: String,
    flags: List<String>,
) {
    fun value(name: String) = flags.indexOf(name).takeIf { it >= 0 }?.let { flags.getOrNull(it + 1) }
    val out = File(dir, label).apply { mkdirs() }
    val effort = if (value("--effort") == "deep") WritingEffort.DEEP else WritingEffort.STANDARD
    val writer: Writer =
        when (value("--writer")) {
            "openai" ->
                OpenAiWriter(
                    url = value("--url")!!.trimEnd('/'),
                    model = value("--model")!!,
                    key = value("--key-env")?.let { System.getenv(it) ?: error("$it is not set") },
                    user = value("--user"),
                    cap = value("--max-tokens-cap")?.toInt(),
                    effort = effort,
                )
            "mailbox" -> MailboxWriter(File(out, "mailbox"))
            else -> usage()
        }

    val corpus = load(dir)
    val context = EditionContext()
    val boundary = paperBoundary()!!
    val digest = digest(corpus, clock = context.clock)
    val size = DaySize(corpus.events.size, corpus.events.mapTo(HashSet()) { it.pubKey }.size, keptInDigest(corpus))
    val prefix = corpusPrefix(digest, editionHeader(READER_NAME, null, context, corpus, size))
    val system = ChatMessage("system", systemPrompt())

    val calls = mutableListOf<CallRecord>()
    val rounds = JsonArray(emptyList()).toMutableList()
    val started = System.currentTimeMillis()

    fun call(
        messages: List<ChatMessage>,
        purpose: WriteCall.Purpose,
        round: Int,
    ): Written {
        val chars = messages.sumOf { it.text.length }
        val record = CallRecord(calls.size + 1, purpose.name, round, chars, writer.maxTokens(purpose, chars))
        calls += record
        record.startMs = System.currentTimeMillis()
        try {
            val written = writer.write(messages, record)
            record.outChars = written.text.length
            record.promptTokens = written.usage?.promptTokens
            record.completionTokens = written.usage?.completionTokens
            File(out, "call-${record.n}-${purpose.name.lowercase()}-r$round.txt").writeText(written.text)
            return written
        } catch (e: WriterException) {
            record.error = "${e.failure} ${e.status ?: ""} ${e.providerSaid}".trim()
            throw e
        } finally {
            record.endMs = System.currentTimeMillis()
        }
    }

    var outcome = "REFUSED"
    var planned = false
    var headline: String? = null
    var quotes = 0
    try {
        // Pass 1: the plan.
        val plan =
            try {
                parsePlan(call(listOf(system, ChatMessage("user", "\n\n" + PLAN_INSTRUCTION, prefix)), WriteCall.Purpose.PLAN, 1).text)
            } catch (e: WriterException) {
                null
            }
        planned = plan != null
        val full = plan?.let { fullBlock(corpus, it.full, context.clock) }

        // Pass 2: the page and its repairs.
        val first = listOf(system, ChatMessage("user", "\n\n" + writeMessage(plan, full), prefix))
        var messages = first
        for (round in 1..1 + MAX_REPAIR_ROUNDS) {
            val page = extractDocument(call(messages, WriteCall.Purpose.PAGE, round).text)
            if (page.isBlank()) throw WriterException(WriterFailure.EMPTY)
            val checked = boundary.resolveAndCheck(insertHouseCss(page), corpus)
            rounds +=
                buildJsonObject {
                    put("round", round)
                    put("violations", checked.violations.size)
                    put(
                        "byKind",
                        JsonObject(
                            checked.violations
                                .groupingBy { it.kind.name }
                                .eachCount()
                                .mapValues { JsonPrimitive(it.value) },
                        ),
                    )
                    put(
                        "list",
                        buildJsonArray {
                            checked.violations.forEach { v ->
                                add(
                                    buildJsonObject {
                                        put("kind", v.kind.name)
                                        put("detail", v.detail)
                                        put("excerpt", v.excerpt.take(200))
                                    },
                                )
                            }
                        },
                    )
                    put("quotes", checked.quotes)
                    put("resolveChanges", checked.changes.size)
                }
            File(out, "page-r$round.html").writeText(checked.html)
            if (checked.violations.isEmpty()) {
                outcome = "PRINTED"
                headline = checked.headline
                quotes = checked.quotes
                File(out, "final.html").writeText(checked.html)
                break
            }
            if (round == 1 + MAX_REPAIR_ROUNDS) break
            messages = first + ChatMessage("assistant", page) + ChatMessage("user", repairMessage(checked.violations))
        }
    } catch (e: WriterException) {
        outcome = "WRITER_FAILED ${e.failure} ${e.status ?: ""}".trim()
    }
    val seconds = (System.currentTimeMillis() - started) / 1000.0
    val summary =
        buildJsonObject {
            put("label", label)
            put("writer", writer.describe)
            put("corpusCode", corpus.code)
            put("posts", corpus.events.size)
            put("pictures", corpus.art.size)
            put("digestChars", digest.length)
            put("outcome", outcome)
            put("planned", planned)
            put("pageRounds", rounds.size)
            put("headline", headline)
            put("quotes", quotes)
            put("seconds", seconds)
            put("withinServiceTimeout438s", seconds <= 438)
            put("promptTokens", calls.mapNotNull { it.promptTokens }.takeIf { it.isNotEmpty() }?.sum())
            put("completionTokens", calls.mapNotNull { it.completionTokens }.takeIf { it.isNotEmpty() }?.sum())
            put("calls", JsonArray(calls.map { it.toJson() }))
            put("rounds", JsonArray(rounds))
        }
    File(out, "summary.json").writeText(pretty.encodeToString(JsonElement.serializer(), summary))
    println("$label: $outcome in ${seconds}s, ${calls.size} calls, ${rounds.size} page rounds -> ${out.path}/summary.json")
}

@Suppress("unused")
private val keepNull = JsonNull
