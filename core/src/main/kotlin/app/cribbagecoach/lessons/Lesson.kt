package app.cribbagecoach.lessons

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayedCard

enum class Track { RULES, STRATEGY }

/** A few minutes on one idea, as a series of screens. */
data class Lesson(
    /** Progress is saved under this, so it must not change. */
    val id: String,
    val track: Track,
    val title: String,
    /** One line for the lesson list. */
    val summary: String,
    val steps: List<LessonStep>,
)

/** One screen of a lesson. Text is plain, with a blank line between paragraphs. */
sealed interface LessonStep {
    val title: String
    val text: String
}

/** Something to read, with a picture if it helps. */
data class ReadStep(
    override val title: String,
    override val text: String,
    val figure: Figure? = null,
) : LessonStep

/** Tap cards to find combinations. The step is done when every set in [answers] has been found. */
data class FindStep(
    override val title: String,
    override val text: String,
    /** Laid out in this order. A starter, if there is one, is set apart from the rest. */
    val cards: List<Card>,
    val starter: Card? = null,
    val answers: List<Set<Card>>,
    /** Shown when a wrong set is checked. */
    val hint: String,
    val success: String,
) : LessonStep

/** Work out a hand's score. The screen shows the full count afterwards. */
data class CountStep(
    override val title: String,
    override val text: String,
    val hand: List<Card>,
    val starter: Card,
    val isCrib: Boolean = false,
    /** Shown with the count once the learner has answered. */
    val explanation: String,
) : LessonStep

/** Choose two of six cards for the crib. */
data class DiscardStep(
    override val title: String,
    override val text: String,
    /** Shown when the answer depends on the scores. */
    val board: Figure.Board? = null,
    val hand: List<Card>,
    val isDealer: Boolean,
    val best: Set<Card>,
    val explanation: String,
) : LessonStep

/** Choose a card to play. */
data class PlayStep(
    override val title: String,
    override val text: String,
    /** Cards already laid since the count last restarted, oldest first. Empty for a lead. */
    val sequence: List<PlayedCard>,
    val hand: List<Card>,
    val answers: Set<Card>,
    /** Shown when another card is tried. */
    val hint: String,
    val explanation: String,
) : LessonStep

/** A multiple-choice question. */
data class QuizStep(
    override val title: String,
    override val text: String,
    val figure: Figure? = null,
    val options: List<String>,
    /** Index into [options]. */
    val answer: Int,
    val explanation: String,
) : LessonStep

/** A picture that goes with some text. */
sealed interface Figure {
    /** Cards in a row, with an optional starter set apart. Cards in [highlight] stand out. */
    data class Cards(
        val cards: List<Card>,
        val starter: Card? = null,
        val highlight: Set<Card> = emptySet(),
        val caption: String? = null,
    ) : Figure

    /** A hand and its itemised count. */
    data class Count(val hand: List<Card>, val starter: Card, val isCrib: Boolean = false) : Figure

    /** Cards laid in the play, each with the running count and anything it pegs. */
    data class Play(val sequence: List<PlayedCard>, val caption: String? = null) : Figure

    /** The board at these scores. The back pegs hide under the front ones, unless the scores before are given. */
    data class Board(
        val you: Int,
        val computer: Int,
        val caption: String? = null,
        val youBefore: Int = you,
        val computerBefore: Int = computer,
    ) : Figure

    /** Rows of something and what it is worth. */
    data class Table(val rows: List<Pair<String, String>>) : Figure
}
