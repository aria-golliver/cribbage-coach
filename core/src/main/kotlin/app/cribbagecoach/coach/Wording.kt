package app.cribbagecoach.coach

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.PegItem
import app.cribbagecoach.rules.PegKind
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.ShowItem
import app.cribbagecoach.rules.ShowKind
import kotlin.math.roundToInt

private const val MAX_SENTENCES = 3
private const val MAX_CHARACTERS = 260

/** Joins the first few sentences that fit on a phone, so the most important ones should come first. */
internal fun brief(sentences: List<String>, closing: String? = null): String {
    val ending = listOfNotNull(closing)
    val chosen = sentences.fold(emptyList<String>()) { chosen, sentence ->
        val longer = chosen + sentence + ending
        if (longer.size <= MAX_SENTENCES && longer.joinToString(" ").length <= MAX_CHARACTERS) chosen + sentence
        else chosen
    }
    return (chosen + ending).joinToString(" ")
}

/** "a", "a and b" or "a, b and c". */
internal fun List<String>.joined(conjunction: String = "and"): String =
    if (size < 2) joinToString() else dropLast(1).joinToString() + " $conjunction " + last()

/** "2♣ and K♦", low card first. */
internal fun List<Card>.named(): String = sortedWith(Card.ByRank).map(Card::toString).joined()

internal fun points(n: Int): String = if (n == 1) "1 point" else "$n points"

/** A difference between averages, rounded so that it reads as the estimate it is. */
internal fun roughly(difference: Double): String =
    if (difference < 0.75) "about half a point" else "about ${points(difference.roundToInt())}"

private val Rank.isNumber: Boolean get() = this in Rank.TWO..Rank.TEN

/** "7", "ace". */
internal val Rank.short: String get() = if (isNumber) label else longName

/** "a 7", "an 8", "an ace". */
internal val Rank.one: String get() = if (this == Rank.ACE || this == Rank.EIGHT) "an $short" else "a $short"

/** "7s", "queens". */
internal val Rank.many: String get() = if (isNumber) "${label}s" else pluralName

internal const val ANY_TEN_CARD = "any 10, J, Q or K"

internal val Rank.isTenCard: Boolean get() = value == 10

/** "a 4 or an 8", with the ten-cards rolled into one when they are all there. */
internal fun oneOf(ranks: Collection<Rank>): String {
    val (tens, others) = ranks.sorted().partition { it.isTenCard }
    val allTens = tens.size == Rank.entries.count { it.isTenCard }
    return (others.map { it.one } + if (allTens) listOf(ANY_TEN_CARD) else tens.map { it.one }).joined("or")
}

/** "two fifteens, a pair of 7s and a run (5-6-7)", for a hand that has no starter yet. */
internal fun List<ShowItem>.inWords(): String {
    fun cardsIn(kind: ShowKind) = filter { it.kind == kind }.map { it.cards }

    val fifteens = cardsIn(ShowKind.FIFTEEN).size
    val runs = cardsIn(ShowKind.RUN)
    return buildList {
        if (fifteens > 0) add(counted(fifteens, "a fifteen", "fifteens"))
        cardsIn(ShowKind.PAIR).forEach { alike ->
            val rank = alike.first().rank
            add(if (alike.size == 2) "a pair of ${rank.many}" else "${inWords(alike.size)} ${rank.many}")
        }
        if (runs.isNotEmpty()) add("${counted(runs.size, "a run", "runs")} (${runs.first().asRun()})")
        cardsIn(ShowKind.FLUSH).forEach { add("a flush (four ${it.first().suit.longName})") }
    }.joined()
}

/** "5-6-7", lowest first. */
internal fun List<Card>.asRun(): String = sortedWith(Card.ByRank).joinToString("-") { it.rank.label }

/** Why a reply scores: "makes 15 and a pair" or "a run, 3-4-5-6 in any order". */
internal fun List<PegItem>.asReason(): String = map { item ->
    when (item.kind) {
        PegKind.FIFTEEN -> "makes 15"
        PegKind.THIRTY_ONE -> "makes 31"
        PegKind.PAIR -> "a pair"
        PegKind.PAIR_ROYAL -> "three in a row"
        PegKind.DOUBLE_PAIR_ROYAL -> "four in a row"
        PegKind.RUN -> "a run, ${item.cards.asRun()}" + if (item.cards.isLaidInOrder()) "" else " in any order"
        PegKind.GO, PegKind.LAST_CARD, PegKind.HEELS -> error("${item.kind} is not scored by laying a card")
    }
}.joined()

private fun List<Card>.isLaidInOrder(): Boolean {
    val ranks = map { it.rank }
    return ranks == ranks.sorted() || ranks == ranks.sortedDescending()
}

private fun counted(n: Int, one: String, many: String): String = if (n == 1) one else "${inWords(n)} $many"

private fun inWords(n: Int): String =
    listOf("no", "one", "two", "three", "four").getOrElse(n) { "$n" }

internal fun String.capitalized(): String = replaceFirstChar { it.uppercase() }
