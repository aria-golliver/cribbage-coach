package app.cribbagecoach.coach

import app.cribbagecoach.ai.PlayOption
import app.cribbagecoach.rules.COUNT_LIMIT
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.PegItem
import app.cribbagecoach.rules.PegScorer
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Rank

/**
 * What follows from laying the card in [option], worked out only from what the player in [view] can
 * see. [hidden] holds the cards the computer could still have.
 */
internal class CardOutlook(view: PlayerView, option: PlayOption, private val hidden: List<Card>) {
    val card: Card = option.card
    val count: Int = option.count
    val scores: List<PegItem> = option.scores
    val net: Double = option.net

    /** What the computer's next card pegs on average. */
    val replyPoints: Double = option.replyPoints

    private val sequence = view.sequence.map { it.card } + card
    val rest: List<Card> = view.hand - card

    /** Cards still in hand that could go on top of this one. */
    val fitting: List<Card> = rest.filter { it.fits() }

    /** True when the computer has said go or run out of cards, so it cannot answer. */
    val isAlone: Boolean = view.opponentSaidGo || view.opponentCards == 0

    /** True when this is sure to be the last card before the count restarts or the hand ends. */
    val earnsGo: Boolean = isAlone && fitting.isEmpty() && count < COUNT_LIMIT

    val pointsNow: Int = scores.sumOf { it.points } + if (earnsGo) 1 else 0

    val winsGame: Boolean = view.score + pointsNow >= GAME_POINTS

    /** Cards the computer might hold and could play next, with what each would peg. */
    val replies: Map<Rank, Int> =
        if (isAlone) emptyMap() else hidden.filter { it.fits() }.associate { it.rank to pegsAfter(it).total }

    /** The replies that would score straight away. */
    val threats: Map<Rank, Int> = replies.filterValues { it > 0 }

    /** How many of the hidden cards would score as a reply. */
    val danger: Int = hidden.count { it.rank in threats }

    /** Replies that could win the game for the computer, if need be with the point for the last card. */
    val fatalReplies: Set<Rank> = replies.filter { (rank, points) ->
        val total = count + rank.value
        val lastCard = if (total < COUNT_LIMIT && rest.none { total + it.rank.value <= COUNT_LIMIT }) 1 else 0
        view.opponentScore + points + lastCard >= GAME_POINTS
    }.keys

    /** The most the player could peg by going straight on alone, or null if they cannot go on. */
    val followUp: Int? = if (isAlone) fitting.maxOfOrNull { pegsAfter(it).total } else null

    /** The card in hand that would reach 31 from here if the computer let it. */
    val finisher: Card? = fitting.find { count + it.rank.value == COUNT_LIMIT }

    /** Whether the computer's 10, J, Q or K would make 15 or 31. */
    val invitesTenCard: Boolean = (count == 5 || count == 21) && threats.keys.any { it.isTenCard }

    /** What [next] would peg if the player went on with it straight after this card. */
    fun pegsAfter(vararg next: Card): List<PegItem> = PegScorer.score(sequence + next)

    /** What the computer's [reply] would peg. */
    fun pegsFor(reply: Rank): List<PegItem> = pegsAfter(Card(reply, card.suit))

    /** Every reply the computer might make, with the card that would score most in return. */
    fun answers(): List<Answer> = replies.keys.mapNotNull { rank ->
        val reply = Card(rank, card.suit)
        rest.filter { count + rank.value + it.rank.value <= COUNT_LIMIT }
            .map { Answer(rank, it, pegsAfter(reply, it)) }
            .maxByOrNull { it.pegs.total }
            ?.takeIf { it.pegs.isNotEmpty() }
    }

    private fun Card.fits(): Boolean = count + rank.value <= COUNT_LIMIT
}

/**
 * The unseen cards that the computer could still have. When it has said go, or stopped short of 31
 * with cards left, none of those cards would have fitted.
 */
internal fun PlayerView.hiddenCards(): List<Card> {
    val stuck = if (opponentSaidGo) finished + listOf(sequence) else finished
    val mostRoom = stuck.maxOfOrNull { COUNT_LIMIT - countWhenStuck(it) } ?: 0
    return unseen.filter { it.rank.value > mostRoom }
}

/** The count after the computer's last card and the one laid on it, if any: it could not play again. */
private fun PlayerView.countWhenStuck(laid: List<PlayedCard>): Int =
    laid.take(laid.indexOfLast { it.seat != seat } + 2).sumOf { it.card.rank.value }

/** A [card] ready for the computer's [reply], and what it would peg. */
internal data class Answer(val reply: Rank, val card: Card, val pegs: List<PegItem>)

internal val List<PegItem>.total: Int get() = sumOf { it.points }
