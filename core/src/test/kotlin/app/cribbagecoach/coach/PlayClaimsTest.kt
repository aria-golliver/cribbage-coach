package app.cribbagecoach.coach

import app.cribbagecoach.ai.Odds
import app.cribbagecoach.ai.PlayAnalyzer
import app.cribbagecoach.ai.WinAnalyzer
import app.cribbagecoach.ai.hiddenCards
import app.cribbagecoach.rules.COUNT_LIMIT
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PegKind
import app.cribbagecoach.rules.PegScorer
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.Suit
import app.cribbagecoach.rules.cardsOf
import app.cribbagecoach.rules.viewFor
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** How sentences about the better card may start. The card is captured, or empty if absent. */
private const val AFTER = "(?:After ($CARD), )?"

/** Checks what the coach says about the play against the rules, working from the words alone. */
class PlayClaimsTest {

    @Test
    fun `hints are true`() {
        playPositions(POSITIONS, Random(21)).filterNot { it.isLateInTheGame }.forEach { view ->
            val hint = hintFor(view)
            check(view, hint.cards.single(), hint.cards, hint.text)
        }
    }

    @Test
    fun `feedback is true`() {
        val random = Random(22)
        playPositions(POSITIONS, random).filterNot { it.isLateInTheGame }.forEach { view ->
            val played = view.playable.random(random)
            val feedback = feedbackOn(view, played)
            check(view, played, feedback.better, feedback.text)
        }
    }

    @Test
    fun `what is said near the end of a game is true`() {
        val views = lateChoices(LATE_GAMES, seed = 41, ::computerPlayers) +
            lateChoices(LATE_GAMES, seed = 42_000, ::randomPlayers)
        views.filterNot { it.isToss }.parallelStream().forEach { view ->
            val study = Coach.study(view)
            val odds = WinAnalyzer.plays(view)
            val hint = study.hint()
            assertReadable(hint.title, hint.text)
            check(view, hint.cards.single(), hint.cards, hint.text, odds)
            for (played in view.playable) {
                val feedback = study.feedback(listOf(played))
                assertReadable(feedback.title, feedback.text)
                check(view, played, feedback.better, feedback.text, odds)
            }
        }
    }

