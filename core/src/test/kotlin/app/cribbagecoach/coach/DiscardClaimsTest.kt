package app.cribbagecoach.coach

import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PlayerView
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/** Checks what the coach says about discards against the cards, working from the words alone. */
class DiscardClaimsTest {

    @Test
    fun `hints are true`() {
        discardPositions(POSITIONS, Random(11)).forEach { view ->
            val hint = Coach.discardHint(view)
            check(view, hint.cards, hint.cards, hint.text)
        }
    }

    @Test
    fun `feedback is true`() {
        val random = Random(12)
        discardPositions(POSITIONS, random).forEach { view ->
            val toss = view.hand.shuffled(random).take(2)
            val feedback = Coach.discardFeedback(view, toss)
            check(view, toss.toSet(), feedback.better, feedback.text)
        }
    }

    private fun check(view: PlayerView, toss: Set<Card>, better: Set<Card>, text: String) {
        val spoken = Spoken(text, view.hand)
        val keep = view.hand - toss
        val options = DiscardAnalyzer.analyze(view.hand, view.isDealer).associateBy { it.toss.toSet() }
        val chosen = options.getValue(toss)
        fun option(cards: String) = options.getValue(cardsIn(cards).toSet())

        assertTrue(view.hand.containsAll(cardsIn(text)), "$text\n$view")
        spoken.claim("crib is yours|your crib|Your crib") { view.isDealer }
        spoken.claim("computer's crib") { !view.isDealer }

        spoken.claim("You (?:keep|kept) (\\d+) point") { (points) -> held(keep) == points.toInt() }
        spoken.claim("(?:keep|kept) [^.]*score nothing yet") { held(keep) == 0 }
        spoken.claim("Nothing in these six cards scores yet") {
            view.hand.none { a -> view.hand.any { b -> a != b && held(view.hand - setOf(a, b)) > 0 } }
        }
        spoken.claim("($CARDS) (?:make 15|that .* make 15)") { (cards) -> addsTo(15, cards) }
        spoken.claim("15 that ($CARDS) make") { (cards) -> addsTo(15, cards) }
        spoken.claim("($CARDS)[^.]*add to 5") { (cards) -> addsTo(5, cards) }
        spoken.claim("($CARD) you tossed makes 15 with ($CARDS)") { (card, others) -> addsTo(15, "$card $others") }
        spoken.claim("($CARD) you tossed pairs ($CARDS)") { (card, others) ->
            cardsIn("$card $others").distinctBy { it.rank }.size == 1
        }
        spoken.claim("($CARD) you tossed makes a run with ($CARDS)") { (card, others) ->
            val orders = cardsIn("$card $others").map { it.rank.order }.sorted()
            orders.size >= 3 && orders.zipWithNext().all { (a, b) -> b == a + 1 }
        }
        spoken.claim("a flush \\(four (\\w+)\\)") { (suit) -> keep.all { it.suit.longName == suit } }
        spoken.claim("($CARD) you tossed is one of four (\\w+), which make a flush") { (card, suit) ->
            cardsIn(card).single().suit.longName == suit && view.hand.count { it.suit.longName == suit } >= 4
        }
        spoken.claim("($CARDS) do nothing for each other") { (cards) ->
            cardsIn(cards).let { (a, b) -> abs(a.rank.order - b.rank.order) > 4 } && !addsTo(15, cards)
        }

        spoken.claim("If the starter is ([^.]*), this hand is worth (at least )?(\\d+)") { (starters, atLeast, worth) ->
            val ranks = ranksIn(starters)
            val totals = (FullDeck - view.hand.toSet()).filter { it.rank in ranks }.map { HandScorer.points(keep, it) }
            totals.min() == worth.toInt() && (atLeast.isNotEmpty() || totals.max() == totals.min())
        }
        spoken.claim("ossing ($CARDS) keeps (\\d+) points? more for now") { (cards, extra) ->
            held(view.hand - cardsIn(cards).toSet()) - held(keep) == extra.toInt()
        }
        spoken.claim("ossing ($CARDS) keeps (\\d+)[^.]* (?:instead of (\\d+)|in your hand)") { (cards, points, mine) ->
            held(view.hand - cardsIn(cards).toSet()) == points.toInt() && held(keep) == (mine.toIntOrNull() ?: 0)
        }
        spoken.claim("about (\\d+|half a) points?") { (points) ->
            val cost = options.getValue(better).net - chosen.net
            abs(cost - (points.toDoubleOrNull() ?: 0.5)) <= 0.5
        }

        spoken.claim("ossing ($CARDS) keeps [^.]* but the starter helps this hand more") { (cards) ->
            chosen.averageHand >= option(cards).averageHand
        }
        spoken.claim(
            "ossing ($CARDS) keeps [^.]* but (?:your crib would lose|that helps the computer's crib) more",
        ) { (cards) ->
            option(cards).averageHand > chosen.averageHand && option(cards).net <= chosen.net
        }
        spoken.claim("ossing ($CARDS) would do about as well") { (cards) -> option(cards).net - chosen.net <= 0.4 }
        spoken.claim("ossing ($CARDS) keeps a hand that gets more help") { (cards) ->
            option(cards).averageHand > chosen.averageHand && option(cards).pointsNow <= chosen.pointsNow
        }
        spoken.claim("You kept a stronger hand") { chosen.averageHand > options.getValue(better).averageHand }
        spoken.claim("Your crib does better your way") { chosen.averageCrib > options.getValue(better).averageCrib }
        spoken.claim("You gave the computer's crib less") { chosen.averageCrib < options.getValue(better).averageCrib }
        spoken.claim("($CARDS) help the computer's crib more than ($CARDS) would") { (more, less) ->
            option(more).averageCrib > option(less).averageCrib
        }
        spoken.claim("($CARDS) do more for it") { (cards) -> option(cards).averageCrib > chosen.averageCrib }
        spoken.claim("($CARDS) could (?:grow into|start) a run") { (cards) ->
            cardsIn(cards).let { (a, b) -> abs(a.rank.order - b.rank.order) in 1..2 }
        }
        spoken.claim("($CARD) will also be easy to play later") { (card) ->
            cardsIn(card).single().let { it in keep && it.rank.value <= 4 }
        }
        spoken.assertAllChecked()
    }

    private fun held(cards: List<Card>): Int = HandScorer.points(cards, starter = null)

    private fun addsTo(total: Int, cards: String): Boolean = cardsIn(cards).sumOf { it.rank.value } == total

    private companion object {
        const val POSITIONS = 4_000
    }
}
