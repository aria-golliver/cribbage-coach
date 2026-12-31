package app.cribbagecoach.session

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.GameAction
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

@OptIn(ExperimentalCoroutinesApi::class)
class GameSessionTest {

    private fun newGame(seed: Int) = SavedGame(GameEngine(Random(seed)).newGame())

    private fun dealt(dealer: Seat, seed: Int = 1) =
        SavedGame(GameEngine().newGame(dealer, FullDeck.shuffled(Random(seed))))

    private fun TestScope.session(
        saved: SavedGame,
        settings: Settings = Settings(),
        seed: Int = 1,
        onMove: (SavedGame) -> Unit = {},
    ) = GameSession(saved, settings, this, Random(seed), onMove = onMove).also { advanceUntilIdle() }

    private var turns = 0

    /** Without this, a test would go on forever if the table stopped answering. */
    private fun countTurn() = assertTrue(turns++ < 10_000, "The game never ends")

    /** Does one sensible thing with whatever the table offers. */
    private fun TestScope.takeTurn(session: GameSession, random: Random) {
        countTurn()
        val table = session.table.value
        when {
            table.note != null -> session.dismissNote()
            table.asksForCount -> session.submitCount(random.nextInt(30))
            table.canChoose -> {
                val need = if (table.scene == Scene.DISCARD) 2 else 1
                table.game.playable(Seat.YOU).shuffled(random).take(need).forEach(session::tap)
                session.act()
            }
            else -> session.act()
        }
        advanceUntilIdle()
    }

    @Test
    fun `there is always a way forward, whatever the player does`() = runTest(timeout = 5.minutes) {
        for (seed in 1..12) {
            val random = Random(seed)
            val settings = Settings(coach = seed % 3 == 0, countOwnHands = seed % 2 == 0)
            val saved = if (seed % 4 == 0) dealt(Seat.COMPUTER, seed).copy(guided = true) else newGame(seed)
            val session = session(saved, settings, seed)
            while (session.table.value.scene != Scene.GAME_OVER) {
                val before = session.table.value
                assertTrue(
                    before.note != null || before.canChoose || before.asksForCount || before.action.enabled,
                    "Nothing to do in $before",
                )
                takeTurn(session, random)
                assertTrue(before != session.table.value, "Stuck in $before")
            }
            val game = session.table.value.game
            assertEquals(GAME_POINTS, game.scores[assertNotNull(game.winner)])
        }
    }

    @Test
    fun `a saved game carries on from any point`() = runTest {
        val random = Random(5)
        val moves = mutableListOf<SavedGame>()
        val session = session(newGame(5), onMove = moves::add)
        while (moves.size < 60 && session.table.value.scene != Scene.GAME_OVER) takeTurn(session, random)

        for (saved in moves) {
            val copy = Json.decodeFromString<SavedGame>(Json.encodeToString(saved))
            assertEquals(saved, copy)
            val restored = session(copy)
            val table = restored.table.value
            assertTrue(table.canChoose || table.action.enabled || table.isStored, "Stuck after restoring $saved")
            assertEquals(table.game.scores.you >= saved.game.scores.you, true)
        }
    }

    @Test
    fun `taps are ignored while the computer is playing`() = runTest {
        val session = session(dealt(Seat.YOU), Settings(coach = false))
        session.table.value.game.hands.you.take(2).forEach(session::tap)
        session.act()
        advanceTimeBy(10)

        val waiting = session.table.value
        assertFalse(waiting.canChoose)
        assertFalse(waiting.action.enabled)
        session.tap(waiting.game.hands.you.first())
        session.act()
        assertEquals(emptyList(), session.table.value.selected)
        advanceUntilIdle()
    }

    @Test
    fun `a third discard replaces the first one chosen`() = runTest {
        val session = session(dealt(Seat.YOU))
        val hand = session.table.value.game.hands.you
        hand.take(3).forEach(session::tap)
        assertEquals(hand.subList(1, 3), session.table.value.selected)
        session.tap(hand[1])
        assertEquals(listOf(hand[2]), session.table.value.selected)
        assertFalse(session.table.value.action.enabled)
    }

    @Test
    fun `a finished count stays on the table before it is cleared`() = runTest {
        val session = session(dealt(Seat.COMPUTER, seed = 3))
        val random = Random(3)
        while (session.table.value.scene != Scene.PLAY) takeTurn(session, random)
        var sawFinishedCount = false
        while (session.table.value.scene == Scene.PLAY) {
            countTurn()
            val table = session.table.value
            if (table.canChoose) session.tap(table.game.playable(Seat.YOU).first())
            session.act()
            repeat(80) {
                advanceTimeBy(100)
                val now = session.table.value
                if (now.scene == Scene.PLAY && now.laid.isNotEmpty() && now.laid != now.game.play?.sequence) {
                    sawFinishedCount = true
                    assertTrue(now.count in 1..31)
                }
            }
        }
        assertTrue(sawFinishedCount)
    }

