package com.nosfabrica.observer.service

import com.nosfabrica.observer.frontpage.PrintResult
import com.nosfabrica.observer.frontpage.WriterException
import com.nosfabrica.observer.frontpage.WriterFailure
import com.nosfabrica.observer.frontpage.WritingEffort
import com.nosfabrica.observer.service.state.MemoryRunStore
import com.nosfabrica.observer.service.testing.capturingLogs
import com.vitorpamplona.quartz.nip01Core.core.HexKey
import com.vitorpamplona.quartz.nip5aStaticWebsites.observer.ObserverParams
import com.vitorpamplona.quartz.nipFAAgentKeys.tags.AgentKeyTag
import com.vitorpamplona.quartz.nipFBScheduledTasks.ScheduledTask
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Brainstorm's fallback writer: only for an owner with no AI model at all, never in place of a
 * key that is there or that failed; one edition a day; a full or down endpoint tried again later.
 */
class FallbackRunnerTest : RunnerWorld() {
    private val fallback = FallbackWriter(AgentKeyTag("sk-fallback-secret-5150", "https://fallback.example/v1"), "brainstorm-observer")

    private val withFallback = runnerWith(fallback = fallback)

    /** An owner with no model: the Assistant's list is empty, the owner has none, the schedule names no key. */
    private suspend fun noModel(of: ScheduledTask = task(model = null, key = null)) {
        world(keys = emptyList())
        schedule(of)
    }

    @Test
    fun anOwnerWithNoModelPrintsWithTheFallbackAsThemselves() =
        runTest {
            noModel()
            assertEquals(RunOutcome.PRINTED, withFallback.run(owner.pubKey))
            val (key, model, _) = printer.calls.single()
            assertEquals(fallback.key, key)
            assertEquals("brainstorm-observer", model)
            val options = printer.options.single()
            // The endpoint's `user` is the owner; its cap is the output limit; Standard effort.
            assertEquals(owner.pubKey, options.endUser)
            assertEquals(FallbackWriter.DEFAULT_MAX_OUTPUT_TOKENS, options.listed?.maxOutputTokens)
            assertEquals(WritingEffort.STANDARD, options.effort)
            assertTrue(relays.published.isNotEmpty(), "the Assistant's site went out")
        }

    @Test
    fun deepIsNotAskedOfTheFallback() =
        runTest {
            noModel(ObserverParams.withDeep(task(model = null, key = null), true))
            assertEquals(RunOutcome.PRINTED, withFallback.run(owner.pubKey))
            assertEquals(WritingEffort.STANDARD, printer.options.single().effort)
        }

    @Test
    fun aModelParamAloneStillGetsTheFallbackItsModelIsNotAsked() =
        runTest {
            noModel(task(model = "anthropic/claude-sonnet-4.5", key = null))
            assertEquals(RunOutcome.PRINTED, withFallback.run(owner.pubKey))
            assertEquals("brainstorm-observer", printer.calls.single().second)
        }

    @Test
    fun withoutAFallbackAnOwnerWithNoModelIsNoKeyAsBefore() =
        runTest {
            noModel()
            assertEquals(RunOutcome.NO_KEY, runner.run(owner.pubKey))
            assertTrue(printer.calls.isEmpty())
        }

    @Test
    fun theOwnersOwnKeyAlwaysWins() =
        runTest {
            world()
            schedule(task(model = null, key = null))
            assertEquals(RunOutcome.PRINTED, withFallback.run(owner.pubKey))
            assertEquals(openRouter, printer.calls.single().first)
            assertNull(printer.options.single().endUser, "the owner's own provider gets no `user` field")
        }

    @Test
    fun aKeyThatFailsIsNeverReplacedByTheFallback() =
        runTest {
            world()
            schedule()
            printer.result = FakePrinter.failing(WriterException(WriterFailure.RATE_LIMITED, 429))
            assertEquals(RunOutcome.WRITER_FAILED, withFallback.run(owner.pubKey))
            assertEquals(listOf(secondOpenRouter), printer.calls.map { it.first })
        }

    @Test
    fun aNamedKeyTheAssistantLacksIsNoKeyNotTheFallback() =
        runTest {
            noModel(task(model = null, key = AgentKeyTag("sk-other-9999", "https://api.example.com/v1")))
            assertEquals(RunOutcome.NO_KEY, withFallback.run(owner.pubKey))
            assertTrue(printer.calls.isEmpty())
        }

