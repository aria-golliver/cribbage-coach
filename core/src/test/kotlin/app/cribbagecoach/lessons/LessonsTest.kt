package app.cribbagecoach.lessons

import app.cribbagecoach.rules.Card
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class LessonsTest {

    @Test
    fun `rules come before strategy`() {
        assertEquals(Lessons.all.sortedBy { it.track }, Lessons.all)
        assertEquals(Track.entries.toSet(), Lessons.all.map { it.track }.toSet())
    }

    @Test
    fun `lessons can be told apart and found by id`() {
        assertEquals(Lessons.all.size, Lessons.all.map { it.id }.toSet().size)
        assertEquals(Lessons.all.size, Lessons.all.map { it.title }.toSet().size)
        assertEquals(allSteps.size, allSteps.map { it.step.title }.toSet().size)
        Lessons.all.forEach { assertSame(it, Lessons.byId(it.id)) }
        assertNull(Lessons.byId("no-such-lesson"))
    }

    @Test
    fun `lessons are short and mostly interactive`() {
        Lessons.all.forEach { assertTrue(it.steps.size in 5..8, "${it.id} has ${it.steps.size} steps") }
        val handsOn = Lessons.all.count { lesson -> lesson.steps.count { it !is ReadStep } * 2 >= lesson.steps.size }
        assertTrue(handsOn >= Lessons.all.size - 1, "Only $handsOn lessons are at least half interactive")
    }

    @Test
    fun `copy fits on a phone`() {
        Lessons.all.forEach { lesson ->
            assertTrue(lesson.title.length <= 40, lesson.title)
            assertTrue(lesson.summary.length <= 60, lesson.summary)
        }
        allSteps.forEach { placed ->
            assertTrue(placed.step.title.length <= 40, "$placed")
            placed.step.copy.forEach { assertTrue(wordsIn(it) <= 60, "$placed has ${wordsIn(it)} words: $it") }
        }
        stepsOfType<QuizStep>().forEach { placed ->
            placed.step.options.forEach { assertTrue(it.length <= 45, "$placed: $it") }
        }
        Endgame.hands.forEach { hand ->
            assertTrue(hand.title.length <= 40, hand.title)
            listOf(hand.intro, hand.takeaway).forEach {
                assertTrue(wordsIn(it) <= 45, "${hand.id} has ${wordsIn(it)} words: $it")
            }
        }
    }

    @Test
    fun `copy is plain text`() {
        val unwanted = Regex("""[^\x20-\x7E\n]|[!*_#`]| {2}| - |--""")
        val copy = Lessons.all.flatMap { listOf(it.title, it.summary) } +
            allSteps.flatMap { it.step.copy + it.step.title } +
            Endgame.hands.flatMap { listOf(it.title, it.intro, it.takeaway) }
        copy.forEach { text ->
            assertTrue(text.isNotBlank() && text == text.trim(), "\"$text\"")
            assertNull(unwanted.find(text)?.value, text)
        }
    }

    @Test
    fun `no card appears twice in a step`() {
        allSteps.forEach { placed -> cardsShownIn(placed.step).forEach { assertEquals(it.distinct(), it, "$placed") } }
    }

    @Test
    fun `highlighted cards are in the figure`() {
        allSteps.forEach { placed ->
            val figure = placed.step.shownFigure as? Figure.Cards ?: return@forEach
            val shown = figure.cards + listOfNotNull(figure.starter)
            assertTrue(shown.containsAll(figure.highlight), "$placed")
        }
    }

    @Test
    fun `cribbage words are explained where they first appear`() {
        val explainedIn = mapOf(
            """pegg?""" to "A race to 121",
            """dealer""" to "Who deals first?",
            """discard""" to "Six cards, keep four",
            """\btoss""" to "Six cards, keep four",
            """crib\b""" to "Six cards, keep four",
            """starter""" to "The starter",
            """the play\b""" to "First comes the play",
            """the show\b""" to "Then comes the show",
            """ten-card""" to "What cards are worth",
            """fifteen""" to "Make fifteen, score 2",
            """pair""" to "A pair scores 2",
            """three of a kind""" to "Three of a kind",
            """\bruns?\b""" to "Cards in order",
            """double run""" to "Double runs",
            """flush""" to "Flushes",
            """\bnobs""" to "Nobs",
            """heels""" to "Heels",
            """the count\b""" to "Taking turns",
            """say "?go\b""" to "Never past 31",
            """skunk""" to "Skunks",
            """\blead""" to "The first card",
        )
        explainedIn.forEach { (word, title) ->
            val pattern = Regex(word, RegexOption.IGNORE_CASE)
            val first = allSteps.first { (_, step) -> (step.copy + step.title).any(pattern::containsMatchIn) }
            assertEquals(title, first.step.title, "First use of $word")
        }
    }

    private fun wordsIn(text: String): Int = text.split(Regex("""\s+""")).count { it.any(Char::isLetterOrDigit) }

    /** Groups of cards that come from one deck. */
    private fun cardsShownIn(step: LessonStep): List<List<Card>> {
        val figure = when (val figure = step.shownFigure) {
            is Figure.Cards -> figure.cards + listOfNotNull(figure.starter)
            is Figure.Count -> figure.hand + figure.starter
            is Figure.Play -> figure.sequence.map { it.card }
            is Figure.Board, is Figure.Table, null -> emptyList()
        }
        val cards = when (step) {
            is FindStep -> step.cards + listOfNotNull(step.starter)
            is CountStep -> step.hand + step.starter
            is DiscardStep -> step.hand
            is PlayStep -> step.sequence.map { it.card } + step.hand
            is ReadStep, is QuizStep -> emptyList()
        }
        return listOf(figure, cards)
    }
}
