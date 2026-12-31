package app.cribbagecoach.session

import app.cribbagecoach.coach.Advice
import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.coach.Study
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.viewFor
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/** The coach thinks each choice through while the player does, and may still be thinking after that. */
@OptIn(ExperimentalCoroutinesApi::class)
class ThinkingTest {

    private fun coachWhoNeeds(time: Duration): suspend (PlayerView) -> Study = { view ->
        delay(time)
        LowCardCoach(view)
    }

    @Test
    fun `the coach studies every choice once, from the moment it is offered`() = runTest {
        for (coach in listOf(true, false)) {
            val studied = mutableListOf<PlayerView>()
            val sitting = Sitting(this, NewGame, Settings(coach = coach)) { view ->
                studied += view
                LowCardCoach(view)
            }
            RandomPlayer(sitting, Random(3)).playToTheEnd { table ->
                sitting.settings = sitting.settings.copy(countOwnHands = !sitting.settings.countOwnHands)
                if (table.canChoose) assertEquals(table.game.viewFor(Seat.YOU), studied.last())
            }
            assertEquals(studied.distinct(), studied)
        }
    }

    @Test
    fun `the coach does all of its thinking where it does not hold up the table`() = runTest {
        val elsewhere = OtherThread(StandardTestDispatcher(testScheduler))
        val sitting = Sitting(this, SavedGame(Hand.lead), thinking = elsewhere) { view ->
            elsewhere.assertInUse()
            val coach = LowCardCoach(view)
            object : Study {
                override fun hint() = coach.hint().also { elsewhere.assertInUse() }
                override fun feedback(cards: List<Card>) = coach.feedback(cards).also { elsewhere.assertInUse() }
            }
        }
        sitting.session.askForHint()
        sitting.settle()
        assertNotNull(sitting.table.hint)
        sitting.choose("10C")
        sitting.settle()
        assertNotNull(sitting.table.feedback)
    }

    /** Uses [dispatcher] as if it were a thread of its own, and knows whether it is running anything right now. */
    private class OtherThread(private val dispatcher: CoroutineDispatcher) : CoroutineDispatcher() {
        private var isInUse = false

        override fun dispatch(context: CoroutineContext, block: Runnable) = dispatcher.dispatch(context) {
            isInUse = true
            block.run()
            isInUse = false
        }

        fun assertInUse() = assertTrue(isInUse, "This would hold up the table")
    }

    @Test
    fun `with the coach off, its thinking holds nothing up`() = runTest {
        val quick = Sitting(this, NewGame, Settings(coach = false), study = coachWhoNeeds(Duration.ZERO))
        val slow = Sitting(this, NewGame, Settings(coach = false), study = coachWhoNeeds(1.hours))
        assertEquals(watch(quick), watch(slow))

        // Past the moment in which the final score is only there to be looked at.
        advanceTimeBy(1.seconds)
        assertFalse(slow.table.isStored, "A new game would replace this one before the coach has judged it")
        slow.settle()
        assertTrue(slow.table.isStored)
        assertEquals(quick.saves, slow.saves)
    }

    /** Plays a game with someone who tries something ten times a second, and returns what they see each time. */
    private fun TestScope.watch(sitting: Sitting): List<TableState> {
        val player = RandomPlayer(sitting, Random(7))
        val seen = mutableListOf<TableState>()
        while (sitting.table.scene != Scene.GAME_OVER) {
            seen += sitting.table
            player.takeTurn()
            advanceTimeBy(100.milliseconds)
        }
        return seen
    }

    @Test
    fun `a coach who is turned off while thinking says nothing`() = runTest {
        val afterMove = Sitting(this, SavedGame(Hand.lead), study = coachWhoNeeds(5.seconds))
        afterMove.choose("10C")
        advanceTimeBy(1.seconds)
        afterMove.settings = Settings(coach = false)
        afterMove.settle()
        assertNull(afterMove.table.feedback)
        assertTrue(afterMove.table.canChoose)
        assertEquals(Verdict.COSTLY, afterMove.choices.single().feedback.verdict)

        val afterAsking = Sitting(this, SavedGame(Hand.lead), study = coachWhoNeeds(5.seconds))
        afterAsking.session.askForHint()
        advanceTimeBy(1.seconds)
        afterAsking.settings = Settings(coach = false)
        afterAsking.settle()
        assertNull(afterAsking.table.hint)
        afterAsking.settings = Settings(coach = true)
        assertNotNull(afterAsking.table.hint, "The player did ask for it")
    }

    @Test
    fun `a game closed while the coach is thinking comes back as it was before the move`() = runTest {
        for (dispatcher in listOf(StandardTestDispatcher(testScheduler), UnconfinedTestDispatcher(testScheduler))) {
            val start = SavedGame(Hand.lead)
            val sitting =
                Sitting(this, start, Settings(coach = false), dispatcher = dispatcher, study = coachWhoNeeds(1.hours))
            sitting.choose("10C")
            advanceTimeBy(1.minutes)
            assertTrue(sitting.table.canChoose, "The computer has answered")

            sitting.close()
            sitting.settle()
            assertEquals(listOf(start), sitting.saves)
        }
    }

    @Test
    fun `nothing breaks down in silence, even if nobody is waiting for it`() = runTest {
        val speechless = object : Study {
            override fun hint(): Advice = error("No hint")
            override fun feedback(cards: List<Card>): Feedback = error("No comment")
        }
        val failures = mutableListOf<String?>()
        val handler = CoroutineExceptionHandler { _, failure -> failures += failure.message }

        fun playCard(study: (PlayerView) -> Study, store: (SavedGame) -> Unit = {}) {
            val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + Job() + handler)
            val coachOff = Settings(coach = false)
            val session = GameSession(SavedGame(Hand.lead), coachOff, scope, study = { study(it) }, onMove = store)
            advanceUntilIdle()
            session.tap(Card.parse("2S"))
            session.act()
            advanceUntilIdle()
        }
        playCard(study = { error("No idea") })
        playCard(study = { speechless })
        playCard(study = ::LowCardCoach, store = { error("No room") })
        assertEquals(listOf<String?>("No idea", "No comment", "No room"), failures)
    }
}