    @Test
    fun anOwnerWithAKeyListOfTheirOwnHasAModelAndIsNotPrintedOnBrainstormsAccount() =
        runTest {
            noModel()
            relays.put(ownerRelay, agentKeyList(owner, listOf(anthropic), createdAt = 1))
            assertEquals(RunOutcome.NO_KEY, withFallback.run(owner.pubKey))
            assertTrue(printer.calls.isEmpty())
        }

    @Test
    fun theFallbackPrintsOnlyOneEditionADay() =
        runTest {
            noModel()
            // A run six hours earlier (a schedule with two mornings a day, or one moved): not again today.
            runs.claim(ObserverRunner.TASK, owner.pubKey, six - 6 * 3_600)
            runs.end(ObserverRunner.TASK, owner.pubKey, six - 6 * 3_600, RunOutcome.PRINTED.name)
            assertEquals(RunOutcome.FALLBACK_USED, withFallback.run(owner.pubKey))
            assertTrue(printer.calls.isEmpty())
        }

    @Test
    fun yesterdaysEditionLeavesThisMorningToTheFallback() =
        runTest {
            noModel()
            runs.claim(ObserverRunner.TASK, owner.pubKey, six - 86_400)
            runs.end(ObserverRunner.TASK, owner.pubKey, six - 86_400, RunOutcome.PRINTED.name)
            assertEquals(RunOutcome.PRINTED, withFallback.run(owner.pubKey))
        }

    @Test
    fun theFallbackDownBeforeItAnswersIsTriedAgainLaterInTheMorning() =
        runTest {
            noModel()
            printer.result = FakePrinter.failing(WriterException(WriterFailure.UNREACHABLE, null))
            assertEquals(RunOutcome.FALLBACK_UNAVAILABLE, withFallback.run(owner.pubKey))
            // Nothing was written: the claim is forgotten.
            assertNull(runs.find(ObserverRunner.TASK, owner.pubKey, six))
            // A wake a minute later is settled, and prints nothing.
            clock += 60
            assertEquals(RunOutcome.FALLBACK_UNAVAILABLE, withFallback.run(owner.pubKey))
            assertEquals(1, printer.calls.size)
            // Past the retry: printed.
            clock += ObserverRunner.FALLBACK_RETRY_SECONDS
            printer.result = { _, _ -> FakePrinter.printed() }
            assertEquals(RunOutcome.PRINTED, withFallback.run(owner.pubKey))
            assertEquals(2, printer.calls.size)
        }

    @Test
    fun theFallbackFullIsTriedAgainLikeDown() =
        runTest {
            noModel()
            printer.result = FakePrinter.failing(WriterException(WriterFailure.RATE_LIMITED, 429))
            assertEquals(RunOutcome.FALLBACK_UNAVAILABLE, withFallback.run(owner.pubKey))
            assertNull(runs.find(ObserverRunner.TASK, owner.pubKey, six))
        }

    /** A schedule whose `key` param names Brainstorm AI, as Brainstorm-UI writes it: the reserved URL alone. */
    private fun namingBrainstormAi(url: String = FallbackWriter.NAMED_URL) = task(model = null, key = null).withParam("key", listOf(url))

    @Test
    fun aScheduleThatNamesBrainstormAiPrintsWithItOverTheAssistantsKeys() =
        runTest {
            world()
            schedule(namingBrainstormAi())
            assertEquals(RunOutcome.PRINTED, withFallback.run(owner.pubKey))
            assertEquals(fallback.key, printer.calls.single().first)
            assertEquals(owner.pubKey, printer.options.single().endUser)
        }

    @Test
    fun namedItPrintsForAnOwnerWithAKeyListOfTheirOwn() =
        runTest {
            noModel(namingBrainstormAi("${FallbackWriter.NAMED_URL}/ "))
            relays.put(ownerRelay, agentKeyList(owner, listOf(anthropic), createdAt = 1))
            assertEquals(RunOutcome.PRINTED, withFallback.run(owner.pubKey))
            assertEquals(fallback.key, printer.calls.single().first)
        }

