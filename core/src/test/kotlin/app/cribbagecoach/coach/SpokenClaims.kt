package app.cribbagecoach.coach

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Suit
import kotlin.test.assertTrue

/** Matches one card as it is written in running text. */
const val CARD = "(?:10|[2-9AJQK])[♣♦♥♠]"

/** Matches one or more cards joined by commas and "and". */
const val CARDS = "$CARD(?:(?:, | and )$CARD)*"

/** Suits without the character that keeps phones from drawing them as emoji, for easier matching. */
fun String.plainSuits(): String = replace("\uFE0E", "")

/** Every card named in [text], in order. */
fun cardsIn(text: String): List<Card> = Regex(CARD).findAll(text.plainSuits()).map { match ->
    val rank = Rank.entries.first { it.label == match.value.dropLast(1) }
    Card(rank, Suit.entries.first { it.symbol.first() == match.value.last() })
}.toList()

/** The ranks in a phrase such as "an ace, a 4 or any 10, J, Q or K", leaving out anything in brackets. */
fun ranksIn(phrase: String): Set<Rank> = Regex("\\w+").findAll(phrase.replace(Regex("\\([^)]*\\)"), ""))
    .mapNotNull { word -> Rank.entries.find { word.value in listOf(it.label, it.longName) } }
    .toSet()

/**
 * What a player was told about a position. [claim] finds each place in the text that matches a
 * pattern and checks what the pattern captured.
 */
class Spoken(text: String, private val position: Any) {
    private val text = text.plainSuits()
    private val checked = mutableListOf<IntRange>()

    fun claim(pattern: String, isTrue: (List<String>) -> Boolean) {
        Regex(pattern).findAll(text).forEach { match ->
            assertTrue(isTrue(match.groupValues.drop(1)), "\"${match.value}\" is false in \"$text\"\n$position")
            checked += match.range
        }
    }

    /** Fails if there is a sentence that no claim looked at, so that a change of wording cannot slip past. */
    fun assertAllChecked() {
        Regex("[^.]+\\.").findAll(text).forEach { sentence ->
            assertTrue(checked.any { it.last in sentence.range }, "Nothing checks \"${sentence.value.trim()}\"")
        }
    }
}

fun assertReadable(title: String, text: String) {
    assertTrue(title.isNotBlank() && title.plainSuits().length <= 40, "Title: \"$title\"")
    assertTrue(text.isNotBlank() && text.length <= 260, "Text of ${text.length}: \"$text\"")
    assertTrue(text.split(". ").size <= 3, "Too many sentences: \"$text\"")
    assertTrue(text.endsWith(".") && ".." !in text && "  " !in text && "null" !in text, "Text: \"$text\"")
    assertTrue(Regex("(^|\\. )[a-z]").find(text) == null, "A sentence starts in lower case: \"$text\"")
}