    /**
     * [card] is the one the text is about, unless a sentence names another. [better] is the one to have
     * laid if it was not the best. Near the end of a game there are [odds] too.
     */
    private fun check(
        view: PlayerView,
        card: Card,
        better: Set<Card>,
        text: String,
        odds: Map<Rank, Odds>? = null,
    ) {
        val spoken = Spoken(text, "$card on $view")
        val isLastCard = view.hand.size == 1

        fun countOn(vararg laid: Card) = view.count + laid.sumOf { it.rank.value }
        fun points(vararg laid: Card) = PegScorer.score(view.sequence.map { it.card } + laid).sumOf { it.points }
        fun canAnswer(on: Card) = !view.opponentSaidGo && view.opponentCards > 0 && countOn(on) < COUNT_LIMIT

        /** Unseen cards that the computer has not shown it cannot have. */
        val hidden = view.unseen.filter { card -> view.countsPassed().none { it + card.rank.value <= COUNT_LIMIT } }

        fun answers(on: Card) = if (canAnswer(on)) hidden.filter { countOn(on, it) <= COUNT_LIMIT } else emptyList()

        /** What the computer would score on [on] with each rank that it could have and that fits. */
        fun replies(on: Card): Map<Rank, Int> = answers(on).associate { it.rank to points(on, it) }

        fun threats(on: Card): Set<Rank> = replies(on).filterValues { it > 0 }.keys

        fun danger(on: Card): Int = answers(on).count { points(on, it) > 0 }

        /** The ranks that could win the game for the computer, with the point for the last card if it might earn it. */
        fun winners(on: Card): Set<Rank> = replies(on).filter { (rank, worth) ->
            val total = countOn(on) + rank.value
            val couldBeLast = total < COUNT_LIMIT && (view.hand - on).none { total + it.rank.value <= COUNT_LIMIT }
            view.opponentScore + worth + (if (couldBeLast) 1 else 0) >= GAME_POINTS
        }.keys

        /** The point for the last card, when nobody can follow [on]. */
        fun lastCardPoint(on: Card): Int {
            val isLast = !canAnswer(on) && (view.hand - on).none { countOn(on, it) <= COUNT_LIMIT }
            return if (isLast && countOn(on) < COUNT_LIMIT) 1 else 0
        }

        val late = odds?.let {
            val best = better.singleOrNull() ?: card
            LateChoice(view, it.getValue(card.rank), it.getValue(best.rank), it.values) { named ->
                it.getValue(cardsIn(named).single().rank)
            }
        }

        val options by lazy { PlayAnalyzer.analyze(view) }
        val nets by lazy { options.associate { it.card to it.net } }
        fun net(of: Card) = nets.getValue(of)

        /** The card a sentence calls "it": the one it names after "After", or else [card]. */
        fun subject(named: String) = cardsIn(named).singleOrNull() ?: card

        assertTrue(cardsIn(text).none { it in view.unseen }, "$text\n$view")
        spoken.claim("With one card left") { isLastCard }
        spoken.claim("None of your other cards fit") { view.playable.size == 1 && !isLastCard }
        spoken.claim("Only your (\\w+) fit") { (ranks) ->
            view.playable.size > 1 && view.playable.all { it.rank == card.rank } && ranks == card.rank.many
        }

        spoken.claim("(?:^|\\. |: )($CARD) (?:makes|pairs)[^.]* for (\\d+) points(, plus 1)?") { (named, worth, plus) ->
            val laid = cardsIn(named).single()
            points(laid) == worth.toInt() && lastCardPoint(laid) == if (plus.isEmpty()) 0 else 1
        }
        spoken.claim("($CARD) makes (15|31)") { (named, total) ->
            // A follow-up is one card further on, and has its own check below.
            countOn(cardsIn(named).single()) == total.toInt() || " your $named" in text.plainSuits()
        }
        spoken.claim("($CARD) is the last card of the hand") { isLastCard && view.opponentCards == 0 }
        spoken.claim("Nobody can add to ($CARD)") { (named) -> lastCardPoint(cardsIn(named).single()) == 1 }
        spoken.claim("wins the game") {
            view.playable.any { view.score + points(it) + lastCardPoint(it) >= GAME_POINTS }
        }
        spoken.claim("You scored (\\d+)") { (scored) -> points(card) + lastCardPoint(card) == scored.toInt() }
        spoken.claim("Playing ($CARD) instead would score (\\d+) points?") { (named, worth) ->
            cardsIn(named).single().let { points(it) + lastCardPoint(it) } == worth.toInt()
        }
        spoken.claim("Playing ($CARD) instead [^.]* it comes out (behind|about even)") { (named, place) ->
            (place == "behind") == net(cardsIn(named).single()) < net(card)
        }

        spoken.claim("computer cannot answer") { view.opponentSaidGo || view.opponentCards == 0 }
        spoken.claim(
            "$AFTER[Tt]he computer cannot answer, so next your ($CARD) [^.]* for (\\d+)",
        ) { (first, next, worth) ->
            points(subject(first), cardsIn(next).single()) == worth.toInt()
        }

        spoken.claim("Stopping short of 31 would earn only 1 point") {
            view.playable.filter { countOn(it) < COUNT_LIMIT }.all { short ->
                points(short) == 0 &&
                    (view.hand - short).none { countOn(short, it) <= COUNT_LIMIT && points(short, it) > 0 }
            }
        }

        spoken.claim("($CARD) is a safe lead") { (named) ->
            val lead = cardsIn(named).single()
            // It is no reason to prefer this card if the one played was just as safe.
            view.sequence.isEmpty() && lead.rank.value <= 4 && winners(lead).isEmpty() &&
                (lead == card || card.rank.value > 4 || winners(card).isNotEmpty())
        }
        spoken.claim(
            "($CARD) (?:instead would leave|leaves) the count at (5|21), " +
                "(?:where|and then) any 10, J, Q or K makes (15|31)",
        ) { (named, count, total) ->
            countOn(cardsIn(named).single()) == count.toInt() && total.toInt() == count.toInt() + 10
        }
        spoken.claim("Leading a 5") {
            view.sequence.isEmpty() && card.rank != Rank.FIVE && view.hand.any { it.rank == Rank.FIVE }
        }
        spoken.claim("After ($CARD), the computer's next card scores only if it is ([^.]*)\\.") { (named, ranks) ->
            threats(cardsIn(named).single()) == ranksIn(ranks)
        }
        spoken.claim("After ($CARD), nothing the computer could play next makes") { (named) ->
            cardsIn(named).single().let { answers(it).isNotEmpty() && threats(it).isEmpty() }
        }
        spoken.claim("Fewer cards score for the computer after ($CARD)") { (named) ->
            val laid = cardsIn(named).single()
            view.playable.filter { it.rank != laid.rank }.all { danger(it) > danger(laid) }
        }
        spoken.claim("could have, (\\d+) score on ($CARD) and only (\\d+) on ($CARD)") { (more, mine, fewer, other) ->
            danger(cardsIn(mine).single()) == more.toInt() && danger(cardsIn(other).single()) == fewer.toInt()
        }
        spoken.claim("On average, the computer's next card scores more on ($CARD) than on ($CARD)") { (more, less) ->
            fun reply(named: String) = options.first { it.card == cardsIn(named).single() }.replyPoints
            reply(more) > reply(less)
        }
        spoken.claim("computer can score on ($CARD) with ([^.]*)\\.") { (named, ranks) ->
            threats(cardsIn(named).single()) == ranksIn(ranks)
        }
        spoken.claim(
            "(?:After ($CARD), the computer's next card scores only if it is|computer can score on ($CARD) with) " +
                "((?:[^.(]* \\([^)]*, for \\d+\\))+)",
        ) { (first, second, scorers) ->
            val laid = subject(first + second)
            Regex("([^(]*) \\(([^)]*), for (\\d+)\\)").findAll(scorers).all { match ->
                val (ranks, reason, worth) = match.destructured
                ranksIn(ranks).all { rank ->
                    replies(laid)[rank] == worth.toInt() && isReason(reason, view, laid, Card(rank, Suit.CLUBS))
                }
            }
        }
        fun isReply(on: Card, ranks: String, worth: String, reason: String) = ranksIn(ranks).all { rank ->
            replies(on)[rank] == worth.toInt() &&
                (reason.isEmpty() || isReason(reason, view, on, Card(rank, Suit.CLUBS)))
        }
        spoken.claim(
            "The risk is ([^.(]*), worth (\\d+) points to the computer(?: \\(([^)]*)\\))?",
        ) { (ranks, worth, reason) ->
            isReply(card, ranks, worth, reason) && worth.toInt() == replies(card).values.max()
        }
        spoken.claim("then an? (\\w+) gives the computer (\\d+) \\(([^)]*)\\)") { (rank, worth, reason) ->
            isReply(card, rank, worth, reason)
        }
        spoken.claim(
            "Playing ($CARD) instead [^.]* then an? (\\w+) would give the computer (\\d+) \\(([^)]*)\\)",
        ) { (named, rank, worth, reason) ->
            isReply(cardsIn(named).single(), rank, worth, reason)
        }

        spoken.claim("Nothing the computer could play on ($CARD) would win it the game right away") { (named) ->
            winners(cardsIn(named).single()).isEmpty() && view.playable.any { winners(it).isNotEmpty() }
        }
        spoken.claim("Many cards on ($CARD) (?:could win the game for|would win) the computer") { (named) ->
            winners(cardsIn(named).single()).size > 4
        }
        spoken.claim(
            "(?:Only a|A)(ny? [^.]*| [^.]*) on ($CARD) would win the computer the game right away",
        ) { (ranks, named) ->
            winners(cardsIn(named).single()) == ranksIn(ranks)
        }
        spoken.claim("would win the computer the game right away, and nothing on ($CARD) would") { (named) ->
            winners(cardsIn(named).single()).isEmpty()
        }

        spoken.claim(
            "$AFTER[Tt]he count becomes (\\d+), so without an? (\\w+)( or lower)? the computer",
        ) { (named, count, rank, lower) ->
            val room = COUNT_LIMIT - count.toInt()
            canAnswer(subject(named)) && countOn(subject(named)) == count.toInt() &&
                ranksIn(rank).single().value == room && (lower.isNotEmpty() || room == 1)
        }
        spoken.claim("$AFTER[Tt]he count becomes (\\d+), too high for the computer") { (named, count) ->
            val laid = subject(named)
            canAnswer(laid) && countOn(laid) == count.toInt() && count.toInt() + 10 > COUNT_LIMIT &&
                (laid == card || countOn(card) + 10 <= COUNT_LIMIT)
        }
        spoken.claim("$AFTER[Tt]he count becomes (\\d+), too high for any card") { (named, count) ->
            canAnswer(subject(named)) && countOn(subject(named)) == count.toInt() && answers(subject(named)).isEmpty()
        }

        spoken.claim(
            "$AFTER[Ii]f the computer (?:plays|scores with) ([^.]*), your ($CARD) ([^.]*)",
        ) { (named, ranks, mine, deed) ->
            val worth = Regex("for (\\d+) points").find(deed)?.groupValues?.get(1)?.toInt()
            ranksIn(ranks).all { rank ->
                val reply = Card(rank, Suit.CLUBS)
                val answer = cardsIn(mine).single()
                view.opponentScore + points(subject(named), reply) < GAME_POINTS &&
                    countOn(subject(named), reply, answer) <= COUNT_LIMIT &&
                    points(subject(named), reply, answer).let { if (worth == null) it >= 2 else it == worth }
            }
        }
        spoken.claim(
            "[Ii]f the computer pairs your ($CARD), your other (\\w+) [^.]* for (\\d+)",
        ) { (named, rank, worth) ->
            val laid = cardsIn(named).single()
            ranksIn(rank).single() == laid.rank && view.hand.count { it.rank == laid.rank } > 1 &&
                points(laid, laid, laid) == worth.toInt() && laid.rank in replies(laid) && laid.rank !in winners(laid)
        }
        spoken.claim(
            "$AFTER(?:[Ii]f|[Tt]he count becomes) [^.]* say go, (?:and )?your ($CARD) ([^.]*)\\.",
        ) { (named, mine, deed) ->
            val finisher = cardsIn(mine).single()
            countOn(subject(named), finisher) == COUNT_LIMIT && deed.startsWith("makes 31") &&
                deed.endsWith("for ${points(subject(named), finisher)} points")
        }
        spoken.claim("($CARD) is the better card to save") {
            // Both cards peg the same, so the averages differ only by what is left in hand.
            val earned = view.playable.associateWith { points(it) + lastCardPoint(it) }
            earned.getValue(card) == earned.getValue(nets.maxBy { it.value }.key)
        }
        spoken.claim("($CARD) comes out ahead") { (named) -> net(cardsIn(named).single()) == nets.values.max() }
        spoken.claim("little to choose between ($CARD) and your other cards") { (named) ->
            cardsIn(named).single() == card &&
                if (late == null) nets.values.max() - nets.values.min() <= 0.4
                else late.all.maxOf { it.win } - late.all.minOf { it.win } <= 0.025
        }
        spoken.claim("($CARD) would have done about as well") { (named) -> late!!.isNoBetter(named) }
        spoken.claim(
            "($CARD) was worth about (\\d+|half a) points? more on average, but at this score that hardly matters",
        ) { (named, points) ->
            val gain = net(cardsIn(named).single()) - net(card)
            abs(gain - (points.toDoubleOrNull() ?: 0.5)) <= 0.5 && late!!.isNoBetter(named)
        }
        spoken.claim("($CARD) comes out about even with ($CARD)") { (named, other) ->
            net(cardsIn(other).single()) - net(cardsIn(named).single()) <= 0.4
        }
        spoken.claim("($CARD) comes out about (half|\\d+)[^.]* worse on average") { (named, size) ->
            val loss = net(better.single()) - net(card)
            cardsIn(named).single() == card && abs(loss - (size.toDoubleOrNull() ?: 0.5)) <= 0.5
        }
        spoken.claim("You keep ($CARDS) for later") { (named) ->
            cardsIn(named).all { it in view.hand - card && it.rank.value <= 4 }
        }
        spoken.claim("Small cards like ($CARD) are worth saving") { (named) ->
            // The better card leaves it in hand, and yours is the one if that is another.
            val isBest = (better - card).isEmpty()
            cardsIn(named).single().let { it.rank.value <= 4 && if (isBest) it in view.hand - card else it == card }
        }
        late?.let { spoken.claimRace(it, leastCount = HandScorer.points(view.fourKept(), view.starter)) }
        spoken.assertAllChecked()
    }