    @Test
    fun namedWhereThereIsNoFallbackItIsNoKeyAndNeverAnotherKey() =
        runTest {
            world()
            schedule(namingBrainstormAi())
            assertEquals(RunOutcome.NO_KEY, runner.run(owner.pubKey))
            assertTrue(printer.calls.isEmpty(), "the Assistant's own keys are never used in its place")
        }

    @Test
    fun namedItStillPrintsOneEditionADay() =
        runTest {
            world()
            schedule(namingBrainstormAi())
            runs.claim(ObserverRunner.TASK, owner.pubKey, six - 6 * 3_600)
            runs.end(ObserverRunner.TASK, owner.pubKey, six - 6 * 3_600, RunOutcome.PRINTED.name)
            assertEquals(RunOutcome.FALLBACK_USED, withFallback.run(owner.pubKey))
            assertTrue(printer.calls.isEmpty())
        }

    @Test
    fun anotherUrlOnBrainstormsHostIsAnEndpointNotTheName() =
        runTest {
            noModel(task(model = null, key = AgentKeyTag("sk-x-1234", "https://brainstorm.world/ai/v1")))
            assertEquals(RunOutcome.NO_KEY, withFallback.run(owner.pubKey))
            assertTrue(printer.calls.isEmpty())
        }

    private fun refused(
        reason: String,
        status: Int = 429,
        retryAfter: Long? = null,
        answered: Boolean = false,
    ): (AgentKeyTag, String) -> PrintResult =
        { _, _ ->
            throw GatewayRefusedException(
                GatewayRefusal(reason, status, retryAfter),
                WriterException(WriterFailure.RATE_LIMITED, status),
                answered,
            )
        }

    @Test
    fun anOwnerOverTheirLimitWaitsForTheGatewaysRetryAfterAndNothingIsWritten() =
        runTest {
            noModel()
            printer.result = refused(GatewayRefusal.QUOTA, retryAfter = 7_200)
            assertEquals(RunOutcome.AI_QUOTA, withFallback.run(owner.pubKey))
            assertNull(runs.find(ObserverRunner.TASK, owner.pubKey, six), "nothing was spent: the claim is forgotten")
            // Past the fallback's own 15 minutes but before the gateway's two hours: still settled, no call.
            clock += ObserverRunner.FALLBACK_RETRY_SECONDS + 60
            assertEquals(RunOutcome.AI_QUOTA, withFallback.run(owner.pubKey))
            assertEquals(1, printer.calls.size)
            // Past it: printed.
            clock += 7_200
            printer.result = { _, _ -> FakePrinter.printed() }
            assertEquals(RunOutcome.PRINTED, withFallback.run(owner.pubKey))
            assertEquals(2, printer.calls.size)
        }

    @Test
    fun aRetryAfterShorterThanTheFallbacksOwnIsWaitedAsLongAsThat() =
        runTest {
            noModel()
            printer.result = refused(GatewayRefusal.QUOTA, retryAfter = 5)
            assertEquals(RunOutcome.AI_QUOTA, withFallback.run(owner.pubKey))
            clock += 60
            assertEquals(RunOutcome.AI_QUOTA, withFallback.run(owner.pubKey))
            assertEquals(1, printer.calls.size)
        }

    @Test
    fun aPolicyWithNoRetryAfterWaitsForTheNextOccurrence() =
        runTest {
            noModel()
            // A Policy that allows no AI: the gateway sends no Retry-After.
            printer.result = refused(GatewayRefusal.QUOTA)
            assertEquals(RunOutcome.AI_QUOTA, withFallback.run(owner.pubKey))
            clock += 12 * 3_600
            assertEquals(RunOutcome.AI_QUOTA, withFallback.run(owner.pubKey))
            assertEquals(1, printer.calls.size)
        }

    @Test
    fun aKeyAddedWhileOverTheLimitIsUsedAtOnce() =
        runTest {
            noModel()
            printer.result = refused(GatewayRefusal.QUOTA)
            assertEquals(RunOutcome.AI_QUOTA, withFallback.run(owner.pubKey))
            relays.put(assistantRelay, agentKeyList(assistant, listOf(openRouter), createdAt = 3))
            printer.result = { _, _ -> FakePrinter.printed() }
            assertEquals(RunOutcome.PRINTED, withFallback.run(owner.pubKey))
            assertEquals(openRouter, printer.calls.last().first)
        }

