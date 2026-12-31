package app.cribbagecoach.lessons

import app.cribbagecoach.ai.ComputerPlayer
import app.cribbagecoach.ai.CribAverages
import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.ai.Level
import app.cribbagecoach.ai.Stage
import app.cribbagecoach.ai.WinAnalyzer
import app.cribbagecoach.coach.tossAt
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.GameAction
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.PegKind
import app.cribbagecoach.rules.PegScorer
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.PlayState
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.ShowKind
import app.cribbagecoach.rules.ShowTurn
import app.cribbagecoach.rules.Skunk
import app.cribbagecoach.rules.cardsOf
import app.cribbagecoach.rules.viewFor
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Checks facts and figures that the lessons state in passing. */
class LessonClaimsTest {

    @Test
    fun `scoring quizzes agree with the scorer`() {
        assertEquals("${pointsFor("How many points?", ShowKind.FIFTEEN)} points", rightOption("How many points?"))
        assertEquals("${pointsFor("Four of a kind", ShowKind.PAIR)} points", rightOption("Four of a kind"))
        assertEquals("${pointsFor("A longer run", ShowKind.RUN)} points", rightOption("A longer run"))

        assertEquals(0, pointsFor("Is this a flush?", ShowKind.FLUSH))
        assertEquals("Nothing", rightOption("Is this a flush?"))
        assertEquals(0, pointsFor("A flush in the crib", ShowKind.FLUSH, isCrib = true))
        assertEquals("Nothing", rightOption("A flush in the crib"))

        val nobs = scoreOf("Which jack?").items.single { it.kind == ShowKind.NOBS }.cards.single()
        assertEquals("The ${nobs.spokenName}", rightOption("Which jack?"))

        val twoPairs = scoreOf("Two pairs in a run")
        assertEquals(4, twoPairs.items.count { it.kind == ShowKind.RUN })
        assertEquals("Four", rightOption("Two pairs in a run"))
        assertEquals(16, twoPairs.total)
    }

    @Test
    fun `figures show the points their captions promise`() {
        assertEquals(12, HandScorer.score(cardsOf("6H 7S 7D 8C"), starter = null).total)
        assertEquals(8, HandScorer.score(cardsOf("3C 4D 4S 5H"), starter = null).total)
        assertEquals(29, scoreOf(figureOf("The perfect hand")).total)
        assertEquals(6, scoreOf(figureOf("Say it out loud")).total)

        assertEquals(listOf(0, 2), pointsAlong("First comes the play"))
        assertEquals(listOf(0, 0, 0), pointsAlong("Taking turns"))
        assertEquals(listOf(0, 0, 0), pointsAlong("Never past 31"))
        assertEquals(listOf(0, 2), pointsAlong("Fifteens on the table"))
        assertEquals(listOf(0, 2, 6), pointsAlong("Pairs on the table"))
        assertEquals(listOf(0, 0, 3, 4), pointsAlong("Runs on the table"))
        assertEquals(listOf(0, 2), pointsAlong("The first card"))
    }

    @Test
    fun `the perfect hand is made up of what the text says`() {
        val title = "The perfect hand"
        val text = stepTitled<ReadStep>(title).text
        assertTrue("scores ${scoreOf(title).total}:" in text, text)
        val parts = mapOf("fifteens" to ShowKind.FIFTEEN, "four of a kind" to ShowKind.PAIR, "nobs" to ShowKind.NOBS)
        parts.forEach { (name, kind) -> assertTrue("${pointsFor(title, kind)} for $name" in text, name) }
    }

    @Test
    fun `the first board shows both pegs of each player`() {
        val board = figureOf("A race to 121") as Figure.Board
        assertTrue(board.youBefore < board.you && board.computerBefore < board.computer, "$board")
    }

    @Test
    fun `a caption that names points leaves none out`() {
        val named = Regex("""\b(\d+) points?\b""")
        val captions = allSteps.mapNotNull { placed ->
            val figure = placed.step.shownFigure as? Figure.Cards
            val points = figure?.caption?.let(named::find) ?: return@mapNotNull null
            assertEquals(points.groupValues[1].toInt(), scoreOf(figure).total, "$placed: ${figure.caption}")
        }
        assertTrue(captions.size >= 5)
    }

