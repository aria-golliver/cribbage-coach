package app.cribbagecoach.review

import app.cribbagecoach.ai.Level
import app.cribbagecoach.coach.Choice
import app.cribbagecoach.coach.Coach
import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.coach.Players
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.coach.computerPlayers
import app.cribbagecoach.coach.stepsFrom
import app.cribbagecoach.lessons.DiscardDrill
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.PlayerView
import kotlin.random.Random

/** A position that is the same for the same [number]. The tests decide for themselves what is right in it. */
internal fun position(number: Int): PlayerView {
    val hand = FullDeck.shuffled(Random(number)).take(6).sortedWith(Card.ByRank)
    return DiscardDrill(hand, isDealer = number % 2 == 0).view
}

internal fun comment(verdict: Verdict, cost: Double = 0.0) =
    Feedback(verdict, "A title", "A reason.", better = emptySet(), cost = cost)

/** What the player chose in [position] number [number]. */
internal fun choice(
    number: Int,
    verdict: Verdict,
    cost: Double = 0.0,
    hinted: Boolean = false,
    takenBack: Boolean = false,
): Choice {
    val view = position(number)
    return Choice(view, view.hand.take(2), comment(verdict, cost), hand = 1, hinted, takenBack)
}

/** A whole game in which you choose at random, with what the coach makes of each choice. */
internal fun randomGame(seed: Int): List<Choice> {
    val random = Random(seed)
    val choices = mutableListOf<Choice>()
    fun choose(view: PlayerView, cards: List<Card>): List<Card> {
        val hand = choices.count { it.isDiscard } + if (view.starter == null) 1 else 0
        choices += Choice(view, cards, Coach.study(view).feedback(cards), hand)
        return cards
    }
    val you = Players(
        discard = { choose(it, it.hand.shuffled(random).take(2)) },
        play = { choose(it, listOf(it.playable.random(random))).single() },
    )
    val engine = GameEngine(random)
    engine.stepsFrom(engine.newGame(), you, computerPlayers(random, Level.EASY)).last()
    return choices
}
