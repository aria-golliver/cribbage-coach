package app.cribbagecoach.rules

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Hands worked out by hand. In every one the computer deals, so you lead and it owns the crib. */
class GameEngineTest {

    private val engine = GameEngine(Random(1))

    /** A hand up to the cut, then played one action at a time. */
    private inner class Table(
        yours: String,
        theirs: String,
        starter: String = "8D",
        scores: PerSeat<Int> = PerSeat(0, 0),
    ) {
        var state: GameState
        var events: List<GameEvent> = emptyList()

        init {
            val yourToss = cardsOf("8H 8S")
            val theirToss = cardsOf("7H 7S")
            val yourSix = cardsOf(yours) + yourToss
            val theirSix = cardsOf(theirs) + theirToss
            val top = yourSix.zip(theirSix).flatMap { (first, second) -> listOf(first, second) } + Card.parse(starter)
            state = engine.newGame(Seat.COMPUTER, top + (FullDeck - top.toSet())).copy(scores = scores)
            act(GameAction.Discard(Seat.YOU, yourToss))
            act(GameAction.Discard(Seat.COMPUTER, theirToss))
            act(GameAction.CutStarter)
        }

        fun act(action: GameAction) {
            val step = engine.apply(state, action)
            state = step.state
            events = step.events
        }

        fun you(card: String) = act(GameAction.PlayCard(Seat.YOU, Card.parse(card)))
        fun computer(card: String) = act(GameAction.PlayCard(Seat.COMPUTER, Card.parse(card)))
        fun computerSaysGo() = act(GameAction.SayGo(Seat.COMPUTER))

        fun assertScores(you: Int, computer: Int) = assertEquals(PerSeat(you, computer), state.scores)
        fun pegged(): List<Pair<PegKind, Int>> =
            events.filterIsInstance<GameEvent.Pegged>().flatMap { it.items }.map { it.kind to it.points }
    }

    @Test
    fun `the lower cut deals and a tie is cut again`() {
        var ties = 0
        repeat(500) { seed ->
            val engine = GameEngine(Random(seed))
            var state = engine.newGame()
            do {
                assertFailsWith<IllegalStateException> { engine.apply(state, GameAction.Deal) }
                val step = engine.apply(state, GameAction.CutForDeal)
                state = step.state
                val (you, computer) = checkNotNull(state.dealCut)
                assertNotEquals(you, computer)
                val dealer = when {
                    you.rank.order < computer.rank.order -> Seat.YOU
                    computer.rank.order < you.rank.order -> Seat.COMPUTER
                    else -> null
                }
                assertEquals(listOf<GameEvent>(GameEvent.DealCut(PerSeat(you, computer), dealer)), step.events)
                assertEquals(dealer != null, state.dealSettled)
                if (dealer == null) ties++ else assertEquals(dealer, state.dealer)
            } while (!state.dealSettled)
            assertFailsWith<IllegalStateException> { engine.apply(state, GameAction.CutForDeal) }
            assertEquals(state.dealer, engine.apply(state, GameAction.Deal).state.dealer)
        }
        assertTrue(ties > 0)
    }

    @Test
    fun `a stacked deck is dealt one card at a time, non-dealer first`() {
        val state = engine.newGame(Seat.YOU, FullDeck)
        assertEquals(cardsOf("AC 3C 5C 7C 9C JC"), state.hands.computer)
        assertEquals(cardsOf("2C 4C 6C 8C 10C QC"), state.hands.you)
        assertEquals(FullDeck.drop(12), state.deck)
        assertEquals(Phase.DISCARD, state.phase)
    }

    @Test
    fun `a stacked deck must hold all 52 cards`() {
        assertFailsWith<IllegalArgumentException> { engine.newGame(Seat.YOU, FullDeck.drop(1)) }
        assertFailsWith<IllegalArgumentException> { engine.newGame(Seat.YOU, FullDeck.drop(1) + FullDeck[1]) }
        assertFailsWith<IllegalArgumentException> { engine.newGame(Seat.YOU, FullDeck + FullDeck[0]) }
    }

