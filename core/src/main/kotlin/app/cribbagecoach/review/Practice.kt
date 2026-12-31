package app.cribbagecoach.review

import app.cribbagecoach.coach.Choice
import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.lessons.Drills
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayerView
import kotlinx.serialization.Serializable

/** Few enough to do every day. */
private const val QUESTIONS_A_DAY = 5

/** The costliest come up first, so at five a day any more than this would hardly ever be asked. */
private const val MISTAKES_KEPT = 60

/** Long enough that getting it right again takes more than remembering the answer. */
private const val REST_DAYS = 3

/** A position the player got wrong. It is learned once they get it right twice in a row, on different days. */
@Serializable
data class Mistake(
    val question: Question,
    /** The most it has cost to get this wrong, in terms of [Feedback.cost]. */
    val cost: Double,
    /** The day it comes up again. */
    val dueOn: Long,
    /** The day it was right for the first time, or null if it has not been since the player last got it wrong. */
    val rightOn: Long? = null,
)

/**
 * What the player practices from day to day: their own mistakes, and five questions each day. Days are numbers,
 * counted from 1970 in the player's own calendar.
 */
@Serializable
data class Practice(
    /** What is still to be learned, costliest first. */
    val mistakes: List<Mistake> = emptyList(),
    /** What was right on the last day that anything was, and needs no more practice. */
    val learned: List<Mistake> = emptyList(),
    /** The five that were started last. If that was yesterday, they can still be finished. */
    val five: Round? = null,
    /** The round of the player's own mistakes that was started last. */
    val own: Round? = null,
) {
    /** Today's five, or null if they have not been started. */
    fun fiveOn(today: Long): Round? = five?.takeIf { it.day == today }

    /**
     * Puts today's five together, unless that has been done: first the player's own mistakes that are due, then
     * new positions. Finding those takes a moment.
     */
    fun startFive(today: Long, drills: Drills): Practice {
        if (fiveOn(today) != null) return this
        val own = due(today).take(QUESTIONS_A_DAY)
        val new = List(QUESTIONS_A_DAY - own.size) { if (it % 2 == 0) drills.nextPlay() else drills.nextDiscard().view }
        return copy(five = Round(today, own + new.map { Question(it) }))
    }

    /** Starts a round of the player's own mistakes that are due. */
    fun startOwn(today: Long): Practice = copy(own = Round(today, due(today)))

    /** Starts a round of the mistakes from one game. What was right today is left out, unless that is all of them. */
    fun startOwn(today: Long, questions: List<Question>): Practice {
        val left = questions.filterNot { wasRight(it, today) }
        return copy(own = Round(today, left.ifEmpty { questions }))
    }

    /** Whether [question] was right the last time, if that was today. */
    private fun wasRight(question: Question, today: Long): Boolean =
        (mistakes + learned).find { it.isAbout(question.view) }?.rightOn == today

    private fun due(today: Long): List<Question> = mistakes.filter { it.dueOn <= today }.map { it.question }

    fun ownMistakes(today: Long): OwnMistakes {
        val due = due(today).size
        return OwnMistakes(due, resting = mistakes.size - due)
    }

    /** Takes in the costly choices of a game, even those that were taken back. */
    fun afterGame(choices: List<Choice>, today: Long): Practice =
        choices.filter { it.feedback.verdict == Verdict.COSTLY }.fold(this) { practice, choice ->
            practice.gotWrong(Question(choice.view, isFromGame = true), choice.feedback.cost, today)
        }

    /** Takes the answer to the question that is up in the [five]. Any other has been answered already. */
    fun answeredInFive(question: Question, feedback: Feedback, today: Long): Practice =
        if (question != five?.next) this
        else answered(question, feedback, today).copy(five = five.answered(question, feedback))

    /** The same for the round of the player's [own] mistakes. */
    fun answeredInOwn(question: Question, feedback: Feedback, today: Long): Practice =
        if (question != own?.next) this
        else answered(question, feedback, today).copy(own = own.answered(question, feedback))

    internal fun answered(question: Question, feedback: Feedback, today: Long): Practice =
        if (feedback.isRight) gotRight(question, today) else gotWrong(question, feedback.cost, today)

    /** The player has only just been told what was better, so it does not come up again today. */
    private fun gotWrong(question: Question, cost: Double, today: Long): Practice {
        val (before, others) = mistakes.partition { it.isAbout(question.view) }
        val mistake = Mistake(question, cost = maxOf(cost, before.maxOfOrNull { it.cost } ?: 0.0), dueOn = today + 1)
        return copy(mistakes = (others + mistake).sortedByDescending { it.cost }.take(MISTAKES_KEPT))
    }

    private fun gotRight(question: Question, today: Long): Practice {
        if (wasRight(question, today)) return this
        val mistake = mistakes.find { it.isAbout(question.view) } ?: Mistake(question, cost = 0.0, dueOn = today)
        val right = mistake.copy(dueOn = today + REST_DAYS, rightOn = today)
        return if (mistake in mistakes && mistake.rightOn == null) {
            copy(mistakes = mistakes.map { if (it == mistake) right else it })
        } else {
            copy(mistakes = mistakes - mistake, learned = learned.filter { it.rightOn == today } + right)
        }
    }
}

/** How many of the player's own mistakes are due, and how many come up again later. */
data class OwnMistakes(val due: Int, val resting: Int) {

    /** What the button for them says. */
    fun summary(): String = when {
        due == 1 -> "One choice to get right."
        due > 1 -> "$due choices to get right."
        resting == 1 -> "Nothing due today. One comes back in the next few days."
        else -> "Nothing due today. $resting come back in the next few days."
    }
}

private fun Mistake.isAbout(view: PlayerView): Boolean = question.view.inOrder() == view.inOrder()

/** It is the same position whichever of the two cards was picked first to be tossed. */
private fun PlayerView.inOrder(): PlayerView = copy(tossed = tossed.sortedWith(Card.ByRank))