    @Test
    fun `the coach speaks only when asked to`() = runTest {
        for (coach in listOf(true, false)) {
            val session = session(dealt(Seat.YOU), Settings(coach = coach))
            assertEquals(coach, session.table.value.canAskForHint)
            session.askForHint()
            advanceUntilIdle()
            assertEquals(coach, session.table.value.hint != null)

            // Going against the hint earns a comment; following it would only repeat the hint.
            val hinted = session.table.value.hint?.cards.orEmpty()
            session.table.value.game.hands.you.filter { it !in hinted }.take(2).forEach(session::tap)
            session.act()
            advanceUntilIdle()
            assertEquals(coach, session.table.value.feedback != null)
        }
    }

    @Test
    fun `the coach says why no other card could be played, unless there was no other`() = runTest {
        fun GameState.afterPlays(cards: String) =
            cardsOf(cards).fold(this) { game, card -> game.after(GameAction.PlayCard(game.play!!.turn, card)) }

        // The count is 25, so of the 5 and the 10 only the 5 fits.
        val oneFits = Hand.lead.afterPlays("2S JC 3H QC")
        val oneIsLeft = Hand.twentyOne.afterPlays("10C JC")
        val twoKingsAreLeft = Hand.toss.after(
            GameAction.Discard(Seat.YOU, cardsOf("2S 3H")),
            GameAction.Discard(Seat.COMPUTER, cardsOf("8H 8S")),
            GameAction.CutStarter,
        ).afterPlays("5D JC 10C").after(GameAction.SayGo(Seat.COMPUTER)).afterPlays("7C")

        val comments = listOf(oneFits to "5D", oneIsLeft to "5D", twoKingsAreLeft to "KH").map { (game, card) ->
            val sitting = Sitting(this, SavedGame(game))
            sitting.choose(card)
            sitting.settle()
            assertEquals(game.inHand(Seat.YOU) - Card.parse(card), sitting.table.game.inHand(Seat.YOU))
            sitting.table.feedback?.title
        }
        assertEquals(listOf("You chose ${cardsOf("5D")}", null, null), comments)
    }

    @Test
    fun `turning settings on takes effect at once`() = runTest {
        val session = session(dealt(Seat.YOU), Settings(coach = false))
        assertFalse(session.table.value.canAskForHint)
        session.settings = Settings(coach = true)
        assertTrue(session.table.value.canAskForHint)
    }

    @Test
    fun `turning the coach off takes its words off the table`() = runTest {
        val session = session(dealt(Seat.YOU))
        session.askForHint()
        advanceUntilIdle()
        assertNotNull(session.table.value.hint)
        session.settings = Settings(coach = false)
        assertNull(session.table.value.hint)

        session.settings = Settings(coach = true)
        session.table.value.game.hands.you.take(2).forEach(session::tap)
        session.act()
        advanceUntilIdle()
        assertNotNull(session.table.value.feedback)
        session.settings = Settings(coach = false)
        assertNull(session.table.value.feedback)
        assertNull(session.table.value.hint)
    }

    @Test
    fun `an explanation that has not been read comes back after a restart`() = runTest {
        var saved = GuidedGame
        val session = session(saved, onMove = { saved = it })
        val random = Random(2)
        var explained = 0
        while (session.table.value.scene != Scene.GAME_OVER) {
            val note = session.table.value.note
            if (note != null) {
                assertEquals(note, session(saved).table.value.note)
                explained++
            }
            takeTurn(session, random)
        }
        assertTrue(explained > 0, "Nothing was explained")
    }

    @Test
    fun `a guided game explains itself once and waits to be read`() = runTest {
        val seen = mutableListOf<String>()
        val session = session(GuidedGame)
        val random = Random(2)
        repeat(150) {
            session.table.value.note?.let { note ->
                assertFalse(session.table.value.canChoose, "Cards are live behind ${note.id}")
                assertFalse(session.table.value.action.enabled, "The button is live behind ${note.id}")
                seen += note.id
            }
            if (session.table.value.scene != Scene.GAME_OVER) takeTurn(session, random)
        }
        assertTrue(seen.isNotEmpty(), "Nothing was explained")
        assertEquals(seen.distinct(), seen)
    }

    @Test
    fun `a new setting does not bring the cards to life behind an explanation`() = runTest {
        val session = session(GuidedGame)
        val table = session.table.value
        assertNotNull(table.note)
        session.settings = Settings(countOwnHands = true)
        assertEquals(table, session.table.value)
    }

    @Test
    fun `counting your own hand compares the guess and scores the real points`() = runTest {
        val session = session(dealt(Seat.COMPUTER, seed = 4), Settings(countOwnHands = true))
        val random = Random(1)
        while (!session.table.value.asksForCount) takeTurn(session, random)

        val before = session.table.value.game
        assertEquals(Phase.SHOW, before.phase)
        val actual = before.shownHand(assertNotNull(before.nextCount)).score.total
        session.submitCount(29)
        advanceUntilIdle()

        val after = session.table.value
        assertEquals(OwnCount(assertNotNull(after.game.lastCounted).turn, 29, actual), after.ownCount)
        assertEquals(before.scores.you + actual, after.game.scores.you)
        assertNull(after.note)
        assertEquals(listOf("Your hand is worth 8."), after.log)

        session.act()
        advanceUntilIdle()
        assertNull(session.table.value.ownCount, "By now the table shows another hand")
    }

