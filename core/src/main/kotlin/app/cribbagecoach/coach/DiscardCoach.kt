package app.cribbagecoach.coach

import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.ai.DiscardOption
import app.cribbagecoach.ai.WinTable
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PlayerView
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** The most average points given up that still count as [Verdict.FINE]. */
private const val SMALL_COST = 1.5

/** Explains which two of the six cards in [view] should go to the crib. */
internal class DiscardCoach(private val view: PlayerView) : Study {
    private val options = DiscardAnalyzer.analyze(view.hand, view.isDealer)
    private val facts = DiscardFacts(view, options)
    private val endgame = if (view.isLate) DiscardEndgame(view, options, facts) else null
    private val best = endgame?.best ?: options.first()

    override fun hint() = Advice(
        title = "Toss ${best.toss.named()}",
        text = brief(endgame?.explain(best, "this toss", "You keep") ?: usualHint()),
        cards = best.toss.toSet(),
    )

    override fun feedback(cards: List<Card>): Feedback {
        val yours = options.first { it.toss.toSet() == cards.toSet() }
        val better = best.toss.toSet()
        val points = best.net - yours.net
        val cost = endgame?.cost(yours) ?: WinTable.worth(points, view)
        val verdict = if (endgame == null) verdictOn(points, TOO_CLOSE_TO_MATTER, SMALL_COST) else verdictOnGames(cost)
        return when (verdict) {
            Verdict.BEST -> Feedback(verdict, "Good toss", praise(yours), emptySet())
            Verdict.FINE -> {
                val title = "Tossing ${best.toss.named()} was slightly better"
                Feedback(verdict, title, correction(yours, cost), better, cost)
            }
            Verdict.COSTLY ->
                Feedback(verdict, "A better toss: ${best.toss.named()}", correction(yours, cost), better, cost)
        }
    }

    override val averages: List<TossAverage>
        get() = if (endgame == null) options.map { TossAverage(it.toss, sum(it)) } else emptyList()

    private fun sum(option: DiscardOption): String {
        val hand = tenths(option.averageHand)
        val total = tenths(option.net)
        // Rounded on its own, the crib would leave one sum in four off by a tenth.
        val crib = abs(total - hand)
        return "Hand ${hand.asPoints()}, ${if (view.isDealer) "plus" else "minus"} ${crib.asPoints()} for the crib, " +
            "comes to ${total.asPoints()}"
    }

    private fun usualHint(): List<String> =
        listOf(facts.held("You keep", best), facts.cribReason(best), facts.outlook(best))

    private fun praise(yours: DiscardOption): String {
        val last = if (yours == best) facts.prospect(yours) else facts.nextTo(best, yours)
        val usual = listOf(facts.held("You kept", yours), facts.cribReason(yours), last)
        return brief(endgame?.explain(yours, "your toss", "You kept") ?: usual)
    }

    private fun correction(yours: DiscardOption, cost: Double): String {
        val points = best.net - yours.net
        val size = when {
            endgame != null -> gamesLost("Your toss", cost)
            points <= SMALL_COST -> "The difference is only ${roughly(points)} on average."
            else -> "Your toss costs ${roughly(points)} on average."
        }
        val reasons = endgame?.correct(yours) ?: DiscardComparison(view.isDealer, best, yours).reasons()
        return brief(reasons, closing = size)
    }
}

private fun tenths(points: Double): Long = (points * 10).roundToLong()

/** Tenths of a point, written the way decimals are where the player lives. */
private fun Long.asPoints(): String = String.format(Locale.getDefault(), "%.1f", this / 10.0)
