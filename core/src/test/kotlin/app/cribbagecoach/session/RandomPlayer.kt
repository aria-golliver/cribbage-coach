package app.cribbagecoach.session

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.viewFor
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What a player could tell about a choice of theirs, without the record. */
internal data class Memory(
    val view: PlayerView,
    val cards: List<Card>,
    val hinted: Boolean,
    val takenBack: Boolean = false,
)

/** Plays at random, takes back about half of all costly moves, and remembers every real choice. */
internal class RandomPlayer(private val sitting: Sitting, private val random: Random) {
    val memories = mutableListOf<Memory>()
    private var hasBeenTold = false
    private var before = sitting.table
    private var turns = 0

    /** Checks the table with [check] each time it waits for the player. */
    fun playToTheEnd(check: (TableState) -> Unit = {}) {
        while (sitting.table.scene != Scene.GAME_OVER) {
            val table = sitting.table
            check(table)
            takeTurn()
            sitting.settle()
            assertTrue(table != sitting.table, "Stuck in $table")
        }
    }

    /** Does one thing with whatever the table offers. That is nothing while something else is going on. */
    fun takeTurn() {
        assertTrue(turns++ < 20_000, "The game never ends")
        val table = sitting.table
        val session = sitting.session
        when {
            table.note != null -> session.dismissNote()
            table.canTakeBack && random.nextBoolean() -> takeBack()
            table.asksForCount -> session.submitCount(random.nextInt(30))
            table.canAskForHint && random.nextInt(4) == 0 -> askForHint()
            table.canChoose -> choose()
            else -> session.act()
        }
    }

    private fun askForHint() {
        sitting.session.askForHint()
        hasBeenTold = true
    }

    private fun choose() {
        before = sitting.table
        val view = before.game.viewFor(Seat.YOU)
        val cards = view.playable.shuffled(random).take(if (view.starter == null) 2 else 1)
        sitting.choose(cards)
        if (view.starter == null || view.playable.distinctBy { it.rank }.size > 1) {
            memories += Memory(view, cards, hasBeenTold)
        }
        hasBeenTold = false
    }

    private fun takeBack() {
        val comment = sitting.table.feedback
        sitting.session.takeBack()
        val expected = before.copy(
            hint = null, canAskForHint = false, feedback = comment, flash = null, news = emptyList(),
        )
        assertEquals(expected, sitting.table)
        memories[memories.lastIndex] = memories.last().copy(takenBack = true)
        hasBeenTold = true
    }
}
