package app.cribbagecoach.coach

import app.cribbagecoach.rules.COUNT_LIMIT
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PegItem
import app.cribbagecoach.rules.PegKind
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.Rank

/** Cards this low can be led without risking 15, and still fit when the count is high. */
internal const val LOW_CARD = 4

/** A reply worth this much deserves a warning even after a play that scores. */
internal const val BIG_REPLY = 4

/** With this much room or less under 31, the computer may well have to say go. */
private const val SMALL_ROOM = 5

/** The most cards to list by name in one sentence. */
private const val SHORT_LIST = 4

internal fun worthSaving(card: Card): String =
    "Small cards like $card are worth saving for when nothing else fits under 31."

/** Things worth telling a learner about a card they could lay. Each is null unless it is true of the position. */
internal class PlayFacts(private val view: PlayerView, private val all: List<CardOutlook>) {

    fun scoring(outlook: CardOutlook): String? {
        val card = outlook.card
        val pegs = outlook.scores
        return when {
            pegs.isNotEmpty() && outlook.earnsGo -> "$card ${pegs.asDeed()}, plus 1 for the last card."
            pegs.isNotEmpty() -> "$card ${pegs.asDeed()}."
            outlook.earnsGo && view.hand.size == 1 && view.opponentCards == 0 ->
                "$card is the last card of the hand, which scores 1 point."
            outlook.earnsGo -> "Nobody can add to $card without passing 31, so it scores 1 point as the last card."
            else -> null
        }
    }

    /** What the player could lay next when the computer cannot answer. */
    fun followOn(outlook: CardOutlook): String? {
        val next = outlook.fitting.maxByOrNull { outlook.pegsAfter(it).total } ?: return null
        val pegs = outlook.pegsAfter(next)
        return when {
            !outlook.isAlone -> null
            pegs.isEmpty() -> "The computer cannot answer, so you can play again."
            else -> "The computer cannot answer, so next your $next ${pegs.asDeed()}."
        }
    }

    fun thirtyOneBeatsGo(outlook: CardOutlook): String? {
        val short = all.filter { it.count < COUNT_LIMIT }
        return "Stopping short of 31 would earn only 1 point."
            .takeIf { outlook.isAlone && outlook.count == COUNT_LIMIT && short.isNotEmpty() }
            ?.takeIf { short.all { it.scores.isEmpty() && (it.followUp ?: 0) == 0 } }
    }

    /** For the end of the game, when the computer is close enough to win with its next card. */
    fun gameAtStake(outlook: CardOutlook): String? {
        val replies = outlook.fatalReplies
        return when {
            all.all { it.fatalReplies.isEmpty() } -> null
            replies.isEmpty() -> "Nothing the computer could play on ${outlook.card} would win it the game right away."
            replies.size > SHORT_LIST -> "${winners(outlook).capitalized()} could win the game for the computer."
            // It says "only" because this speaks for the card, and "only any 10" would not be English.
            else -> "Only ${winners(outlook).replace("any", "a")} would win the computer the game right away."
        }
    }

    /** "a 3 on A♠", for the replies that could win the game for the computer. There has to be one. */
    fun winners(outlook: CardOutlook): String {
        val replies = outlook.fatalReplies
        return "${if (replies.size > SHORT_LIST) "many cards" else oneOf(replies)} on ${outlook.card}"
    }

    fun safeLead(outlook: CardOutlook): String? =
        "${outlook.card} is a safe lead: the computer cannot make 15 on a 4 or lower."
            .takeIf { view.sequence.isEmpty() && !outlook.isAlone && outlook.count <= LOW_CARD }
            ?.takeIf { outlook.fatalReplies.isEmpty() }

    /** Leading from a pair: if the computer matches the card, the other one makes three in a row. */
    fun pairTrap(outlook: CardOutlook): String? {
        val rank = outlook.card.rank
        return outlook.answers()
            .find { view.sequence.isEmpty() && it.reply == rank && it.card.rank == rank }
            ?.let { "If the computer pairs your ${outlook.card}, your other ${rank.short} ${it.pegs.asDeed()}." }
    }

