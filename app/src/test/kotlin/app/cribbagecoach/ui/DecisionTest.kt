package app.cribbagecoach.ui

import androidx.compose.runtime.saveable.SaverScope
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.lessons.DiscardDrill
import app.cribbagecoach.rules.PlayerView
import app.cribbagecoach.rules.cardsOf
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test

class DecisionTest {

    @Test
    fun `when the coach breaks down, the app hears of it`() = runBlocking {
        val failures = mutableListOf<String?>()
        val main = BusyThread()
        val scope =
            CoroutineScope(Job() + main + CoroutineExceptionHandler { _, failure -> failures += failure.message })
        // The coach expects six cards. It breaks down before the app has finished setting up the page.
        Decision(toss("2S 3H 5D 10C KH"), scope)
        withTimeout(10.seconds) { while (scope.isActive) delay(1.milliseconds) }
        main.catchUp()
        scope.coroutineContext.job.join()
        assertEquals(listOf<String?>("Expected six cards, not 5"), failures)
    }

    @Test
    fun `an answer and the comment on it survive being saved`() {
        val answered = runBlocking { select("5D 2S", this).apply { decide {} } }
        assertEquals(Verdict.COSTLY, answered.feedback?.verdict)

        val restored = answered.savedAndRestored()
        assertEquals(answered.view, restored.view)
        assertEquals(answered.feedback, restored.feedback)
        restored.tap(restored.view.hand.last())
        assertEquals(cardsOf("5D 2S"), restored.selected)
        assertFalse(restored.canDecide)
    }

    @Test
    fun `a choice that has not been made yet survives being saved`() {
        val restored = runBlocking { select("5D 2S", this) }.savedAndRestored()
        assertEquals(cardsOf("5D 2S"), restored.selected)
        assertNull(restored.feedback)
        assertTrue(restored.canDecide)
    }

    @Test
    fun `cards are captioned when there was a better choice, and only then`() {
        fun marksAfter(chosen: String): Map<String, CardMark> {
            val answered = runBlocking { select(chosen, this).apply { decide {} } }
            return answered.view.hand.associate { it.code to answered.markOf(it) }.filterValues { it != CardMark.NONE }
        }
        val best = mapOf("2S" to CardMark.GOOD_CHOICE, "3H" to CardMark.GOOD_CHOICE)
        assertEquals(best, marksAfter("3H 2S"))
        assertEquals(mapOf("2S" to CardMark.BOTH, "3H" to CardMark.BETTER, "5D" to CardMark.YOURS), marksAfter("5D 2S"))
        assertTrue(best.values.all { it.caption == null })
    }

    private fun toss(hand: String): PlayerView = DiscardDrill(cardsOf(hand), isDealer = true).view

    private fun select(cards: String, scope: CoroutineScope) =
        Decision(toss("2S 3H 5D 10C KH KS"), scope).apply { cardsOf(cards).forEach(::tap) }

    private fun Decision.savedAndRestored(): Decision = runBlocking {
        val saver = Decision.saver(this)
        val saved = with(saver) { SaverScope { true }.save(this@savedAndRestored) }
        assertNotNull(saver.restore(assertNotNull(saved)))
    }
}

/** Leaves everything until it has time, like the app's main thread while it draws a page. */
private class BusyThread : CoroutineDispatcher() {
    private val waiting = ConcurrentLinkedQueue<Runnable>()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        waiting += block
    }

    fun catchUp() = generateSequence(waiting::poll).forEach(Runnable::run)
}