    /** The cards that will be counted: those in hand and those already laid. */
    private fun PlayerView.fourKept(): List<Card> =
        hand + (finished.flatten() + sequence).filter { it.seat == seat }.map { it.card }

    /** Each count this hand at which it was the computer's turn, with cards left, and it laid nothing. */
    private fun PlayerView.countsPassed(): List<Int> =
        (finished.map { it to true } + (sequence to opponentSaidGo)).flatMap { (laid, isStuck) ->
            laid.indices
                .filter { i ->
                    val isTheirTurn = laid[i].seat == seat || i == laid.lastIndex
                    isStuck && isTheirTurn && laid.getOrNull(i + 1)?.seat != seat.other
                }
                .map { i -> laid.take(i + 1).sumOf { it.card.rank.value } }
        }

    /** Whether [reason] names everything [reply] would score on [laid], and nothing else. */
    private fun isReason(reason: String, view: PlayerView, laid: Card, reply: Card): Boolean {
        val sequence = view.sequence.map { it.card } + laid + reply
        val kinds = PegScorer.score(sequence).map { it.kind }.toSet()
        val run = Regex("a run, ([^ ]+)").find(reason)?.groupValues?.get(1)?.split("-")
        val latest = sequence.takeLast(run?.size ?: 0).map { it.rank }
        return ("makes 15" in reason) == (PegKind.FIFTEEN in kinds) &&
            ("makes 31" in reason) == (PegKind.THIRTY_ONE in kinds) &&
            ("a pair" in reason) == (PegKind.PAIR in kinds) &&
            ("three in a row" in reason) == (PegKind.PAIR_ROYAL in kinds) &&
            ("four in a row" in reason) == (PegKind.DOUBLE_PAIR_ROYAL in kinds) &&
            (run != null) == (PegKind.RUN in kinds) &&
            (run == null || run == latest.sorted().map { it.label }) &&
            ("in any order" in reason) == (latest != latest.sorted() && latest != latest.sortedDescending())
    }

