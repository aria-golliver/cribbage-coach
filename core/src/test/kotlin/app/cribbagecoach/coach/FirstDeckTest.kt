package app.cribbagecoach.coach

import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.ai.Level
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameEvent
import app.cribbagecoach.rules.PegKind
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.ShowKind
import app.cribbagecoach.rules.ShowTurn
import app.cribbagecoach.rules.Step
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The guided first hand, played by someone who follows every hint. */
class FirstDeckTest {
    private val hand = playHand(computerPlayers(Random(1)))
    private val events = hand.flatMap { it.events }

    private fun playHand(computer: Players): List<Step> {
        val engine = GameEngine(Random(1))
        return engine.stepsFrom(engine.newGame(Guide.firstDealer, Guide.firstDeck), HintFollower, computer)
            .takeWhile { it.state.dealer == Guide.firstDealer }
            .toList()
    }

    private fun peggedByLearner(hand: List<Step>): List<PegKind> = hand
        .flatMap { it.events }
        .filterIsInstance<GameEvent.Pegged>()
        .filter { it.seat == Seat.YOU }
        .flatMap { event -> event.items.map { it.kind } }

    @Test
    fun `the computer deals from a full deck`() {
        assertEquals(Seat.COMPUTER, Guide.firstDealer)
        assertEquals(FullDeck.toSet(), Guide.firstDeck.toSet())
        assertEquals(FullDeck.size, Guide.firstDeck.size)
    }

    @Test
    fun `the discard is easy`() {
        val (best, next) = DiscardAnalyzer.analyze(hand.first().state.hands.you, isDealer = false)
        assertTrue(best.net - next.net >= 1.5, "$best\n$next")
    }

    @Test
    fun `the learner makes fifteen and three in a row in the play`() {
        val pegged = peggedByLearner(hand)
        assertTrue(PegKind.FIFTEEN in pegged && PegKind.PAIR_ROYAL in pegged, "$pegged")
    }

    @Test
    fun `the lesson survives an easy computer that lays its cards in any order`() {
        val hands = List(60) { seed -> playHand(computerPlayers(Random(seed), Level.EASY)) }
        hands.forEach { hand ->
            assertTrue(PegKind.FIFTEEN in peggedByLearner(hand))
            val notes = hand.mapNotNull { Guide.noteFor(it.state)?.id }
            assertTrue(notes.containsAll(listOf("lead", "second-card", "go", "restart")), "$notes")
        }
        val withThreeInARow = hands.count { PegKind.PAIR_ROYAL in peggedByLearner(it) }
        assertTrue(withThreeInARow > hands.size / 2, "$withThreeInARow")
    }

    @Test
    fun `the cards the learner tosses do the computer no good`() {
        assertEquals(0, hand.last().state.shownHand(ShowTurn.CRIB).score.total)
    }

    @Test
    fun `a go and a fresh count come up along the way`() {
        assertTrue(events.any { it is GameEvent.SaidGo })
        assertTrue(events.any { it is GameEvent.CountRestarted })
    }

    @Test
    fun `the guide has something to say at each stage`() {
        val stages = listOf(
            "discard-non-dealer", "starter", "lead", "second-card", "go", "restart",
            "count-non-dealer", "count-dealer", "count-crib", "next-deal",
        )
        assertEquals(stages, hand.mapNotNull { Guide.noteFor(it.state)?.id }.distinct())
    }

    @Test
    fun `the learner's hand has several kinds of points in it`() {
        val shown = hand.last().state.shownHand(ShowTurn.NON_DEALER_HAND)
        assertEquals(Seat.YOU, shown.owner)
        assertTrue(shown.score.total in 8..12, "$shown")
        assertEquals(setOf(ShowKind.FIFTEEN, ShowKind.PAIR, ShowKind.RUN), shown.score.items.map { it.kind }.toSet())
    }
}