    @Test
    fun `quizzes about suits have no other points to trip over`() {
        listOf("Is this a flush?", "A flush in the crib").forEach {
            assertEquals(emptyList(), scoreOf(it, isCrib = true).items, it)
        }
        assertEquals(setOf(ShowKind.PAIR, ShowKind.NOBS), scoreOf("Which jack?").items.map { it.kind }.toSet())
    }

    @Test
    fun `the list of scores matches the scorer`() {
        fun worth(hand: String, starter: String? = null) =
            HandScorer.score(cardsOf(hand), starter?.let(Card::parse)).total
        val expected = listOf(
            "Each fifteen" to "${worth("5D KS")} points",
            "A pair" to "${worth("6C 6H")} points",
            "Three of a kind" to "${worth("8C 8D 8S")} points",
            "Four of a kind" to "${worth("3C 3D 3H 3S")} points",
            "Each run" to "${worth("2S 3H 4C") / 3} point per card",
            "Flush" to "${worth("2H 7H 9H QH")} points, or ${worth("2H 7H 9H QH", starter = "KH")} with the starter",
            "Nobs" to "${worth("4H 8C JS KD", starter = "2S")} point",
        )
        assertEquals(expected, (figureOf("Always use the same order") as Figure.Table).rows)
    }

    @Test
    fun `sums add up`() {
        val sum = Regex("""(\d+(?: \+ \d+)+) = (\d+)""")
        val sums = allSteps.flatMap { placed -> placed.step.copy.flatMap(sum::findAll) }
        sums.forEach {
            val (parts, total) = it.destructured
            assertEquals(total.toInt(), parts.split(" + ").sumOf(String::toInt), it.value)
        }
        assertTrue(sums.size >= 6)
    }

    @Test
    fun `scoring plays peg what their explanations say`() {
        assertEquals(3, bestPoints("Fill the gap"))
        assertEquals(5, bestPoints("Two at once"))
        assertEquals(4, bestPoints("Bring it home"))
        listOf("Hit 31", "Make fifteen", "Make a pair").forEach { assertEquals(2, bestPoints(it), it) }

        assertEquals(emptyList(), PegScorer.score(cardsOf("4C 5S 5D 6H")))
        assertEquals("Nothing", rightOption("A broken run"))
    }

    @Test
    fun `flushes and spare fifteens peg nothing`() {
        assertEquals(emptyList(), PegScorer.score(cardsOf("2H 7H KH JH")))
        assertEquals(emptyList(), PegScorer.score(cardsOf("KC 7H 8D")))
    }

    @Test
    fun `pairs do not carry over to a new count`() {
        val state = playing(
            yourTurn = true,
            hands = PerSeat(cardsOf("JD 6C 2C 3S"), cardsOf("10C 5H 6D 9S")),
            sequence = "10C JD 5H",
        )
        val restarted = engine.apply(state, GameAction.PlayCard(Seat.YOU, Card.parse("6C"))).state
        assertEquals(PerSeat(2, 0), restarted.scores)
        val led = engine.apply(restarted, GameAction.PlayCard(Seat.COMPUTER, Card.parse("6D"))).state
        assertEquals(PerSeat(2, 0), led.scores)
    }

    @Test
    fun `a player whose rival has run out plays on alone`() {
        val afterOneCount = playing(
            yourTurn = false,
            hands = PerSeat(cardsOf("9D 7S 8H KH"), cardsOf("10C 6H 4D 2S")),
            sequence = "4D 9D 2S 7S",
        )
        val state = afterOneCount.copy(
            play = afterOneCount.play!!.copy(finished = listOf(laid(Seat.COMPUTER, "10C KH"))),
        )
        val computerOut = engine.apply(state, GameAction.PlayCard(Seat.COMPUTER, Card.parse("6H"))).state
        assertEquals(emptyList(), computerOut.inHand(Seat.COMPUTER))
        val waiting = engine.apply(computerOut, GameAction.SayGo(Seat.YOU)).state
        assertEquals(Seat.YOU, waiting.play!!.turn)
        assertEquals(listOf(Card.parse("8H")), waiting.playable(Seat.YOU))
    }

