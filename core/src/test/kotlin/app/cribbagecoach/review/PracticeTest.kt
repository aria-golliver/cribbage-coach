package app.cribbagecoach.review

import app.cribbagecoach.coach.Choice
import app.cribbagecoach.coach.Coach
import app.cribbagecoach.coach.Feedback
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.lessons.Drills
import app.cribbagecoach.rules.PlayerView
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class PracticeTest {
    private val drills = Drills(Random(1))
    private val right = comment(Verdict.BEST)
    private val wrong = comment(Verdict.COSTLY, cost = 0.05)

    @Test
    fun `a mistake comes up the next day, again after three days, and then never again`() {
        val new = afterMistakes(1)
        assertEquals(emptyList(), new.dueOn(MONDAY))
        assertEquals(listOf(position(1)), new.dueOn(MONDAY + 1))
        assertEquals(listOf(position(1)), new.dueOn(MONDAY + 30))

        val rested = new.answer(1, right, MONDAY + 1)
        assertEquals(emptyList(), rested.dueOn(MONDAY + 3))
        assertEquals(listOf(position(1)), rested.dueOn(MONDAY + 4))

        assertEquals(emptyList(), rested.answer(1, right, MONDAY + 4).mistakes)
    }

    @Test
    fun `a wrong answer starts a mistake over`() {
        val again = afterMistakes(1).answer(1, right, MONDAY + 1).answer(1, wrong, MONDAY + 4)
        assertEquals(emptyList(), again.dueOn(MONDAY + 4))
        assertEquals(listOf(position(1)), again.dueOn(MONDAY + 5))

        val rested = again.answer(1, right, MONDAY + 5)
        assertEquals(emptyList(), rested.dueOn(MONDAY + 7))
        assertEquals(listOf(position(1)), rested.dueOn(MONDAY + 8))
    }

    @Test
    fun `two right answers on the same day count as one`() {
        val once = afterMistakes(1).answer(1, right, MONDAY + 1)
        assertEquals(once, once.answer(1, right, MONDAY + 1))
    }

    @Test
    fun `an answer that costs a little is right`() {
        val new = afterMistakes(1)
        val nearlyBest = comment(Verdict.FINE, cost = 0.01)
        assertEquals(new.answer(1, right, MONDAY + 1), new.answer(1, nearlyBest, MONDAY + 1))
    }

    @Test
    fun `a game adds its costly choices, each position once and at its highest cost`() {
        val game = listOf(
            choice(1, Verdict.COSTLY, cost = 0.02, takenBack = true),
            choice(1, Verdict.COSTLY, cost = 0.06, takenBack = true),
            choice(1, Verdict.FINE, cost = 0.01),
            choice(2, Verdict.BEST),
            choice(3, Verdict.COSTLY, cost = 0.04),
        )
        val once = Practice().afterGame(game, MONDAY)
        val expected = listOf(position(1) to 0.06, position(3) to 0.04)
        assertEquals(expected, once.mistakes.map { it.question.view to it.cost })
        assertEquals(once, once.afterGame(game, MONDAY))

        // The same mistakes in a later game start over, even the one that was right in between.
        val twice = once.answer(3, right, MONDAY + 1).afterGame(game, MONDAY + 2)
        assertEquals(once.mistakes.map { it.copy(dueOn = MONDAY + 3) }, twice.mistakes)
    }

    @Test
    fun `it is the same position whichever of the two cards was tossed first`() {
        val view = drills.nextPlay()
        val views = listOf(view, view.copy(tossed = view.tossed.reversed()))
        val game = views.map { Choice(it, it.hand.take(1), wrong, hand = 1) }
        val practice = Practice().afterGame(game, MONDAY)
        assertEquals(1, practice.mistakes.size)
        for (question in views.map { Question(it, isFromGame = true) }) {
            assertEquals(MONDAY + 4, practice.answered(question, right, MONDAY + 1).mistakes.single().dueOn)
        }
    }

    @Test
    fun `a game without anything costly in it changes nothing`() {
        val practice = afterMistakes(1, 2)
        assertEquals(practice, practice.afterGame(emptyList(), MONDAY + 1))
        assertEquals(practice, practice.afterGame(listOf(choice(3, Verdict.BEST), choice(4, Verdict.FINE)), MONDAY + 1))
    }

    @Test
    fun `only the sixty costliest mistakes are kept`() {
        val costs = (1..100).shuffled(Random(2)).map { it / 1000.0 }
        val games = costs.mapIndexed { number, cost -> choice(number, Verdict.COSTLY, cost) }.chunked(7)
        val practice = games.fold(Practice()) { practice, game -> practice.afterGame(game, MONDAY) }
        assertEquals(costs.sortedDescending().take(60), practice.mistakes.map { it.cost })
    }

    @Test
    fun `today's five are the costliest mistakes that are due, and then new positions of both kinds`() {
        val mixed = afterMistakes(1, 2).startFive(MONDAY + 1, drills).questions
        assertEquals(listOf(position(1), position(2)), mixed.take(2).map { it.view })
        assertEquals(listOf(true, true, false, false, false), mixed.map { it.isFromGame })
        assertTrue(mixed.drop(2).areOfBothKinds)

        val allNew = Practice().startFive(MONDAY, drills).questions
        assertEquals(5, allNew.toSet().size)
        assertTrue(allNew.areOfBothKinds)

        val allOwn = afterMistakes(1, 2, 3, 4, 5, 6, 7).startFive(MONDAY + 1, drills).questions
        assertEquals((1..5).map(::position), allOwn.map { it.view })
    }

    @Test
    fun `today's five can be left at any point, and stay the same all day`() {
        val today = MONDAY + 1
        val notStarted = afterMistakes(1, 2)
        assertNull(notStarted.fiveOn(today))

        var practice = notStarted.startFive(today, drills)
        val questions = practice.questions
        val answers = listOf(right, wrong, right, right, wrong)
        for (done in 0..5) {
            practice = practice.reopened().startFive(today, drills)
            val five = assertNotNull(practice.fiveOn(today))
            assertEquals(questions, five.questions)
            assertEquals(done, five.done)
            assertEquals(answers.take(done).count { it == right }, five.right)
            assertEquals(questions.getOrNull(done), five.next)
            if (done < 5) practice = practice.answerNext(answers[done], today)
        }
    }

    @Test
    fun `every day has five of its own, but yesterday's can be finished after midnight`() {
        val evening = afterMistakes(1).startFive(MONDAY + 1, drills)
        val night = evening.answerNext(right, MONDAY + 2)
        assertNull(night.fiveOn(MONDAY + 2))
        assertEquals(1, night.five?.done)
        assertEquals(MONDAY + 5, night.mistakes.single().dueOn)

        val morning = night.startFive(MONDAY + 2, drills)
        assertEquals(0, morning.fiveOn(MONDAY + 2)?.done)
        assertEquals(emptySet(), morning.questions intersect evening.questions.toSet())
    }

    @Test
    fun `tapping twice does not answer the next question as well`() {
        val start = afterMistakes(1, 2).startFive(MONDAY + 1, drills).startOwn(MONDAY + 1)
        for (answer in listOf(right, wrong)) {
            val once = start.answeredInFive(start.next, answer, MONDAY + 1)
            assertEquals(1, once.five?.done)
            assertEquals(once, once.answeredInFive(start.next, right, MONDAY + 1))
            assertEquals(once, once.answeredInFive(start.next, wrong, MONDAY + 1))

            val own = start.answeredInOwn(start.nextOwn, answer, MONDAY + 1)
            assertEquals(1, own.own?.done)
            assertEquals(own, own.answeredInOwn(start.nextOwn, right, MONDAY + 1))
            assertEquals(own, own.answeredInOwn(start.nextOwn, wrong, MONDAY + 1))
        }
    }

    @Test
    fun `a new position that goes wrong becomes a mistake, though not one from a game`() {
        val start = Practice().startFive(MONDAY, drills)
        assertEquals(emptyList(), start.answerNext(right, MONDAY).mistakes)

        val missed = start.answerNext(wrong, MONDAY)
        assertEquals(listOf(Mistake(start.next, cost = 0.05, dueOn = MONDAY + 1)), missed.mistakes)
        val tomorrow = missed.startFive(MONDAY + 1, drills).questions
        assertEquals(start.next, tomorrow.first())
        assertTrue(tomorrow.none { it.isFromGame })
    }

    @Test
    fun `a round of own mistakes asks those that are due`() {
        val practice = afterMistakes(1, 2, 3, 4).answer(1, right, MONDAY + 1).answer(3, wrong, MONDAY + 1)
        for ((day, due) in listOf(0 to emptyList(), 1 to listOf(2, 4), 2 to listOf(2, 3, 4), 4 to listOf(1, 2, 3, 4))) {
            assertEquals(OwnMistakes(due.size, resting = 4 - due.size), practice.ownMistakes(MONDAY + day))
            assertEquals(due.map(::position), practice.startOwn(MONDAY + day).own?.questions?.map { it.view })
        }

        // Right on a second day, though it was not due yet.
        val learned = practice.answer(1, right, MONDAY + 2)
        assertEquals(practice.mistakes.drop(1), learned.mistakes)
    }

    @Test
    fun `the mistakes of a game are asked until each has been right that day`() {
        val game = listOf(1, 2, 3).map { Question(position(it), isFromGame = true) }
        fun assertAsked(expected: List<Int>, practice: Practice, day: Long) =
            assertEquals(expected.map(::position), practice.startOwn(day, game).own?.questions?.map { it.view })

        val first = afterMistakes(1, 2, 3).answer(1, right, MONDAY).answer(2, wrong, MONDAY)
        assertAsked(listOf(2, 3), first, MONDAY)
        assertAsked(listOf(1, 2, 3), first, MONDAY + 1)

        // The first is right for the second time, and with that it is learned.
        val second = first.answer(1, right, MONDAY + 1).answer(3, right, MONDAY + 1)
        assertEquals(listOf(position(2), position(3)), second.mistakes.map { it.question.view })
        assertAsked(listOf(2), second, MONDAY + 1)
        assertAsked(listOf(1, 2, 3), second, MONDAY + 2)

        assertAsked(listOf(1, 2, 3), second.answer(2, right, MONDAY + 1), MONDAY + 1)
        assertAsked(listOf(1, 2), second.answered(game.first(), wrong, MONDAY + 1), MONDAY + 1)

        // Only the costliest are kept, so the mistakes of a game need not be among them.
        val unknown = Practice().answered(game.first(), right, MONDAY)
        assertAsked(listOf(2, 3), unknown, MONDAY)
        assertAsked(listOf(1, 2, 3), unknown, MONDAY + 1)
    }

    @Test
    fun `the player is told how many mistakes are due, or else that they come back`() {
        val said = mapOf(
            OwnMistakes(due = 3, resting = 11) to "3 choices to get right.",
            OwnMistakes(due = 1, resting = 0) to "One choice to get right.",
            OwnMistakes(due = 0, resting = 11) to "Nothing due today. 11 come back in the next few days.",
            OwnMistakes(due = 0, resting = 1) to "Nothing due today. One comes back in the next few days.",
        )
        assertEquals(said, said.mapValues { (mistakes) -> mistakes.summary() })
    }

    @Test
    fun `a round of own mistakes goes on where it was, and leaves today's five alone`() {
        var practice = afterMistakes(1, 2).startFive(MONDAY + 1, drills).startOwn(MONDAY + 1)
        val five = practice.five
        for (done in 1..2) {
            practice = practice.answeredInOwn(practice.nextOwn, right, MONDAY + 1).reopened()
            assertEquals(done to done, practice.own?.done to practice.own?.right)
        }
        assertNull(practice.own?.next)
        assertEquals(listOf(MONDAY + 4, MONDAY + 4), practice.mistakes.map { it.dueOn })
        assertEquals(five, practice.five)
    }

    @Test
    fun `whoever does as the coach says learns from every mistake in a game`() {
        val game = randomGame(seed = 3)
        var practice = Practice().afterGame(game, MONDAY)
        val costly = game.filter { it.feedback.verdict == Verdict.COSTLY }.map { it.view }.toSet()
        assertEquals(costly, practice.mistakes.map { it.question.view }.toSet())
        assertTrue(costly.size > 5, "Only $costly")

        var day = MONDAY
        while (practice.mistakes.isNotEmpty()) {
            assertTrue(day++ < MONDAY + 30, "Still to be learned: ${practice.mistakes}")
            practice = practice.startFive(day, drills)
            repeat(5) {
                val study = Coach.study(practice.next.view)
                practice = practice.answerNext(study.feedback(study.hint().cards.toList()), day)
            }
            assertEquals(5, practice.five?.right)
        }
    }

    @Test
    fun `the schedule holds for months of games and practice, stored after every step`() {
        val random = Random(4)
        val ledger = Ledger()
        var practice = Practice()
        fun anyAnswer() = comment(Verdict.entries.random(random), cost = random.nextDouble())
        fun goOnWith(next: Practice) {
            assertEquals(ledger.open, next.mistakes.associate { it.question.view to (it.dueOn to it.cost) })
            practice = next.reopened()
            assertEquals(next, practice)
        }
        for (day in MONDAY until MONDAY + 120) {
            if (random.nextInt(3) == 0) {
                val game = List(5) { Choice(position(random.nextInt(80)), emptyList(), anyAnswer(), hand = 1) }
                game.filter { it.feedback.verdict == Verdict.COSTLY }.forEach { ledger.note(it.view, it.feedback, day) }
                goOnWith(practice.afterGame(game, day))
            }
            goOnWith(practice.startFive(day, drills))
            repeat(random.nextInt(6)) {
                val answer = anyAnswer()
                ledger.note(practice.next.view, answer, day)
                goOnWith(practice.answerNext(answer, day))
            }
            goOnWith(practice.startOwn(day))
            repeat(random.nextInt(4)) {
                val question = practice.own?.next ?: return@repeat
                val answer = anyAnswer()
                ledger.note(question.view, answer, day)
                goOnWith(practice.answeredInOwn(question, answer, day))
            }
        }
        assertTrue(ledger.learned > 50, "Only ${ledger.learned} mistakes were learned")
    }

    @Test
    fun `practice begins with nothing`() {
        assertEquals("{}", Json.encodeToString(Practice()))
        assertEquals(Practice(), Json.decodeFromString<Practice>("{}"))
    }

    /** After a game on Monday in which these positions went wrong, the first of them costing the most. */
    private fun afterMistakes(vararg numbers: Int): Practice {
        val game = numbers.mapIndexed { i, number -> choice(number, Verdict.COSTLY, cost = 0.2 - i * 0.01) }
        return Practice().afterGame(game, MONDAY)
    }

    private fun Practice.answer(number: Int, feedback: Feedback, day: Long): Practice =
        answered(mistakes.single { it.question.view == position(number) }.question, feedback, day)

    private fun Practice.answerNext(feedback: Feedback, day: Long): Practice = answeredInFive(next, feedback, day)

    private val Practice.next: Question get() = assertNotNull(five?.next)

    private val Practice.nextOwn: Question get() = assertNotNull(own?.next)

    private val Practice.questions: List<Question> get() = assertNotNull(five).questions

    /** Whether some ask for a discard and others for a card to play. */
    private val List<Question>.areOfBothKinds: Boolean get() = map { it.view.starter == null }.toSet().size == 2

    /** The positions from games that would be among the five of [day]. */
    private fun Practice.dueOn(day: Long): List<PlayerView> =
        startFive(day, drills).questions.filter { it.isFromGame }.map { it.view }

    /** What is left after closing the app and opening it again. */
    private fun Practice.reopened(): Practice =
        Json.decodeFromString(Practice.serializer(), Json.encodeToString(Practice.serializer(), this))

    /** Remembers every answer, and works out from all of them together what is still to be learned. */
    private class Ledger {
        private val answers = mutableMapOf<PlayerView, List<Pair<Long, Feedback>>>()
        var learned = 0
            private set

        /** The day that each mistake is due, and its cost. */
        val open: Map<PlayerView, Pair<Long, Double>>
            get() = answers.mapValues { (_, given) ->
                val costs = given.filter { it.isWrong }
                val dueOn = rightDays(given).singleOrNull()?.plus(3) ?: (costs.last().first + 1)
                dueOn to costs.maxOf { (_, feedback) -> feedback.cost }
            }

        fun note(view: PlayerView, feedback: Feedback, day: Long) {
            val given = answers[view].orEmpty() + (day to feedback)
            answers[view] = given
            if (rightDays(given).size == 2) learned++
            if (rightDays(given).size == 2 || given.none { it.isWrong }) answers -= view
        }

        /** The days on which every answer was right, going back from the last answer to the last wrong one. */
        private fun rightDays(given: List<Pair<Long, Feedback>>): Set<Long> =
            given.takeLastWhile { !it.isWrong }.map { (day) -> day }.toSet()

        private val Pair<Long, Feedback>.isWrong: Boolean get() = second.verdict == Verdict.COSTLY
    }

    private companion object {
        const val MONDAY = 20_801L
    }
}
