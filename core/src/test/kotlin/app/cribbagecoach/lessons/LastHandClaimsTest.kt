package app.cribbagecoach.lessons

import app.cribbagecoach.ai.CribAverages
import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.ai.Odds
import app.cribbagecoach.ai.Stage
import app.cribbagecoach.ai.WinAnalyzer
import app.cribbagecoach.coach.Spoken
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PegKind
import app.cribbagecoach.rules.PegScorer
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf
import app.cribbagecoach.rules.viewFor
import kotlin.random.Random
import kotlin.test.Test

/** Checks every sentence that goes with the last hands against their cards. */
class LastHandClaimsTest {

    @Test
    fun `introductions describe the table and ask what matters`() = Endgame.hands.forEach { hand ->
        val chances = hand.chances()
        assertClaims(hand, hand.intro) {
            claim("You have (\\d+) points and the computer has (\\d+)\\.") { (you, computer) ->
                PerSeat(you.toInt(), computer.toInt()) == hand.scores
            }
            claim("The computer is the dealer, so you count first\\.") { hand.dealer == Seat.COMPUTER }
            claim("You are the dealer, so the computer counts first\\b") { hand.dealer == Seat.YOU }
            claim("\\b[Ii]t needs only (\\d+)\\b") { (points) -> points.toInt() == hand.need.computer }
            claim("this is probably your last count\\.") {
                chances.values.all { it.won(Stage.LATER) + it.lost(Stage.LATER) < 0.5 }
            }
            claim("which four cards are sure to bring them\\.") {
                chances.keys.filter { hand.enough(it) == hand.unseen } == listOf(hand.best)
            }
            claim("which four cards could bring that many\\.") {
                chances.keys.all { it == hand.best || hand.enough(it).size < hand.enough(hand.best).size / 2 }
            }
            claim("What could happen before you count, and") { chances.getValue(hand.tempting).lost(Stage.PLAY) > 0.5 }
            claim("Where will your last (\\d+) points come from\\.") { (points) -> points.toInt() == hand.need.you }
        }
    }

    @Test
    fun `sure points are sure`() {
        val hand = handTitled("Take the sure points")
        assertClaims(hand, hand.takeaway) {
            claim("When you count first, look for four cards that are sure to be enough\\.") {
                hand.dealer == Seat.COMPUTER && hand.enough(hand.best) == hand.unseen
            }
            claim("(\\S+) always gives you the (\\d+) you needed") { (cards, points) ->
                cards == hand.left(hand.best) && points.toInt() == hand.need.you
            }
            claim("(\\S+) falls short with (\\d+) of the (\\d+) starters\\.") { (cards, starters, all) ->
                val short = hand.unseen - hand.enough(hand.tempting).toSet()
                cards == hand.left(hand.tempting) && starters.toInt() == short.size && all.toInt() == hand.unseen.size
            }
            claim("The 6 and 7 help the computer's crib, but that is counted last\\.") {
                val given = CribAverages.of(Rank.SIX, Rank.SEVEN, ownCrib = false)
                given > CribAverages.of(Rank.TWO, Rank.NINE, ownCrib = false) &&
                    hand.chances().getValue(hand.best).lost(Stage.CRIB) == 0.0
            }
        }
    }

    @Test
    fun `the best chance is a small one, but there is no other`() {
        val hand = handTitled("Go for the hand that can get there")
        val wins = hand.chances().mapValues { it.value.win }
        assertClaims(hand, hand.takeaway) {
            claim("You needed (\\d+) points\\.") { (points) -> points.toInt() == hand.need.you }
            claim("(\\S+) gets there if the starter is a 5 or a ten-card\\.") { (cards) ->
                val helpful = hand.unseen.filter { it.rank == Rank.FIVE || it.rank.value == 10 }
                cards == hand.left(hand.best) && hand.enough(hand.best) == helpful
            }
            claim("It wins only about 4 games in 10, but nothing else comes close\\.") {
                val best = wins.getValue(hand.best)
                best in 0.35..0.45 && wins.all { (toss, win) -> toss == hand.best || win < best / 2 }
            }
            claim("The 7 and 8 help the computer's crib, but that is counted last\\.") {
                val given = CribAverages.of(Rank.SEVEN, Rank.EIGHT, ownCrib = false)
                // Only a game that goes on after your count could be lost to the crib.
                given > CribAverages.of(Rank.EIGHT, Rank.KING, ownCrib = false) &&
                    hand.chances().getValue(hand.best).run { won(Stage.LATER) < 0.1 * win }
            }
            claim("When you are behind, take the best chance there is\\.") { hand.scores.you < hand.scores.computer }
        }
    }

