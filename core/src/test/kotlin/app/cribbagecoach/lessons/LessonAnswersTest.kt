package app.cribbagecoach.lessons

import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.ai.Odds
import app.cribbagecoach.ai.PlayAnalyzer
import app.cribbagecoach.ai.WinAnalyzer
import app.cribbagecoach.rules.COUNT_LIMIT
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.ShowKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Checks the answer to every question against the scorers and analyzers. */
class LessonAnswersTest {

    @Test
    fun `find steps ask for every set there is`() {
        val asked = Regex("""\b(one|two|three) (fifteen|pair|run)s?\b""")
        stepsOfType<FindStep>().forEach { placed ->
            val step = placed.step
            val (number, kind) = checkNotNull(asked.find(step.text), placed::toString).destructured
            assertEquals(allSets(kind, step.cards, step.starter), step.answers.toSet(), "$placed")
            assertEquals(step.answers.distinct(), step.answers, "$placed")
            assertEquals(listOf("one", "two", "three").indexOf(number) + 1, step.answers.size, "$placed")
        }
    }

    @Test
    fun `find steps say what the sets are worth`() {
        stepsOfType<FindStep>().forEach { placed ->
            val step = placed.step
            val total = step.answers.sumOf { set -> HandScorer.points(set.toList(), starter = null) }
            assertTrue(Regex("""\b$total\b""").containsMatchIn(step.success), "$placed is worth $total")
        }
    }

    @Test
    fun `no hand scores in a way that has not been taught`() {
        val untaught = mapOf(
            "fifteens" to setOf(ShowKind.PAIR, ShowKind.RUN, ShowKind.FLUSH, ShowKind.NOBS),
            "pairs" to setOf(ShowKind.RUN, ShowKind.FLUSH, ShowKind.NOBS),
            "runs" to setOf(ShowKind.FLUSH, ShowKind.NOBS),
        )
        allSteps.forEach { (lesson, step) ->
            val (cards, starter) = handIn(step) ?: return@forEach
            val kinds = HandScorer.score(cards, starter).items.map { it.kind }
            val surprises = kinds.filter { it in untaught[lesson.id].orEmpty() }
            assertEquals(emptyList(), surprises, "${lesson.id}: ${step.title}")
        }
    }

    @Test
    fun `count steps explain the right total`() {
        val stated = Regex("""\b(\d+) in all\b""")
        stepsOfType<CountStep>().forEach { placed ->
            val step = placed.step
            assertEquals(4, step.hand.size, "$placed")
            val total = HandScorer.score(step.hand, step.starter, step.isCrib).total
            val said = stated.findAll(step.explanation).map { it.groupValues[1].toInt() }.toList()
            assertEquals(listOf(total), said, "$placed")
        }
    }

    @Test
    fun `discard steps have one clear best answer`() {
        stepsOfType<DiscardStep>().filter { it.step.scores == null }.forEach { placed ->
            val (best, next) = DiscardAnalyzer.analyze(placed.step.hand, placed.step.isDealer)
            assertEquals(best.toss.toSet(), placed.step.best, "$placed")
            assertTrue(best.net - next.net >= CLEAR_MARGIN, "$placed leads by ${best.net - next.net}")
        }
    }

    @Test
    fun `discard steps say who deals and show the scores they give`() {
        stepsOfType<DiscardStep>().forEach { placed ->
            val step = placed.step
            val dealer = if (step.isDealer) "You are the dealer" else "the computer is the dealer"
            assertTrue(step.text.contains(dealer, ignoreCase = true), "$placed does not say who deals")
            assertEquals(step.scores, step.board?.let { PerSeat(it.you, it.computer) }, "$placed")
        }
    }

    @Test
    fun `steps that give the scores want the choice that wins most games`() {
        val tosses = stepsOfType<DiscardStep>().filter { it.step.scores != null }
        tosses.forEach { assertWinsMost(it, setOf(it.step.best), WinAnalyzer.tosses(it.step.view())) }
        val plays = stepsOfType<PlayStep>().filter { it.step.scores != null }
        plays.forEach { placed ->
            val answers = placed.step.answers.map { it.rank }.toSet()
            assertWinsMost(placed, answers, WinAnalyzer.plays(placed.step.view()))
        }
        val checked = (tosses + plays).map { it.step.title }
        assertEquals(listOf("A sure thing", "Guaranteed", "Bring it home"), checked)
    }

