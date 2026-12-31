package app.cribbagecoach.session

import app.cribbagecoach.ai.Level
import app.cribbagecoach.coach.Advice
import app.cribbagecoach.coach.Choice
import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.coach.GuideNote
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.ShowTurn
import kotlinx.serialization.Serializable

@Serializable
data class Settings(
    val level: Level = Level.EASY,
    /** Offer hints and comment on each move. */
    val coach: Boolean = true,
    /** Ask the player to count their own hands before showing the answer. */
    val countOwnHands: Boolean = false,
)

/** Everything needed to pick a game up again later. */
@Serializable
data class SavedGame(
    val game: GameState,
    /** A first game, with each stage explained as it comes up. */
    val guided: Boolean = false,
    /** Ids of the explanations the player has read. */
    val seenNotes: Set<String> = emptySet(),
    /** Every choice the player has made so far, oldest first. */
    val choices: List<Choice> = emptyList(),
)

/** Which part of the hand the table is showing. */
enum class Scene { CUT_FOR_DEAL, DISCARD, CUT_STARTER, PLAY, SHOW, GAME_OVER }

/** Points just scored. The [id] changes each time, so the same score twice running still shows. */
data class ScoreFlash(val id: Int, val seat: Seat, val points: Int)

/** The player's own count of the hand on show, next to what it is really worth. */
data class OwnCount(val turn: ShowTurn, val guess: Int, val actual: Int) {
    val isRight: Boolean get() = guess == actual
}

/** What the main button does. */
data class TableAction(val label: String, val enabled: Boolean = true)

/** The table as the player sees it. */
data class TableState(
    val game: GameState,
    val guided: Boolean = false,
    /** Lags behind [game] while a finished count or hand is left on the table. */
    val scene: Scene = Scene.CUT_FOR_DEAL,
    /** The cards face up in the current count, oldest first. */
    val laid: List<PlayedCard> = emptyList(),
    /** Cards tapped but not yet thrown or played, in the order they were tapped. */
    val selected: List<Card> = emptyList(),
    val action: TableAction = TableAction("", enabled = false),
    /** True while the player has a card to choose and nothing is in motion. */
    val canChoose: Boolean = false,
    /** True while the player is to enter their own count of the next hand. */
    val asksForCount: Boolean = false,
    val ownCount: OwnCount? = null,
    /** What has just happened, newest last. */
    val log: List<String> = emptyList(),
    /** What the last move alone added to the [log], for a screen reader. */
    val news: List<String> = emptyList(),
    val flash: ScoreFlash? = null,
    val canAskForHint: Boolean = false,
    val hint: Advice? = null,
    val feedback: Feedback? = null,
    /** True while the table waits after a costly move, which the player can still take back. */
    val canTakeBack: Boolean = false,
    /** An explanation that holds the game up until it is dismissed. */
    val note: GuideNote? = null,
    /** True once a finished game has been stored, so that another one can take its place. */
    val isStored: Boolean = false,
) {
    val count: Int get() = laid.sumOf { it.card.rank.value }
}
