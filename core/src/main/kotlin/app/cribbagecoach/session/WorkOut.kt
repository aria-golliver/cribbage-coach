package app.cribbagecoach.session

import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.launch

/**
 * Works out an answer while everything else goes on. If that fails, the app crashes. A failure in `async` would end the
 * scope without a word, and the player would be left with a screen that no longer answers.
 */
fun <T> CoroutineScope.workOut(
    context: CoroutineContext = EmptyCoroutineContext,
    answer: suspend () -> T,
): Deferred<T> {
    val result = CompletableDeferred<T>()
    launch(context) { result.complete(answer()) }
    return result
}