    @Test
    fun `a second tap on the button does not skip the hand that was just counted`() = runTest {
        val sitting = Sitting(this, SavedGame(Hand.lead.copy(phase = Phase.SHOW)))
        sitting.settle()
        for (counted in 1..3) {
            sitting.session.act()
            advanceTimeBy(300)
            sitting.session.act()
            sitting.settle()
            assertEquals(counted, sitting.table.game.counted)
        }
    }

    @Test
    fun `a second tap on the button does not skip the final score`() = runTest {
        val count = Hand.lead.copy(phase = Phase.SHOW, scores = PerSeat(GAME_POINTS - 1, 0))
        val sitting = Sitting(this, SavedGame(count))
        sitting.settle()
        sitting.session.act()
        advanceTimeBy(300)
        assertEquals(Seat.YOU, sitting.table.game.winner)
        assertFalse(sitting.table.isStored, "A new game can already take its place")
        sitting.settle()
        assertTrue(sitting.table.isStored)
    }

    @Test
    fun `a second tap on the button does not skip the cut for the deal`() = runTest {
        val sitting = Sitting(this, NewGame)
        sitting.pressTwice(this, GameSession::act)
        assertEquals(Scene.CUT_FOR_DEAL, sitting.table.scene)
        assertNotNull(sitting.table.game.dealCut)
    }

    @Test
    fun `a second tap that closes an explanation does not count the hand behind it`() = runTest {
        val sitting = Sitting(this, SavedGame(Hand.lead.copy(phase = Phase.SHOW), guided = true))
        sitting.settle()
        assertNotNull(sitting.table.note)
        sitting.pressTwice(this, GameSession::dismissNote)
        assertEquals(0, sitting.table.game.counted)
    }

    @Test
    fun `a second tap on the hint does not toss the cards already chosen`() = runTest {
        val sitting = Sitting(this, SavedGame(Hand.toss))
        cardsOf("5D KS").forEach(sitting.session::tap)
        sitting.pressTwice(this, GameSession::askForHint)
        assertNotNull(sitting.table.hint)
        assertEquals(Scene.DISCARD, sitting.table.scene)
    }

    @Test
    fun `a second tap on the button that asks for a count does not answer`() = runTest {
        val dealersTurn = Hand.lead.copy(phase = Phase.SHOW, dealer = Seat.YOU, counted = 1)
        val sitting = Sitting(this, SavedGame(dealersTurn), Settings(countOwnHands = true))
        sitting.settle()
        assertFalse(sitting.table.asksForCount, "The hand before is still up")
        sitting.pressTwice(this, GameSession::act) { submitCount(4) }
        assertTrue(sitting.table.asksForCount)
        assertEquals(1, sitting.table.game.counted)
        sitting.session.submitCount(4)
        sitting.settle()
        assertEquals(2, sitting.table.game.counted)
    }

    @Test
    fun `the first hand to count comes up together with the question`() = runTest {
        val beforeLastCard = Hand.twentyOne.copy(hands = PerSeat(cardsOf("2S 3H 5D"), cardsOf("7C 9D")))
        val sitting = Sitting(this, SavedGame(beforeLastCard), Settings(countOwnHands = true))
        sitting.choose("5D")
        while (sitting.table.scene == Scene.PLAY) advanceTimeBy(50)
        assertTrue(sitting.table.asksForCount)
    }

    /** Presses a button, and then quickly the [next] one that comes up in its place. */
    private fun Sitting.pressTwice(
        test: TestScope,
        press: GameSession.() -> Unit,
        next: GameSession.() -> Unit = GameSession::act,
    ) {
        session.press()
        test.advanceTimeBy(300)
        session.next()
        settle()
    }

    @Test
    fun `the news is only what the last move led to`() = runTest {
        val sitting = Sitting(this, SavedGame(Hand.twentyOne), Settings(coach = false))
        sitting.choose("5D")
        runCurrent()
        assertEquals(listOf("You play ${Card.parse("5D")}."), sitting.table.news)
        advanceTimeBy(1_000)
        assertEquals(listOf("The computer says \"go\".", "You peg 1 for the go."), sitting.table.news)
        assertEquals(3, sitting.table.log.size)
    }

    @Test
    fun `tapping the chosen card again plays it`() = runTest {
        val session = session(dealt(Seat.COMPUTER))
        val random = Random(1)
        while (!(session.table.value.scene == Scene.PLAY && session.table.value.canChoose)) takeTurn(session, random)
        val card: Card = session.table.value.game.playable(Seat.YOU).first()
        session.tap(card)
        assertEquals(listOf(card), session.table.value.selected)
        session.tap(card)
        advanceUntilIdle()
        assertTrue(card !in session.table.value.game.inHand(Seat.YOU))
    }
}