    private fun <T> assertWinsMost(placed: Placed<*>, answers: Set<T>, odds: Map<T, Odds>) {
        val (right, wrong) = odds.entries.partition { it.key in answers }
        assertEquals(answers, right.map { it.key }.toSet(), "$placed")
        val margin = right.minOf { it.value.win } - wrong.maxOf { it.value.win }
        assertTrue(margin >= CLEAR_MARGIN_IN_GAMES, "$placed leads by $margin")
    }

    @Test
    fun `play steps are positions that can come up`() {
        stepsOfType<PlayStep>().forEach { placed ->
            val (sequence, hand) = placed.step.sequence to placed.step.hand
            assertEquals(4, hand.size + sequence.laidBy(Seat.YOU), "$placed")
            assertTrue(sequence.zipWithNext().all { (a, b) -> a.seat != b.seat }, "$placed")
            assertTrue(sequence.isEmpty() || sequence.last().seat == Seat.COMPUTER, "$placed")
            Regex("""count is (\d+)""").find(placed.step.text)?.let {
                assertEquals(placed.step.view().count, it.groupValues[1].toInt(), "$placed")
            }
        }
    }

    @Test
    fun `play steps accept exactly the best cards`() {
        stepsOfType<PlayStep>().forEach { placed ->
            val view = placed.step.view()
            val (right, wrong) = PlayAnalyzer.analyze(view).partition { it.card in placed.step.answers }
            assertEquals(placed.step.answers, right.map { it.card }.toSet(), "$placed")
            assertTrue(right.all { it.count <= COUNT_LIMIT }, "$placed")
            if (wrong.isEmpty()) return@forEach
            assertTrue(right.minOf { it.pointsNow } >= wrong.maxOf { it.pointsNow }, "$placed")
            val margin = right.minOf { it.net } - wrong.maxOf { it.net }
            assertTrue(margin >= CLEAR_MARGIN, "$placed leads by $margin")
        }
    }

    @Test
    fun `play steps give the right count after the card`() {
        val stated = Regex("""\b(?:count is now|the count to|(?:Your|The) \w+ makes) (\d+)""")
        val checked = stepsOfType<PlayStep>().flatMap { placed ->
            val counts = placed.step.answers.map { placed.step.view().count + it.rank.value }.toSet()
            stated.findAll(placed.step.explanation).onEach {
                assertEquals(setOf(it.groupValues[1].toInt()), counts, "$placed: ${it.value}")
            }.toList()
        }
        assertTrue(checked.size >= 6, "Only ${checked.size} counts were found")
    }

    @Test
    fun `quiz steps have distinct options and a real answer`() {
        stepsOfType<QuizStep>().forEach { placed ->
            assertTrue(placed.step.options.size in 2..4, "$placed")
            assertEquals(placed.step.options.distinct(), placed.step.options, "$placed")
            assertTrue(placed.step.answer in placed.step.options.indices, "$placed")
        }
        val used = stepsOfType<QuizStep>().groupingBy { it.step.answer }.eachCount()
        assertTrue(used.values.max() <= stepsOfType<QuizStep>().size / 2, "One position is right too often: $used")
    }

    private fun handIn(step: LessonStep): Pair<List<Card>, Card?>? = when (step) {
        is FindStep -> step.cards to step.starter
        is CountStep -> step.hand to step.starter
        else -> (step.shownFigure as? Figure.Cards)?.let { it.cards to it.starter }
    }

    private fun allSets(kind: String, cards: List<Card>, starter: Card?): Set<Set<Card>> {
        val items = HandScorer.score(cards, starter).items
        return when (kind) {
            "fifteen" -> items.filter { it.kind == ShowKind.FIFTEEN }.map { it.cards.toSet() }
            "pair" -> items.filter { it.kind == ShowKind.PAIR }.flatMap { pairsIn(it.cards) }
            else -> items.filter { it.kind == ShowKind.RUN }.map { it.cards.toSet() }
        }.toSet()
    }

    private fun pairsIn(alike: List<Card>): List<Set<Card>> =
        alike.flatMapIndexed { i, card -> alike.drop(i + 1).map { setOf(card, it) } }

    private companion object {
        /** Points on average. Anything closer than this is a matter of taste, not a right answer. */
        const val CLEAR_MARGIN = 0.5

        /** A share of games. The coach calls it costly to give up this much. */
        const val CLEAR_MARGIN_IN_GAMES = 0.05
    }
}
