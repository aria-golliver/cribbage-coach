package app.cribbagecoach.review

import app.cribbagecoach.ai.Level
import app.cribbagecoach.coach.Choice
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Seat
import kotlinx.serialization.Serializable

/** How many choices to look at again: few enough to remember. */
private const val LOOK_AT_AGAIN = 3

/** A finished game, kept so that the player can look back on it. */
@Serializable
data class GameRecord(
    /** Milliseconds since 1970. Games are kept under this, as no two can end at once. */
    val endedAt: Long,
    val scores: PerSeat<Int>,
    val level: Level,
    /** What the player chose, in order. A game that began in an older version of the app lacks its first choices. */
    val choices: List<Choice> = emptyList(),
) {
    val winner: Seat get() = if (scores.you > scores.computer) Seat.YOU else Seat.COMPUTER

    /** The choices that were not taken back. */
    val stood: List<Choice> get() = choices.filterNot { it.takenBack }

    val takenBack: Int get() = choices.size - stood.size

    /** How often the player asked for a hint. The choice after a move taken back is marked as hinted without that. */
    val hints: Int
        get() = choices.indices.count { choices[it].hinted && choices.getOrNull(it - 1)?.takenBack != true }

    /** How many of the choices that stood were as good as any. */
    val asGoodAsAny: Int get() = stood.count { it.feedback.verdict == Verdict.BEST }

    /** The ones to look at again, costliest first. Empty if nothing costly stood. */
    val costliest: List<Choice>
        get() = stood.filter { it.feedback.verdict == Verdict.COSTLY }
            .sortedByDescending { it.feedback.cost }
            .take(LOOK_AT_AGAIN)

    /** What to practice on: every position with a costly choice, even one that was taken back. */
    val mistakes: List<Question>
        get() = choices.filter { it.feedback.verdict == Verdict.COSTLY }.map { Question(it.view, isFromGame = true) }
            .distinct()

    /** What there is to say about the choices as a whole, right above the [costliest]. */
    fun summary(): String {
        val total = stood.size
        val sentences = buildList {
            when {
                total == 0 -> add("This game began in an older version of the app, which did not keep your choices.")
                asGoodAsAny == total -> add("All $total of your choices were as good as any.")
                else -> add("$asGoodAsAny of your $total choices were as good as any.")
            }
            when {
                asGoodAsAny == total -> Unit
                costliest.size == 1 -> add("This one cost you the most.")
                costliest.size > 1 -> add("These ${costliest.size} cost you the most.")
                total - asGoodAsAny == 1 -> add("The other one did not cost you much.")
                else -> add("None of the others cost you much.")
            }
            if (hints > 0) add("You asked for a hint ${times(hints)}.")
            if (takenBack > 0) add(if (takenBack == 1) "You took one move back." else "You took $takenBack moves back.")
        }
        return sentences.joinToString(" ")
    }
}

private fun times(n: Int): String = when (n) {
    1 -> "once"
    2 -> "twice"
    else -> "$n times"
}
