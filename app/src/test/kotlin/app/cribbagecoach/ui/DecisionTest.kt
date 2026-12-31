package app.cribbagecoach.ui

import app.cribbagecoach.lessons.DiscardDrill
import app.cribbagecoach.rules.cardsOf
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals

class DecisionTest {

    @Test
    fun `when the coach breaks down, the app hears of it`() = runBlocking {
        val failures = mutableListOf<String?>()
        val scope = CoroutineScope(Job() + CoroutineExceptionHandler { _, failure -> failures += failure.message })
        // The coach expects six cards.
        Decision(DiscardDrill(cardsOf("2S 3H 5D 10C KH"), isDealer = true).view, scope)
        scope.coroutineContext.job.join()
        assertEquals(listOf<String?>("Expected six cards, not 5"), failures)
    }
}
