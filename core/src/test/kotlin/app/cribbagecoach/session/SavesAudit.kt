package app.cribbagecoach.session

import app.cribbagecoach.coach.Choice
import app.cribbagecoach.rules.GameAction
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.viewFor
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Checks that the position and the choices belong together in every one of [saves]. */
internal fun assertInStep(saves: List<SavedGame>) {
    var hand = if (saves.first().game.phase == Phase.CUT_FOR_DEAL) 0 else 1
    for ((last, next) in saves.zipWithNext()) {
        assertEquals(oneStepFrom(last, next), next)
        if (next.game.phase == Phase.DISCARD && last.game.phase != Phase.DISCARD) hand++
        if (next.choices == last.choices) {
            assertFalse(isChosen(last.game, next.game), "A choice is missing between\n$last\nand\n$next")
        } else {
            assertEquals(last.game.viewFor(Seat.YOU), next.choices.last().view)
            assertEquals(hand, next.choices.last().hand)
        }
    }
}

/** What [next] has to be if only one thing has happened since [last]. */
private fun oneStepFrom(last: SavedGame, next: SavedGame): SavedGame {
    val choice = next.choices.lastOrNull()
    return when {
        next.seenNotes != last.seenNotes -> last.copy(seenNotes = last.seenNotes + next.seenNotes.last())
        choice == null || next.choices == last.choices -> last.copy(game = next.game)
        choice.takenBack -> last.copy(choices = last.choices + choice)
        // Either the choice is new, or it was on record as one that could still be taken back.
        else -> last.copy(
            game = last.game.after(choice.action),
            choices = if (next.choices.size > last.choices.size) last.choices + choice else last.choices.letStand(),
        )
    }
}

private val Choice.action: GameAction
    get() = if (view.isToss) GameAction.Discard(Seat.YOU, cards) else GameAction.PlayCard(Seat.YOU, cards.single())

private fun List<Choice>.letStand(): List<Choice> = dropLast(1) + last().copy(takenBack = false)

/** True if the player chose the move from [before] to [after]. */
private fun isChosen(before: GameState, after: GameState): Boolean {
    val gone = before.inHand(Seat.YOU).size - after.inHand(Seat.YOU).size
    return when (before.phase) {
        Phase.DISCARD -> gone > 0
        Phase.PLAY -> gone > 0 && before.playable(Seat.YOU).distinctBy { it.rank }.size > 1
        else -> false
    }
}