    @Test
    fun `a discard is exactly two different cards`() {
        val state = engine.newGame(Seat.YOU, FullDeck)
        val first = state.hands.you.first()
        val wrong = listOf(emptyList(), listOf(first), listOf(first, first), state.hands.you.take(3))
        for (cards in wrong) {
            assertFailsWith<IllegalArgumentException>("$cards") {
                engine.apply(state, GameAction.Discard(Seat.YOU, cards))
            }
        }
    }

    @Test
    fun `listing one of two cards twice is not a legal discard`() {
        val state = engine.newGame(Seat.YOU, FullDeck)
        val (first, second) = state.hands.you
        assertFailsWith<IllegalArgumentException> {
            engine.apply(state, GameAction.Discard(Seat.YOU, listOf(first, second, second)))
        }
    }

    @Test
    fun `the player who has no cards left is skipped and the other keeps leading`() {
        val table = Table(yours = "10C 10D AH 9S", theirs = "JH QD KS KC")
        table.you("10C")
        table.computer("JH")
        table.you("10D")
        table.computerSaysGo()
        table.assertScores(0, 0)
        table.you("AH")
        assertEquals(listOf(PegKind.THIRTY_ONE to 2), table.pegged())
        assertEquals(GameEvent.CountRestarted(Seat.COMPUTER), table.events.last())

        table.computer("QD")
        table.you("9S")
        assertEquals(Seat.COMPUTER, table.state.play?.turn)
        table.computer("KS")
        assertEquals(listOf(PegKind.GO to 1), table.pegged())
        assertEquals(GameEvent.CountRestarted(Seat.COMPUTER), table.events.last())

        // Two kings in a row, but the count went back to zero in between.
        table.computer("KC")
        assertEquals(listOf(PegKind.LAST_CARD to 1), table.pegged())
        assertEquals(GameEvent.PlayFinished, table.events.last())
        assertEquals(Phase.SHOW, table.state.phase)
        table.assertScores(2, 2)
    }

    @Test
    fun `cards laid either side of a go still make a pair`() {
        val table = Table(yours = "10C 4H 4D 3S", theirs = "KD QC JH 9S")
        table.you("10C")
        table.computer("KD")
        table.you("4H")
        table.computerSaysGo()
        assertEquals(listOf<GameEvent>(GameEvent.SaidGo(Seat.COMPUTER)), table.events)
        table.you("4D")
        assertEquals(listOf(PegKind.PAIR to 2), table.pegged())
        assertEquals(Seat.YOU, table.state.play?.turn)
        table.you("3S")
        assertEquals(listOf(PegKind.THIRTY_ONE to 2), table.pegged())
        assertEquals(Seat.COMPUTER, table.state.play?.turn)
        table.computer("QC")
        table.computer("JH")
        table.computer("9S")
        table.assertScores(4, 1)
    }

    @Test
    fun `a go is one point when neither player can lay another card`() {
        val table = Table(yours = "KC QH 4S 2D", theirs = "KD 10S 9D 6C")
        table.you("KC")
        table.computer("KD")
        table.you("QH")
        assertEquals(Seat.COMPUTER, table.state.play?.turn)
        table.computerSaysGo()
        val expected = listOf(
            GameEvent.SaidGo(Seat.COMPUTER),
            GameEvent.Pegged(Seat.YOU, listOf(PegItem(PegKind.GO, 1, cardsOf("QH")))),
            GameEvent.CountRestarted(Seat.COMPUTER),
        )
        assertEquals(expected, table.events)
        table.assertScores(1, 2)
    }