    @Test
    fun `cards are ruled out only when the computer cannot have them`() {
        val ruledOut = playStates(POSITIONS, Random(23)).count { state ->
            val view = state.viewFor(Seat.YOU)
            assertTrue(view.hiddenCards().containsAll(state.inHand(Seat.COMPUTER)), "$state")
            view.hiddenCards().size < view.unseen.size
        }
        assertTrue(ruledOut > POSITIONS / 10, "$ruledOut")
    }

    @Test
    fun `a card the computer could not lay earlier is no threat now`() {
        // The computer had to stop at 25, so it has nothing worth 6 or less, and a 5 cannot make 15.
        val view = PlayerView(
            seat = Seat.YOU,
            isDealer = false,
            score = 10,
            opponentScore = 12,
            hand = cardsOf("9C KD"),
            tossed = cardsOf("AH 7C"),
            starter = Card.parse("2S"),
            sequence = emptyList(),
            finished = listOf(
                listOf(
                    PlayedCard(Seat.YOU, Card.parse("QC")),
                    PlayedCard(Seat.COMPUTER, Card.parse("5H")),
                    PlayedCard(Seat.YOU, Card.parse("JD")),
                ),
            ),
            opponentCards = 3,
            opponentSaidGo = false,
        )
        val said = hintFor(view).text + feedbackOn(view, Card.parse("KD")).text
        assertFalse("a 5" in said || "a 6" in said, said)
    }