    @Test
    fun `the last player to lay a card pegs the go`() {
        val state = playing(
            yourTurn = true,
            hands = PerSeat(cardsOf("8D 5H 6C 7S"), cardsOf("10C KH 2S 9D")),
            sequence = "10C 8D KH",
        )
        val said = engine.apply(state, GameAction.SayGo(Seat.YOU)).state
        val played = engine.apply(said, GameAction.PlayCard(Seat.COMPUTER, Card.parse("2S"))).state
        assertEquals(PerSeat(0, 1), played.scores)
        assertEquals(PlayState(Seat.YOU, finished = played.play!!.finished), played.play)
        assertEquals("The computer pegs 1 and you go next", rightOption("Who gets the point?"))
    }

    @Test
    fun `reaching 121 in the play ends the game`() {
        val state = playing(
            yourTurn = true,
            hands = PerSeat(cardsOf("5D 6H 2C 3S"), cardsOf("10C KH 9S 9D")),
            sequence = "10C 5D KH",
        ).copy(scores = PerSeat(119, 100))
        val won = engine.apply(state, GameAction.PlayCard(Seat.YOU, Card.parse("6H"))).state
        assertEquals(Phase.GAME_OVER, won.phase)
        assertEquals(Seat.YOU, won.winner)
        assertEquals("You win on the spot", rightOption("The last two points"))
    }

    @Test
    fun `skunks start where the lesson says`() {
        fun skunkAt(points: Int) =
            GameState(Phase.GAME_OVER, Seat.YOU, PerSeat(points, 121), winner = Seat.COMPUTER).skunk
        assertEquals(
            listOf(Skunk.NONE, Skunk.SKUNK, Skunk.SKUNK, Skunk.SKUNK, Skunk.DOUBLE_SKUNK),
            listOf(91, 90, 84, 61, 60).map(::skunkAt),
        )
        assertEquals("A skunk", rightOption("Skunked or not?"))
    }

    @Test
    fun `low pairs grow as described`() {
        val step = stepTitled<DiscardStep>("Now or later?")
        val options = DiscardAnalyzer.analyze(step.hand, step.isDealer)
        val growing = options.first()
        val tempting = options.single { it.toss.toSet() == setOfCards("3H 3S") }
        assertEquals(listOf(4, 6), listOf(growing.pointsNow, tempting.pointsNow))
        assertEquals(listOf(10, 8), listOf(growing.averageHand, tempting.averageHand).map { it.roundToInt() })
        startersOutside(step.hand).forEach { starter ->
            val points = HandScorer.points(growing.keep, starter)
            if (starter.rank.value == 10) assertEquals(12, points, "$starter")
            if (starter.rank == Rank.ACE || starter.rank == Rank.FOUR) assertEquals(16, points, "$starter")
        }
    }

    @Test
    fun `points now are as stated`() {
        fun pointsNow(title: String) = stepTitled<DiscardStep>(title)
            .let { step -> HandScorer.points(step.hand - step.best, starter = null) }
        assertEquals(7, pointsNow("Find the four"))
        assertEquals(6, pointsNow("A pair and a five"))
        assertEquals(6, pointsNow("Points in both places"))
        assertEquals(8, pointsNow("A hard choice"))
        assertEquals(10, HandScorer.points(cardsOf("6H 6S 7D 8H"), starter = null))

        val withFive = stepTitled<DiscardStep>("A pair and a five")
        startersOutside(withFive.hand).filter { it.rank.value == 10 }.forEach {
            assertEquals(8, HandScorer.points(withFive.hand - withFive.best, it), "$it")
        }
    }

    @Test
    fun `a poor hand can still catch a run`() {
        val step = stepTitled<DiscardStep>("Not much to keep")
        val keep = step.hand - step.best
        val helpful = startersOutside(step.hand)
            .filter { starter -> HandScorer.score(keep, starter).items.any { it.kind == ShowKind.RUN } }
        assertEquals(setOf(Rank.THREE, Rank.FIVE, Rank.EIGHT), helpful.map { it.rank }.toSet())
        assertEquals(2, HandScorer.points(keep, starter = null))
    }