    @Test
    fun `the computer often gets home before anyone counts`() {
        val hand = handTitled("The play comes before the show")
        val chances = hand.chances()
        assertClaims(hand, hand.takeaway) {
            claim("You needed (\\d+) points, and the computer only (\\d+)\\.") { (you, computer) ->
                PerSeat(you.toInt(), computer.toInt()) == hand.need
            }
            claim("It can easily peg those before anyone counts") { chances.values.all { it.lost(Stage.PLAY) > 0.33 } }
            claim("the (\\d+) points in (\\S+) usually come too late\\.") { (points, cards) ->
                cards == hand.left(hand.tempting) && points.toInt() == hand.pointsNow(hand.tempting) &&
                    chances.getValue(hand.tempting).lost(Stage.PLAY) > 0.5
            }
            claim("Keep cards for the play instead\\.") {
                chances.getValue(hand.best).won(Stage.PLAY) > 2 * chances.getValue(hand.tempting).won(Stage.PLAY)
            }
            claim("If you lead a 4 and a ten-card follows, the ace makes 15 for (\\d+)\\.") { (points) ->
                val pegged = PegScorer.score(cardsOf("4C KD AS")).single()
                "ace-4" in hand.left(hand.best) && pegged.kind == PegKind.FIFTEEN && pegged.points == points.toInt()
            }
            claim("The third point can come from a go or the last card\\.") { hand.need.you == 3 }
        }
    }

    @Test
    fun `whoever counts second needs small cards for the play`() {
        val hand = handTitled("You count second, so win it in the play")
        val chances = hand.chances()
        assertClaims(hand, hand.takeaway) {
            claim("The 5 and three kings are worth (\\d+)") { (points) ->
                hand.left(hand.tempting) == "5-king-king-king" && points.toInt() == hand.pointsNow(hand.tempting)
            }
            claim("the computer counts first, and nearly every hand is worth the (\\d+) it needed\\.") { (points) ->
                hand.dealer == Seat.YOU && points.toInt() == hand.need.computer &&
                    countsFor(hand).run { count { it >= hand.need.computer } > 0.9 * size }
            }
            claim("Look for your last points in the play\\.") {
                chances.values.all { it.won(Stage.PLAY) > 0.9 * it.win }
            }
            claim("Small cards help there, because they still fit when the count is high\\.") {
                val byNumberTossed = chances.entries.groupBy { (toss, _) -> toss.count { it.rank <= Rank.FIVE } }
                val wonInPlay = byNumberTossed.toSortedMap().values
                    .map { tosses -> tosses.map { (_, odds) -> odds.won(Stage.PLAY) }.average() }
                wonInPlay.size == 3 && wonInPlay == wonInPlay.sortedDescending()
            }
        }
    }

    /** Questions have to be to the point as well, so they are checked like any other sentence. */
    private fun assertClaims(hand: LastHand, text: String, claims: Spoken.() -> Unit) =
        Spoken(text.replace('?', '.'), hand.id).run {
            claims()
            assertAllChecked()
        }

    private fun handTitled(title: String): LastHand = Endgame.hands.single { it.title == title }

    private fun LastHand.chances(): Map<Set<Card>, Odds> = WinAnalyzer.tosses(start.viewFor(Seat.YOU))

    private val LastHand.need: PerSeat<Int> get() = PerSeat(GAME_POINTS - scores.you, GAME_POINTS - scores.computer)

    /** Every card that could be the starter, as far as you know. */
    private val LastHand.unseen: List<Card> get() = FullDeck - start.hands.you.toSet()

    /** The starters that make your hand worth all the points you need. */
    private fun LastHand.enough(toss: Set<Card>): List<Card> =
        unseen.filter { HandScorer.points(start.hands.you - toss, it) >= need.you }

    private fun LastHand.pointsNow(toss: Set<Card>): Int = HandScorer.points(start.hands.you - toss, starter = null)

    /** The cards left after [toss], as the lessons write them: "5-5-jack-king". */
    private fun LastHand.left(toss: Set<Card>): String = (start.hands.you - toss).map { it.rank }
        .joinToString("-") { if (it.order in 2..10) it.label else it.longName }

    /** What the Standard computer's hand turns out to be worth when you deal, over many deals. */
    private fun countsFor(hand: LastHand): List<Int> = List(2_000) { seed ->
        val cards = hand.unseen.shuffled(Random(seed))
        val six = cards.take(6)
        HandScorer.points(six - DiscardAnalyzer.bestToss(six, isDealer = false).toSet(), starter = cards[6])
    }
}