    fun answerToTenCard(outlook: CardOutlook): String? {
        val tens = outlook.answers().filter { it.reply.isTenCard }
        val card = tens.map { it.card }.distinct().singleOrNull() ?: return null
        val total = outlook.count + 10 + card.rank.value
        return "If the computer plays a 10, J, Q or K, your $card makes $total."
            .takeIf { total == 15 || total == COUNT_LIMIT }
            ?.takeIf { outlook.fatalReplies.none { it.isTenCard } }
    }

    fun answerToThreat(outlook: CardOutlook): String? {
        val answer = outlook.answers()
            .filter { it.reply in outlook.threats && it.reply != outlook.card.rank && it.pegs.total > 2 }
            .maxByOrNull { it.pegs.total }
            ?: return null
        return "If the computer scores with ${answer.reply.one}, your ${answer.card} ${answer.pegs.asDeed()}."
    }

    /** For a card that scores more straight away than this one but is no better in the end. */
    fun passedUp(outlook: CardOutlook): String? = showier(outlook)?.let { showy ->
        val drawback = when {
            showy.net >= outlook.net -> "but it comes out about even in the end"
            else -> bigReply(showy) ?: "but it comes out behind over the rest of the play"
        }
        wouldScore(showy, drawback)
    }

    /** The same if the reply is what is wrong with it, whatever the averages say. */
    fun trap(outlook: CardOutlook): String? =
        showier(outlook)?.let { showy -> bigReply(showy)?.let { wouldScore(showy, it) } }

    private fun showier(outlook: CardOutlook): CardOutlook? =
        all.maxBy { it.pointsNow }.takeIf { it.pointsNow > outlook.pointsNow }

    private fun wouldScore(showy: CardOutlook, drawback: String): String =
        "Playing ${showy.card} instead would score ${points(showy.pointsNow)}, $drawback."

    private fun bigReply(showy: CardOutlook): String? {
        val (rank, worth) = showy.threats.maxByOrNull { it.value } ?: return null
        return "but then ${rank.one} would give the computer $worth (${showy.pegsFor(rank).asReason()})"
            .takeIf { worth >= BIG_REPLY }
    }

    fun savedFive(outlook: CardOutlook): String? =
        "Leading a 5 would let $ANY_TEN_CARD make 15."
            .takeIf { view.sequence.isEmpty() && !outlook.invitesTenCard && all.any { it.invitesTenCard } }

    fun avoidedCount(outlook: CardOutlook): String? =
        all.find { it.invitesTenCard && !outlook.invitesTenCard }?.run {
            "Playing $card instead would leave the count at $count, where $ANY_TEN_CARD makes ${count + 10}."
        }

    fun tenCardThreat(outlook: CardOutlook): String =
        "${outlook.card} leaves the count at ${outlook.count}, and then $ANY_TEN_CARD makes ${outlook.count + 10}."

    fun fewThreats(outlook: CardOutlook): String? = when {
        outlook.replies.isEmpty() || outlook.replies.keys == outlook.threats.keys -> null
        outlook.threats.isEmpty() && highCount(outlook) != null -> null
        outlook.threats.isEmpty() ->
            "After ${outlook.card}, nothing the computer could play next makes 15, 31, a pair or a run."
        outlook.threats.size <= 2 ->
            "After ${outlook.card}, the computer's next card scores only if it is ${scorers(outlook)}."
        else -> fewestThreats(outlook)
    }

    fun fewestThreats(outlook: CardOutlook): String? {
        val others = all.filter { it.card.rank != outlook.card.rank }
        return "Fewer cards score for the computer after ${outlook.card} than after anything else you could play."
            .takeIf { others.isNotEmpty() && others.all { it.danger > outlook.danger } }
    }

