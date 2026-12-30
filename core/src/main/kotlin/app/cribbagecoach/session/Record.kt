package app.cribbagecoach.session

import app.cribbagecoach.coach.Choice
import app.cribbagecoach.rules.GameState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

/**
 * Stores a game as it goes along, together with every choice the player makes in it.
 *
 * A choice is stored with what the coach makes of it. The game does not wait for the coach to work that out, but
 * the record does, and every save is made from the one before it. So the position and the choices that are stored
 * always belong together, even if the game is closed while the coach is still thinking.
 */
internal class Record(
    saved: SavedGame,
    private val scope: CoroutineScope,
    private val store: (SavedGame) -> Unit,
) {
    private var latest: Deferred<SavedGame> = CompletableDeferred(saved)

    fun noteSeen(id: String) = save { it.copy(seenNotes = it.seenNotes + id) }

    /** The game went on to [game] without the player choosing anything. */
    fun moved(game: GameState) = save { it.copy(game = game) }

    /** The player's [choice] led to [game]. */
    fun chose(choice: MadeChoice, game: GameState) =
        if (choice.isReal) save { it.adding(choice).copy(game = game) } else moved(game)

    /** The player can still take [choice] back. Until they decide it counts as taken back, and has led nowhere. */
    fun choseForNow(choice: MadeChoice) = save { it.adding(choice, takenBack = true) }

    /** The player lets the last choice stand after all, and it led to [game]. */
    fun letStand(game: GameState) =
        save { it.copy(game = game, choices = it.choices.dropLast(1) + it.choices.last().copy(takenBack = false)) }

    /** Waits until everything so far has been stored. */
    suspend fun catchUp() = latest.join()

    private fun save(change: suspend (SavedGame) -> SavedGame) {
        val last = latest
        latest = scope.async { change(last.await()).also(store) }
    }

    private suspend fun SavedGame.adding(made: MadeChoice, takenBack: Boolean = false): SavedGame {
        val last = choices.lastOrNull()
        // Every hand starts with a toss, but a toss that was taken back is made again in the same hand.
        val startsHand = last == null || (made.view.starter == null && !last.takenBack)
        val hand = (last?.hand ?: 0) + if (startsHand) 1 else 0
        val choice = Choice(made.view, made.cards, made.feedback.await(), hand, made.isHinted, takenBack)
        return copy(choices = choices + choice)
    }
}