    @Test
    fun `31 with the very last card is two points and not three`() {
        val table = Table(yours = "KC QH 4S 2D", theirs = "KD 10S 9D 6C")
        table.you("KC")
        table.computer("KD")
        table.you("QH")
        table.computerSaysGo()
        table.computer("10S")
        table.you("4S")
        table.computer("9D")
        table.you("2D")
        table.computer("6C")
        assertEquals(listOf(PegKind.THIRTY_ONE to 2), table.pegged())
        assertEquals(Phase.SHOW, table.state.phase)
        table.assertScores(1, 4)
    }

    @Test
    fun `heels gives the dealer two`() {
        val table = Table(yours = "10C 4H 4D 3S", theirs = "KD QC JH 9S", starter = "JD")
        assertEquals(listOf(PegKind.HEELS to 2), table.pegged())
        table.assertScores(0, 2)
        assertEquals(Seat.YOU, table.state.play?.turn)
    }

    @Test
    fun `heels can win the game before a card is played`() {
        val table = Table(
            yours = "10C 4H 4D 3S", theirs = "KD QC JH 9S", starter = "JD", scores = PerSeat(120, 120),
        )
        table.assertScores(120, 121)
        assertEquals(PerSeat(0, 120), table.state.backPegs)
        assertEquals(GameEvent.GameWon(Seat.COMPUTER, Skunk.NONE), table.events.last())
        assertEquals(Phase.GAME_OVER, table.state.phase)
        assertFailsWith<IllegalStateException> { table.you("10C") }
    }

    @Test
    fun `a card that wins leaves no point for last card`() {
        fun pairAfterGo(yourScore: Int) =
            Table(yours = "10C 4H 4D 10S", theirs = "KD QC JH 9S", scores = PerSeat(yourScore, 100)).apply {
                you("10C")
                computer("KD")
                you("4H")
                computerSaysGo()
                you("4D")
            }

        val wonByPair = pairAfterGo(yourScore = 119)
        assertEquals(listOf(PegKind.PAIR to 2), wonByPair.pegged())
        assertEquals(GameEvent.GameWon(Seat.YOU, Skunk.NONE), wonByPair.events.last())

        val wonByGo = pairAfterGo(yourScore = 118)
        assertEquals(listOf(PegKind.PAIR to 2, PegKind.GO to 1), wonByGo.pegged())
        assertEquals(GameEvent.GameWon(Seat.YOU, Skunk.NONE), wonByGo.events.last())
        assertEquals(PerSeat(120, 0), wonByGo.state.backPegs)
        wonByGo.assertScores(121, 100)
    }

    @Test
    fun `counting stops as soon as somebody wins`() {
        val table = Table(yours = "10C 4H 4D 3S", theirs = "KD QC JH 9S")
        val show = table.state.copy(phase = Phase.SHOW, scores = PerSeat(120, 120), counted = 0)
        val step = engine.apply(show, GameAction.Count)
        assertEquals(PerSeat(121, 120), step.state.scores)
        assertEquals(Seat.YOU, step.state.winner)
        assertFailsWith<IllegalStateException> { engine.apply(step.state, GameAction.Count) }
        assertFailsWith<IllegalStateException> { engine.apply(step.state, GameAction.Deal) }
    }

    @Test
    fun `a loser short of 91 is skunked and short of 61 doubly so`() {
        val expected = mapOf(
            120 to Skunk.NONE, 91 to Skunk.NONE, 90 to Skunk.SKUNK, 61 to Skunk.SKUNK,
            60 to Skunk.DOUBLE_SKUNK, 0 to Skunk.DOUBLE_SKUNK,
        )
        for ((losing, skunk) in expected) {
            val table = Table(yours = "10C 4H 4D 3S", theirs = "KD QC JH 9S")
            val show = table.state.copy(phase = Phase.SHOW, scores = PerSeat(120, losing))
            assertEquals(Skunk.NONE, show.skunk)
            val step = engine.apply(show, GameAction.Count)
            assertEquals(skunk, step.state.skunk, "$losing")
            assertEquals(GameEvent.GameWon(Seat.YOU, skunk), step.events.last())
        }
    }
}