    /** "a 2 (makes 15, for 2) or a 5 (a run, 3-4-5-6 in any order, for 4)" */
    fun scorers(outlook: CardOutlook): String =
        outlook.threats.keys
            .groupBy { outlook.pegsFor(it).run { "${asReason()}, for $total" } }
            .map { (reason, ranks) -> "${oneOf(ranks)} ($reason)" }
            .joined("or")

    /**
     * The replies that would cost the most, if any of them is worth at least [worth] points. Null when
     * one could win the game, because [gameAtStake] says so.
     */
    fun risk(outlook: CardOutlook, worth: Int): String? {
        val most = outlook.threats.values.maxOrNull() ?: return null
        if (most < worth || outlook.fatalReplies.isNotEmpty()) return null
        val ranks = outlook.threats.filterValues { it == most }.keys
        val names = if (ranks == setOf(outlook.card.rank)) "another ${outlook.card.rank.short}" else oneOf(ranks)
        val reason = ranks.map { outlook.pegsFor(it).asReason() }.distinct().singleOrNull()?.let { " ($it)" }.orEmpty()
        return "The risk is $names, worth $most points to the computer$reason."
    }

    /** A high count is good for the player: it is what makes the computer say go. Null if it is not high. */
    fun highCount(outlook: CardOutlook): String? {
        val room = COUNT_LIMIT - outlook.count
        if (outlook.isAlone || room !in 1..9) return null
        val reward = finish(outlook) ?: "that is worth at least 1 point to you"
        return "The count becomes ${outlook.count}" + when {
            outlook.replies.isEmpty() ->
                ", too high for any card the computer can still have, so it must say go, and $reward."
            room > SMALL_ROOM -> ", too high for the computer to add a 10, J, Q or K."
            room == 1 -> ", so without an ace the computer must say go, and $reward."
            else -> ", so without ${Rank.entries[room - 1].one} or lower the computer must say go, and $reward."
        }
    }

    fun readyForGo(outlook: CardOutlook): String? =
        finish(outlook)
            ?.takeIf { outlook.replies.isNotEmpty() && COUNT_LIMIT - outlook.count > SMALL_ROOM }
            ?.let { "If the computer has to say go, $it." }

    private fun finish(outlook: CardOutlook): String? =
        outlook.finisher?.let { "your $it ${outlook.pegsAfter(it).asDeed()}" }

    fun wastedLowCard(outlook: CardOutlook): String? =
        worthSaving(outlook.card).takeIf { outlook.card.rank.value <= LOW_CARD && outlook.pointsNow == 0 }

    fun savedLowCards(outlook: CardOutlook): String? {
        val low = view.playable.filter { it.rank.value <= LOW_CARD }
        return if (low.isEmpty() || outlook.card in low) null
        else "You keep ${low.named()} for later, when only small cards fit under 31."
    }

    /** "makes 15 and pairs the 5 for 4 points" */
    private fun List<PegItem>.asDeed(): String {
        val deeds = map { it.asDeed() }
        val rest = deeds.drop(1).map { it.removePrefix("makes ") }
        return "${(deeds.take(1) + rest).joined()} for ${points(total)}"
    }

    private fun PegItem.asDeed(): String {
        val rank = cards.last().rank
        return when (kind) {
            PegKind.FIFTEEN -> "makes 15"
            PegKind.THIRTY_ONE -> "makes 31"
            PegKind.PAIR -> "pairs the ${rank.short}"
            PegKind.PAIR_ROYAL -> "makes three ${rank.many} in a row"
            PegKind.DOUBLE_PAIR_ROYAL -> "makes four ${rank.many} in a row"
            PegKind.RUN -> "makes a run (${cards.asRun()})"
            PegKind.GO, PegKind.LAST_CARD, PegKind.HEELS -> error("$kind is not scored by laying a card")
        }
    }
}