    @Test
    fun `sure things are sure`() {
        val guaranteed = stepTitled<DiscardStep>("Guaranteed")
        val (enough, others) = DiscardAnalyzer.analyze(guaranteed.hand, guaranteed.isDealer)
            .partition { it.worstHand >= 8 }
        assertEquals(guaranteed.best, enough.single().toss.toSet())
        val runnerUp = others.single { it.keep.toSet() == setOfCards("AD 6H 7C 8D") }
        assertEquals(listOf(6, 7, 7), listOf(enough.single().pointsNow, runnerUp.pointsNow, runnerUp.worstHand))

        val step = stepTitled<DiscardStep>("A sure thing")
        val options = DiscardAnalyzer.analyze(step.hand, step.isDealer)
        val sure = options.single { it.toss.toSet() == step.best }
        val gamble = options.single { it.toss.toSet() == setOfCards("AS KH") }
        assertEquals(listOf(6, 20), listOf(sure.worstHand, gamble.bestHand))
        startersOutside(step.hand).filter { it.rank.value == 10 }.forEach {
            assertEquals(4, HandScorer.points(gamble.keep, it), "$it")
        }
        val beatenToIt = WinAnalyzer.tosses(step.view()).getValue(step.best).lost(Stage.PLAY)
        assertTrue(beatenToIt < 0.01, "The computer gets home first in $beatenToIt of games")
    }

    @Test
    fun `a dealer who counts second gets home in the play`() {
        val random = Random(1)
        repeat(20) {
            val seat = tossAt(117, 116, FullDeck.shuffled(random).take(6), isDealer = true)
            val odds = WinAnalyzer.tosses(seat).values.maxBy { it.win }
            assertTrue(odds.won(Stage.PLAY) > odds.won(Stage.SECOND_COUNT) + odds.won(Stage.CRIB), "${seat.hand}")
        }
        assertEquals("In the play", rightOption("When you count second"))
    }

    @Test
    fun `captions say what each player needs`() {
        val boards = allSteps.mapNotNull { it.step.shownFigure as? Figure.Board }
            .filter { it.caption.orEmpty().startsWith("You need") }
        boards.forEach {
            val needs = "You need ${GAME_POINTS - it.you}. The computer needs ${GAME_POINTS - it.computer}."
            assertEquals(needs, it.caption)
        }
        assertEquals(3, boards.size)
    }

    @Test
    fun `crib advice matches the averages`() {
        fun discardsIn(title: String) = (figureOf(title) as Figure.Table).rows.map { it.first }
        assertEquals("10 and king", discardsIn("What your crib likes").last())
        assertEquals(setOf("6 and queen", "9 and king"), discardsIn("What to give the computer").takeLast(2).toSet())

        val gifts = listOf(
            Rank.FIVE to Rank.TEN,
            Rank.SEVEN to Rank.EIGHT,
            Rank.THREE to Rank.THREE,
            Rank.NINE to Rank.KING,
        )
        val dullest = gifts.withIndex().minBy { (_, gift) -> CribAverages.of(gift.first, gift.second, ownCrib = false) }
        assertEquals(dullest.index, stepTitled<QuizStep>("The safest gift").answer)
        assertTrue(
            gifts.all { (a, b) -> CribAverages.of(a, b, ownCrib = false) > CribAverages.of(a, b, ownCrib = true) },
        )
    }

    @Test
    fun `answers in the play leave what the lesson warns about`() {
        fun replyScores(laid: String) = Rank.entries.associateWith { rank ->
            PegScorer.score(cardsOf(laid) + FullDeck.last { it.rank == rank }).map { it.kind }
        }
        assertTrue(replyScores("4H").values.none { PegKind.FIFTEEN in it })
        listOf("5C" to Rank.QUEEN, "6D" to Rank.NINE, "7S" to Rank.EIGHT, "9H 2D" to Rank.FOUR, "9H 3S" to Rank.THREE)
            .forEach { (laid, reply) -> assertTrue(PegKind.FIFTEEN in replyScores(laid).getValue(reply), laid) }
        assertEquals(setOf(Rank.KING), replyScores("9H KD").filterValues { it.isNotEmpty() }.keys)
        val runsAfterTen = replyScores("9H 10C").filterValues { PegKind.RUN in it }.keys
        assertEquals(setOf(Rank.EIGHT, Rank.JACK), runsAfterTen)
    }

