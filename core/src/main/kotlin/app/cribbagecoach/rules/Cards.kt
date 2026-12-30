package app.cribbagecoach.rules

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** The text variation selector: without it some phones draw ♥ and ♠ as emoji. */
private const val AS_TEXT = "\uFE0E"

enum class Suit(val symbol: String, val longName: String, val letter: Char) {
    CLUBS("♣$AS_TEXT", "clubs", 'C'),
    DIAMONDS("♦$AS_TEXT", "diamonds", 'D'),
    HEARTS("♥$AS_TEXT", "hearts", 'H'),
    SPADES("♠$AS_TEXT", "spades", 'S');

    val isRed: Boolean get() = this == DIAMONDS || this == HEARTS
}

enum class Rank(
    /** Position in a run: ace is 1 and king is 13. */
    val order: Int,
    val label: String,
    val longName: String,
    val pluralName: String,
) {
    ACE(1, "A", "ace", "aces"),
    TWO(2, "2", "two", "twos"),
    THREE(3, "3", "three", "threes"),
    FOUR(4, "4", "four", "fours"),
    FIVE(5, "5", "five", "fives"),
    SIX(6, "6", "six", "sixes"),
    SEVEN(7, "7", "seven", "sevens"),
    EIGHT(8, "8", "eight", "eights"),
    NINE(9, "9", "nine", "nines"),
    TEN(10, "10", "ten", "tens"),
    JACK(11, "J", "jack", "jacks"),
    QUEEN(12, "Q", "queen", "queens"),
    KING(13, "K", "king", "kings");

    /** What the card adds to a fifteen or to the count: face cards are worth ten. */
    val value: Int get() = if (order > 10) 10 else order
}

@Serializable(with = CardSerializer::class)
data class Card(val rank: Rank, val suit: Suit) {
    /** Compact form for saved games and tests, such as "5H" or "10S". */
    val code: String get() = rank.label + suit.letter

    /** What a screen reader says: "five of hearts". */
    val spokenName: String get() = "${rank.longName} of ${suit.longName}"

    override fun toString(): String = rank.label + suit.symbol

    companion object {
        /** Low to high, for laying a hand out in order. */
        val ByRank: Comparator<Card> = compareBy({ it.rank }, { it.suit })

        fun parse(code: String): Card {
            val suit = Suit.entries.find { it.letter == code.lastOrNull() }
            val rank = Rank.entries.find { it.label == code.dropLast(1) }
            require(suit != null && rank != null) { "Not a card: \"$code\"" }
            return Card(rank, suit)
        }
    }
}

/** Parses a list of card codes separated by spaces: `cardsOf("5H 5D 5S JC")`. */
fun cardsOf(codes: String): List<Card> =
    codes.split(' ').filter { it.isNotBlank() }.map(Card::parse)

val FullDeck: List<Card> = Suit.entries.flatMap { suit -> Rank.entries.map { rank -> Card(rank, suit) } }

object CardSerializer : KSerializer<Card> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("Card", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Card) = encoder.encodeString(value.code)
    override fun deserialize(decoder: Decoder): Card = Card.parse(decoder.decodeString())
}
