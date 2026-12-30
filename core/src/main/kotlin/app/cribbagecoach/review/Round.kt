package app.cribbagecoach.review

import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.rules.PlayerView
import kotlinx.serialization.Serializable

/** A position to practice on: two cards to toss, or one to play. */
@Serializable
data class Question(
    val view: PlayerView,
    /** False for a position made up for practice, even one that the player has got wrong before. */
    val isFromGame: Boolean = false,
) {
    val isDiscard: Boolean get() = view.starter == null
}

/** Some questions to answer one after the other, and how that has gone so far. */
@Serializable
data class Round(
    /** The day it was put together. */
    val day: Long,
    val questions: List<Question>,
    /** Whether each answer so far was right. */
    val answers: List<Boolean> = emptyList(),
) {
    val done: Int get() = answers.size
    val right: Int get() = answers.count { it }

    /** The question that is up, or null when all have been answered. */
    val next: Question? get() = questions.getOrNull(done)

    /** Takes the answer to [question], unless another one is up. Then it has been answered already. */
    fun answered(question: Question, feedback: Feedback): Round =
        if (question == next) copy(answers = answers + feedback.isRight) else this
}

/** Practice is about the moves that cost games, so one that only costs a little is right. */
internal val Feedback.isRight: Boolean get() = verdict != Verdict.COSTLY