    @Test
    fun `a hand brings in about what the lessons say`() {
        val hands = List(400) { playOut(Random(it)) }
        fun average(points: (GameState) -> Int) = hands.map(points).average()
        fun GameState.shown(turn: ShowTurn) = shownHand(turn).score.total

        val pegged = average { it.scores.you + it.scores.computer }
        val dealer = average { it.scores[it.dealer] + it.shown(ShowTurn.DEALER_HAND) + it.shown(ShowTurn.CRIB) }
        val other = average { it.scores[it.nonDealer] + it.shown(ShowTurn.NON_DEALER_HAND) }
        assertTrue(dealer in 15.5..17.5, "The dealer scores $dealer")
        assertTrue(other in 9.5..11.5, "The other player scores $other")
        assertTrue(pegged < (dealer + other) / 2, "$pegged points come from the play")
        assertTrue(hands.count { it.shown(ShowTurn.NON_DEALER_HAND) >= 5 } > hands.size * 2 / 3)
    }

    private val engine = GameEngine(Random(1))

    /** Plays one hand between two computer players, up to the show. */
    private fun playOut(random: Random): GameState {
        val player = ComputerPlayer(Level.STANDARD, random)
        var state = engine.newGame(Seat.YOU, FullDeck.shuffled(random))
        Seat.entries.forEach { seat ->
            state = engine.apply(state, GameAction.Discard(seat, player.chooseDiscard(state.viewFor(seat)))).state
        }
        state = engine.apply(state, GameAction.CutStarter).state
        while (state.phase == Phase.PLAY) {
            val seat = state.play!!.turn
            val action = if (state.mustSayGo(seat)) {
                GameAction.SayGo(seat)
            } else {
                GameAction.PlayCard(seat, player.choosePlay(state.viewFor(seat)))
            }
            state = engine.apply(state, action).state
        }
        return state
    }

    private fun playing(yourTurn: Boolean, hands: PerSeat<List<Card>>, sequence: String) = GameState(
        phase = Phase.PLAY,
        dealer = Seat.YOU,
        hands = hands,
        play = PlayState(if (yourTurn) Seat.YOU else Seat.COMPUTER, laid(Seat.COMPUTER, sequence)),
    )

    private fun startersOutside(hand: List<Card>) = FullDeck - hand.toSet()

    private fun rightOption(title: String) = stepTitled<QuizStep>(title).run { options[answer] }

    private fun figureOf(title: String): Figure = stepTitled<LessonStep>(title).shownFigure!!

    private fun scoreOf(title: String, isCrib: Boolean = false) = scoreOf(figureOf(title), isCrib)

    private fun scoreOf(figure: Figure, isCrib: Boolean = false) = when (figure) {
        is Figure.Cards -> HandScorer.score(figure.cards, figure.starter, isCrib)
        is Figure.Count -> HandScorer.score(figure.hand, figure.starter, figure.isCrib)
        else -> error("Nothing to count in $figure")
    }

    private fun pointsFor(title: String, kind: ShowKind, isCrib: Boolean = false): Int =
        scoreOf(title, isCrib).items.filter { it.kind == kind }.sumOf { it.points }

    /** What each card in a [Figure.Play] pegs. */
    private fun pointsAlong(title: String): List<Int> {
        val cards = (figureOf(title) as Figure.Play).sequence.map { it.card }
        return cards.indices.map { i -> PegScorer.score(cards.take(i + 1)).sumOf { it.points } }
    }

    private fun bestPoints(title: String): Int = stepTitled<PlayStep>(title).run {
        PegScorer.score(sequence.map { it.card } + answers.first()).sumOf { it.points }
    }
}
