package app.cribbagecoach.coach

import app.cribbagecoach.ai.DiscardAnalyzer
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CoachTest {

    @Test
    fun `discard hints are legal and following them is best`() {
        discardPositions(DISCARDS, Random(1)).forEach { view ->
            val hint = Coach.discardHint(view)
            assertTrue(hint.cards.size == 2 && view.hand.containsAll(hint.cards), "$hint for $view")
            assertReadable(hint.title, hint.text)
            assertEquals(Verdict.BEST, Coach.discardFeedback(view, hint.cards.toList()).verdict)
        }
    }

    @Test
    fun `play hints are legal and following them is best`() {
        playPositions(PLAYS, Random(2)).toList().parallelStream().forEach { view ->
            val hint = Coach.playHint(view)
            assertTrue(hint.cards.single() in view.playable, "$hint for $view")
            assertReadable(hint.title, hint.text)
            assertEquals(Verdict.BEST, Coach.playFeedback(view, hint.cards.single()).verdict)
        }
    }

    @Test
    fun `corrections to a discard name a better one`() {
        discardPositions(DISCARDS, Random(3)).forEach { view ->
            val nets = DiscardAnalyzer.analyze(view.hand, view.isDealer).associate { it.toss.toSet() to it.net }
            val feedback = Coach.discardFeedback(view, view.hand.take(2))
            assertReadable(feedback.title, feedback.text)
            assertSpeaksOfThePast(feedback)
            when (feedback.verdict) {
                Verdict.BEST -> assertTrue(feedback.better.isEmpty())
                else -> {
                    assertTrue(nets.getValue(feedback.better) > nets.getValue(view.hand.take(2).toSet()))
                    assertTrue(feedback.text.endsWith(" on average."), feedback.text)
                }
            }
        }
    }

    @Test
    fun `corrections to a play name a card of another rank that could be played`() {
        playPositions(PLAYS, Random(4)).toList().parallelStream().forEach { view ->
            val played = view.playable.last()
            val feedback = Coach.playFeedback(view, played)
            assertReadable(feedback.title, feedback.text)
            assertSpeaksOfThePast(feedback)
            when (feedback.verdict) {
                Verdict.BEST -> assertTrue(feedback.better.isEmpty())
                else -> {
                    assertTrue(feedback.better.single().let { it in view.playable && it.rank != played.rank })
                    val ending = Regex("(worse on average|wins the game|games in 100)\\.$")
                    assertTrue(ending.containsMatchIn(feedback.text), feedback.text)
                }
            }
        }
    }

    /** The next choice is made with such a comment in sight, and the better card may still be in hand. */
    private fun assertSpeaksOfThePast(feedback: Feedback) {
        if (feedback.verdict != Verdict.FINE) return
        assertTrue(feedback.title.endsWith(" was slightly better"), feedback.title)
    }

    private companion object {
        const val DISCARDS = 3_000
        const val PLAYS = 2_000
    }
}