    @Test
    fun overTheLimitAfterThePlanWasAnsweredEndsTheRun() =
        runTest {
            noModel()
            printer.result = refused(GatewayRefusal.QUOTA, retryAfter = 60, answered = true)
            assertEquals(RunOutcome.AI_QUOTA, withFallback.run(owner.pubKey))
            // The plan may have been billed: ended, never printed again on its own.
            assertEquals(RunOutcome.AI_QUOTA.name, runs.find(ObserverRunner.TASK, owner.pubKey, six)?.outcome)
            // Its row answers for the morning, past the gateway's Retry-After too.
            clock += 3_600
            assertEquals(RunOutcome.ATTEMPTED, withFallback.run(owner.pubKey))
            assertEquals(1, printer.calls.size)
        }

    @Test
    fun theGatewaysOtherRefusalsAreTheFallbackDownOrFull() =
        runTest {
            noModel()
            for ((status, reason) in listOf(503 to "ai-usage-unavailable", 429 to "ai-gateway-busy", 502 to "soundai-unreachable")) {
                val runs = MemoryRunStore()
                printer.result = refused(reason, status)
                assertEquals(RunOutcome.FALLBACK_UNAVAILABLE, runnerWith(runs = runs, fallback = fallback).run(owner.pubKey), reason)
                assertNull(runs.find(ObserverRunner.TASK, owner.pubKey, six))
            }
        }

    @Test
    fun aFallbackRunThatFailedAfterAnAnswerIsEndedAndNotRunAgain() =
        runTest {
            noModel()
            printer.result = { _, _ -> throw AfterAnswerException(WriterException(WriterFailure.CUT_OFF, null)) }
            assertEquals(RunOutcome.WRITER_FAILED, withFallback.run(owner.pubKey))
            assertEquals(RunOutcome.ATTEMPTED, runnerWith(fallback = fallback).run(owner.pubKey))
            assertEquals(1, printer.calls.size)
        }

    @Test
    fun aFullProcessTellsTheWakeToComeBackAndWritesNoRow() =
        runTest {
            noModel()
            secondOwner()
            // The stranger's Assistant lost its key: a newer, empty list.
            relays.put(assistantRelay, agentKeyList(strangersAssistant, emptyList(), createdAt = 2))
            val held = HeldPrinter()
            val runner = runnerWith(printer = held, fallback = fallback)
            val first = async { runner.run(owner.pubKey) }
            held.started.await()
            assertEquals(RunOutcome.FALLBACK_BUSY, runner.run(stranger.pubKey))
            assertNull(runs.find(ObserverRunner.TASK, stranger.pubKey, six))
            held.release.complete(Unit)
            assertEquals(RunOutcome.PRINTED, first.await())
            // The slot is free again.
            assertEquals(RunOutcome.PRINTED, runner.run(stranger.pubKey))
            assertEquals(listOf(owner.pubKey, stranger.pubKey), held.owners)
        }

    @Test
    fun theFallbacksKeyIsNeverLogged() =
        runTest {
            noModel()
            val (_, printedLogs) = capturingLogs { withFallback.run(owner.pubKey) }
            printer.result = FakePrinter.failing(WriterException(WriterFailure.REJECTED, 401, "invalid key ${fallback.key.key}"))
            relays.held[assistantRelay]!!.removeAll { it.kind == 35128 }
            val (_, failedLogs) = capturingLogs { runnerWith(runs = MemoryRunStore(), fallback = fallback).run(owner.pubKey) }
            for (logs in listOf(printedLogs, failedLogs)) {
                assertTrue(logs.contains(owner.pubKey))
                assertFalse(logs.contains(fallback.key.key), "the fallback's key reached the log")
            }
            assertTrue(failedLogs.contains("FALLBACK_UNAVAILABLE"), failedLogs)
            assertFalse(fallback.toString().contains(fallback.key.key))
        }

    /** A printer whose first print waits for [release]: a slot held while a second owner asks. */
    private class HeldPrinter : PaperPrinter {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val owners = mutableListOf<HexKey>()

        override suspend fun print(
            key: AgentKeyTag,
            model: String,
            owner: HexKey,
            readerName: String,
            options: PrintOptions,
        ): PrintResult {
            owners += owner
            if (owners.size == 1) {
                started.complete(Unit)
                release.await()
            }
            return FakePrinter.printed()
        }
    }
}
