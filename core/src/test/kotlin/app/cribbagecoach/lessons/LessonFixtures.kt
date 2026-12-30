package app.cribbagecoach.lessons

import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Seat

internal data class Placed<T : LessonStep>(val lesson: Lesson, val step: T) {
    override fun toString() = "${lesson.id}: ${step.title}"
}

internal val allSteps: List<Placed<LessonStep>> =
    Lessons.all.flatMap { lesson -> lesson.steps.map { Placed(lesson, it) } }

internal inline fun <reified T : LessonStep> stepsOfType(): List<Placed<T>> =
    allSteps.mapNotNull { (lesson, step) -> (step as? T)?.let { Placed(lesson, it) } }

internal inline fun <reified T : LessonStep> stepTitled(title: String): T =
    allSteps.map { it.step }.filterIsInstance<T>().single { it.title == title }

internal val LessonStep.shownFigure: Figure?
    get() = when (this) {
        is ReadStep -> figure
        is QuizStep -> figure
        else -> null
    }

/** Everything the learner can read in a step, apart from its title. */
internal val LessonStep.copy: List<String>
    get() = listOf(text) + when (this) {
        is ReadStep -> emptyList()
        is FindStep -> listOf(hint, success)
        is CountStep -> listOf(explanation)
        is DiscardStep -> listOf(explanation)
        is PlayStep -> listOf(hint, explanation)
        is QuizStep -> options + explanation
    } + shownFigure?.copy.orEmpty()

private val Figure.copy: List<String>
    get() = when (this) {
        is Figure.Cards -> listOfNotNull(caption)
        is Figure.Play -> listOfNotNull(caption)
        is Figure.Board -> listOfNotNull(caption)
        is Figure.Table -> rows.flatMap { it.toList() }
        is Figure.Count -> emptyList()
    }

internal fun PlayStep.view(): PlayerView = PlayerView(
    seat = Seat.YOU,
    isDealer = sequence.firstOrNull()?.seat == Seat.COMPUTER,
    score = 0,
    opponentScore = 0,
    hand = hand,
    tossed = emptyList(),
    starter = null,
    sequence = sequence,
    finished = emptyList(),
    opponentCards = 4 - sequence.laidBy(Seat.COMPUTER),
    opponentSaidGo = false,
)

internal fun List<PlayedCard>.laidBy(seat: Seat): Int = count { it.seat == seat }
