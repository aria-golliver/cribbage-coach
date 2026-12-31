package app.cribbagecoach.session

import app.cribbagecoach.ai.Level
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** The table after a costly move. The coach here finds everything costly but the lowest cards. */
@OptIn(ExperimentalCoroutinesApi::class)
class CostlyMoveTest {

    private val costlyMoves = listOf(Hand.toss to "10C KS", Hand.lead to "10C", Hand.twentyOne to "10C")

    private fun TestScope.waiting(game: GameState, cards: String): Sitting {
        val sitting = Sitting(this, SavedGame(game))
        sitting.choose(cards)
        sitting.settle()
        assertTrue(sitting.table.canTakeBack, "$cards in $game")
        return sitting
    }

    @Test
    fun `the table waits for the player, however long it takes`() = runTest {
        for ((game, cards) in costlyMoves) {
            val sitting = waiting(game, cards)
            val table = sitting.table
            assertEquals(Verdict.COSTLY, table.feedback?.verdict)
            assertEquals(TableAction("Carry on"), table.action)
            assertFalse(table.canChoose || table.canAskForHint || table.asksForCount)
            assertEquals(game.inHand(Seat.YOU) - cardsOf(cards).toSet(), table.game.inHand(Seat.YOU))

            table.game.inHand(Seat.YOU).forEach(sitting.session::tap)
            sitting.session.askForHint()
            sitting.session.submitCount(4)
            advanceTimeBy(1.hours)
            assertEquals(table, sitting.table)
        }
    }

    @Test
    fun `a card that ends the count stays on the table until the player carries on`() = runTest {
        val sitting = waiting(Hand.twentyOne, "10C")
        assertEquals(31, sitting.table.count)
        assertEquals(2, sitting.table.game.scores.you)
        assertEquals(ScoreFlash(id = 1, Seat.YOU, points = 2), sitting.table.flash)

        sitting.session.act()
        runCurrent()
        assertEquals(emptyList(), sitting.table.laid)
        assertNull(sitting.table.feedback)
        assertFalse(sitting.table.canTakeBack)
        advanceTimeBy(1.seconds)
        assertEquals(1, sitting.table.game.inHand(Seat.COMPUTER).size, "The computer takes too long to answer")
    }

    @Test
    fun `every comment comes right after the card, while that is still on the table`() = runTest {
        for (verdict in Verdict.entries) {
            val sitting = Sitting(this, SavedGame(Hand.twentyOne), study = { view -> LowCardCoach(view) { verdict } })
            sitting.choose("10C")
            if (verdict == Verdict.COSTLY) advanceTimeBy(500.milliseconds) else runCurrent()
            assertEquals(verdict, sitting.table.feedback?.verdict)
            assertEquals(31, sitting.table.count)
        }
    }

    @Test
    fun `taking a move back restores the table and keeps the comment`() = runTest {
        for ((game, cards) in costlyMoves) {
            val sitting = Sitting(this, SavedGame(game))
            val before = sitting.table
            sitting.choose(cards)
            sitting.settle()
            val comment = assertNotNull(sitting.table.feedback)

            sitting.session.takeBack()
            assertEquals(before.copy(feedback = comment, canAskForHint = false, news = emptyList()), sitting.table)
            sitting.session.askForHint()
            advanceTimeBy(1.hours)
            assertNull(sitting.table.hint)

            comment.better.forEach(sitting.session::tap)
            assertEquals(comment, sitting.table.feedback)
            sitting.session.act()
            sitting.settle()
            assertNull(sitting.table.feedback, "The player was told this already")
            assertNotEquals(game, sitting.table.game)
        }
    }

    @Test
    fun `every costly move can be taken back`() = runTest {
        val sitting = Sitting(this, SavedGame(Hand.lead))
        for (card in listOf("10C", "5D", "10C")) {
            sitting.choose(card)
            sitting.settle()
            assertEquals("You chose ${cardsOf(card)}", sitting.table.feedback?.title)
            sitting.session.takeBack()
            assertEquals(Hand.lead, sitting.table.game)
        }
        sitting.choose("5D")
        sitting.settle()
        sitting.session.act()
        sitting.settle()

        assertEquals(cardsOf("10C 5D 10C 5D"), sitting.choices.map { it.cards.single() })
        assertEquals(listOf(true, true, true, false), sitting.choices.map { it.takenBack })
        assertEquals(listOf(false, true, true, true), sitting.choices.map { it.hinted })
    }