    @Test
    fun `a warning says why each card scores`() {
        // 3, 6 and 4 are down for 13, so a 5 completes a run although nothing was laid in order.
        val view = PlayerView(
            seat = Seat.YOU,
            isDealer = false,
            score = 0,
            opponentScore = 0,
            hand = cardsOf("3C 3H 4S"),
            tossed = cardsOf("9D KD"),
            starter = Card.parse("8S"),
            sequence = listOf(PlayedCard(Seat.YOU, Card.parse("3S")), PlayedCard(Seat.COMPUTER, Card.parse("6C"))),
            finished = emptyList(),
            opponentCards = 3,
            opponentSaidGo = false,
        )
        val text = feedbackOn(view, Card.parse("4S")).text.plainSuits()
        assertContains(
            text,
            "The computer can score on 4♠ with a 2 (makes 15, for 2), a 4 (a pair, for 2) " +
                "or a 5 (a run, 3-4-5-6 in any order, for 4).",
        )
    }

    @Test
    fun `a close second is called even, not ahead`() {
        val view = PlayerView(
            seat = Seat.YOU,
            isDealer = false,
            score = 18,
            opponentScore = 13,
            hand = cardsOf("8D 10D QD"),
            tossed = cardsOf("AS 10S"),
            starter = Card.parse("QS"),
            sequence = listOf(PlayedCard(Seat.YOU, Card.parse("3D")), PlayedCard(Seat.COMPUTER, Card.parse("9S"))),
            finished = emptyList(),
            opponentCards = 3,
            opponentSaidGo = false,
        )
        val feedback = feedbackOn(view, Card.parse("8D"))
        assertEquals(Verdict.BEST, feedback.verdict)
        assertEquals(
            "The risk is a 7 or a 10, worth 3 points to the computer. 8♦ comes out about even with Q♦ here.",
            feedback.text.plainSuits(),
        )
    }

