package app.cribbagecoach.session

import app.cribbagecoach.coach.Choice
import app.cribbagecoach.coach.Coach
import app.cribbagecoach.coach.Study
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.PlayerView
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

/** Whole games with a player who does everything at random, and what they leave on record. */
@OptIn(ExperimentalCoroutinesApi::class)
class SimulatedGamesTest {

    /** Finds a third of all moves costly, for no reason. */
    private fun moodyCoach(random: Random) = { view: PlayerView ->
        LowCardCoach(view) { isLowest -> if (isLowest) Verdict.BEST else Verdict.entries.random(random) }
    }

    private fun start(seed: Int) = if (seed % 4 == 0) GuidedGame else NewGame

    private fun settings(random: Random) = Settings(coach = random.nextInt(4) > 0, countOwnHands = random.nextBoolean())

    /** Plays one game and returns the choices in it, after comparing them with what the player remembers. */
    private fun TestScope.play(
        seed: Int,
        study: (PlayerView) -> Study,
        check: (TableState) -> Unit = {},
    ): List<Choice> {
        val sitting = Sitting(this, start(seed), settings(Random(seed)), Random(seed), study = { study(it) })
        val player = RandomPlayer(sitting, Random(seed))
        player.playToTheEnd(check)
        assertInStep(sitting.saves)
        assertEquals(sitting.saves.last(), sitting.saves.single { it.game.phase == Phase.GAME_OVER })
        assertEquals(player.memories, sitting.choices.map { Memory(it.view, it.cards, it.hinted, it.takenBack) })
        return sitting.choices
    }

    @Test
    fun `the record is what the player remembers`() = runTest(timeout = 5.minutes) {
        var costlyEnds = 0
        for (seed in 1..300) {
            val choices = play(seed, moodyCoach(Random(seed))) { table ->
                if (table.canTakeBack && table.count > 0 && table.laid != table.game.play?.sequence) costlyEnds++
            }
            for (choice in choices) assertEquals("You chose ${choice.cards}", choice.feedback.title)
        }
        assertTrue(costlyEnds > 20, "Only $costlyEnds costly cards ended a count")
    }

    @Test
    fun `it is no different with the real coach`() = runTest(timeout = 5.minutes) {
        for (seed in 1..10) play(seed, Coach::study)
    }

    @Test
    fun `pressing everything at once does no more than pressing one button`() = runTest {
        for (seed in 1..20) {
            val (calm, hasty) = listOf(false, true).map { isHasty ->
                val sitting = Sitting(this, start(seed), random = Random(seed), study = moodyCoach(Random(seed)))
                val player = RandomPlayer(sitting, Random(seed))
                while (sitting.table.scene != Scene.GAME_OVER) {
                    player.takeTurn()
                    if (isHasty) pressEverything(sitting.session)
                    sitting.settle()
                }
                sitting.saves
            }
            assertEquals(calm, hasty)
        }
    }

    private fun pressEverything(session: GameSession) {
        session.act()
        session.takeBack()
        session.askForHint()
        session.submitCount(4)
        session.dismissNote()
    }

    @Test
    fun `a game can be closed after every single save`() = runTest {
        for (seed in 1..8) {
            val sitting = Sitting(this, start(seed), random = Random(seed), study = moodyCoach(Random(seed)))
            val player = RandomPlayer(sitting, Random(seed))
            sitting.closesAfterSaving = true
            while (sitting.saves.last().game.phase != Phase.GAME_OVER) {
                sitting.reopen()
                assertEquals(sitting.saves.last().game, sitting.table.game)
                assertEquals(sitting.choices.lastOrNull()?.takenBack == true, sitting.table.feedback != null)
                sitting.settle()
                while (sitting.isOpen) {
                    player.takeTurn()
                    sitting.settle()
                }
            }
            assertInStep(sitting.saves)
        }
    }

    @Test
    fun `anything can happen at any moment`() = runTest(timeout = 5.minutes) {
        for (dispatcher in listOf(StandardTestDispatcher(testScheduler), UnconfinedTestDispatcher(testScheduler))) {
            for (seed in 1..50) {
                val random = Random(seed)
                val study = moodyCoach(random)
                val sitting = Sitting(this, start(seed), Settings(), random, dispatcher) { view ->
                    delay(random.nextInt(3000).milliseconds)
                    study(view)
                }
                val player = RandomPlayer(sitting, random)
                while (sitting.saves.last().game.phase != Phase.GAME_OVER) {
                    when (random.nextInt(20)) {
                        0 -> sitting.reopen()
                        1, 2 -> sitting.settings = settings(random)
                        else -> player.takeTurn()
                    }
                    assertMakesSense(sitting)
                    advanceTimeBy(random.nextInt(1000).milliseconds)
                    assertMakesSense(sitting)
                }
                assertInStep(sitting.saves)
            }
        }
    }

    private fun assertMakesSense(sitting: Sitting) {
        val table = sitting.table
        val hasWords = table.hint != null || table.feedback != null || table.canAskForHint
        assertTrue(table.guided || sitting.settings.coach || !hasWords, "The coach is off in $table")
        assertEquals(table.canTakeBack, table.action == TableAction("Carry on"))
        if (table.canTakeBack) {
            assertEquals(Verdict.COSTLY, table.feedback?.verdict)
            assertNull(table.hint, "The screen would show this in place of the comment")
            assertTrue(!table.canChoose && !table.canAskForHint && table.note == null, "Not waiting in $table")
        }
    }
}