    @Test
    fun `nothing else stops the table`() = runTest {
        for (verdict in listOf(Verdict.BEST, Verdict.FINE)) {
            val sitting = Sitting(this, SavedGame(Hand.lead), study = { view -> LowCardCoach(view) { verdict } })
            sitting.choose("10C")
            sitting.settle()
            assertEquals(verdict, sitting.table.feedback?.verdict)
            assertTrue(sitting.table.canChoose)
        }

        val withoutCoach = Sitting(this, SavedGame(Hand.lead), Settings(coach = false))
        withoutCoach.choose("10C")
        withoutCoach.settle()
        assertNull(withoutCoach.table.feedback)
        assertTrue(withoutCoach.table.canChoose)

        val asTold = Sitting(this, SavedGame(Hand.lead), study = { view -> LowCardCoach(view) { Verdict.COSTLY } })
        asTold.session.askForHint()
        asTold.settle()
        asTold.choose("2S")
        asTold.settle()
        assertNull(asTold.table.feedback)
        assertTrue(asTold.table.canChoose)
    }

    @Test
    fun `turning the coach off carries on, but other settings change nothing`() = runTest {
        for ((game, cards) in costlyMoves) {
            val sitting = waiting(game, cards)
            val table = sitting.table
            for (settings in listOf(Settings(Level.STANDARD), Settings(countOwnHands = true))) {
                sitting.settings = settings
                sitting.settle()
                assertEquals(table, sitting.table)
            }

            sitting.settings = Settings(coach = false)
            assertNull(sitting.table.feedback)
            assertFalse(sitting.table.canTakeBack)
            sitting.settle()
            assertNotEquals(table.game, sitting.table.game)
            assertFalse(sitting.choices.single().takenBack)
        }
    }

    @Test
    fun `in a guided game the coach stays, whatever the settings`() = runTest {
        val sitting = Sitting(this, SavedGame(Hand.lead, guided = true), Settings(coach = false))
        while (sitting.table.note != null) {
            sitting.session.dismissNote()
            sitting.settle()
        }
        sitting.choose("10C")
        sitting.settle()
        val table = sitting.table
        assertTrue(table.canTakeBack)
        sitting.settings = Settings(coach = false, countOwnHands = true)
        assertEquals(table, sitting.table)
    }

    @Test
    fun `pressing a button twice does no more than pressing it once`() = runTest {
        for (dispatcher in listOf(StandardTestDispatcher(testScheduler), UnconfinedTestDispatcher(testScheduler))) {
            val sitting = Sitting(this, SavedGame(Hand.lead), dispatcher = dispatcher)
            sitting.choose("10C")
            sitting.session.act()
            advanceTimeBy(300.milliseconds)
            sitting.session.act()
            sitting.settle()
            assertTrue(sitting.table.canTakeBack, "The comment was skipped")

            sitting.session.takeBack()
            sitting.session.takeBack()
            sitting.session.act()
            assertEquals(Hand.lead, sitting.table.game)

            sitting.choose("10C")
            sitting.settle()
            sitting.session.act()
            sitting.session.act()
            sitting.session.takeBack()
            sitting.settle()
            assertTrue(sitting.table.canChoose)
            assertEquals(3, sitting.table.game.inHand(Seat.YOU).size)
            assertEquals(listOf(true, false), sitting.choices.map { it.takenBack })
        }
    }

    @Test
    fun `a game closed while the table waits comes back as it was before the move`() = runTest {
        for ((game, cards) in costlyMoves) {
            val sitting = waiting(game, cards)
            val comment = sitting.table.feedback
            sitting.reopen()
            assertEquals(game, sitting.table.game)
            assertEquals(comment, sitting.table.feedback)
            assertFalse(sitting.table.canTakeBack || sitting.table.canAskForHint)
            assertTrue(sitting.choices.single().takenBack)

            sitting.choose(cards)
            sitting.settle()
            sitting.session.act()
            sitting.settle()
            assertEquals(listOf(true, false), sitting.choices.map { it.takenBack })
            assertEquals(listOf(false, true), sitting.choices.map { it.hinted })
            assertEquals(listOf(1, 1), sitting.choices.map { it.hand })
        }
    }
}