    @Test
    fun `stopping short of 31 is not called a single point when it would make a run`() {
        val view = PlayerView(
            seat = Seat.YOU,
            isDealer = true,
            score = 23,
            opponentScore = 33,
            hand = cardsOf("2H 4D"),
            tossed = cardsOf("10H KH"),
            starter = Card.parse("6H"),
            sequence = listOf(
                PlayedCard(Seat.COMPUTER, Card.parse("JC")),
                PlayedCard(Seat.YOU, Card.parse("QS")),
                PlayedCard(Seat.COMPUTER, Card.parse("3H")),
                PlayedCard(Seat.YOU, Card.parse("4C")),
            ),
            finished = emptyList(),
            opponentCards = 2,
            opponentSaidGo = true,
        )
        assertEquals("4♦ makes 31 and pairs the 4 for 4 points.", hintFor(view).text.plainSuits())
    }

    @Test
    fun `leading a five still comes with a warning when it costs next to nothing`() {
        val view = PlayerView(
            seat = Seat.YOU,
            isDealer = false,
            score = 0,
            opponentScore = 0,
            hand = cardsOf("5C 5H 6S JS"),
            tossed = cardsOf("AH 9C"),
            starter = Card.parse("8S"),
            sequence = emptyList(),
            finished = emptyList(),
            opponentCards = 4,
            opponentSaidGo = false,
        )
        assertEquals(
            "5♣ leaves the count at 5, and then any 10, J, Q or K makes 15. " +
                "Even so, 5♣ comes out about even with J♠ here.",
            feedbackOn(view, Card.parse("5C")).text.plainSuits(),
        )
    }

    private companion object {
        const val POSITIONS = 4_000
        const val LATE_GAMES = 400
    }
}
