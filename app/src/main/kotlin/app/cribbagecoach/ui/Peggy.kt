package app.cribbagecoach.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.cribbagecoach.R

/** How Peggy, the coach's cat, looks at you over the edge of what she has to say. */
enum class Mood(@param:DrawableRes val picture: Int) {
    HAPPY(R.drawable.peggy_peek_happy),
    CHEERING(R.drawable.peggy_peek_cheer),
    THINKING(R.drawable.peggy_peek_think),
    SORRY(R.drawable.peggy_peek_oops),
}

/** Peggy from her ears to her paws, for the start and the end of things. */
enum class Pose(@param:DrawableRes val picture: Int) {
    HELLO(R.drawable.peggy_hello),
    CHEERING(R.drawable.peggy_cheer),
    COMFORTING(R.drawable.peggy_comfort),
}

/** The places on the screen that call for Peggy. There is only one of her, so she goes to the latest. */
class Whereabouts {
    private val places = mutableStateListOf<Any>()

    fun isAt(place: Any): Boolean = places.lastOrNull() === place
    fun call(place: Any) { places += place }
    fun leave(place: Any) { places -= place }
}

val LocalWhereabouts = staticCompositionLocalOf { Whereabouts() }

/** Calls Peggy here, and tells whether this is where she is. */
@Composable
private fun isPeggyHere(): Boolean {
    val whereabouts = LocalWhereabouts.current
    val place = remember { Any() }
    DisposableEffect(whereabouts) {
        whereabouts.call(place)
        onDispose { whereabouts.leave(place) }
    }
    return whereabouts.isAt(place)
}

/**
 * Something the coach has to say, on paper, with Peggy holding on to the top of it. Whatever goes [beside] her
 * shares her height, so that she takes no room of her own there. When she is needed elsewhere, or [isSpeaking] is
 * false, her place here is kept free so that nothing jumps. She hops up again for each new [occasion].
 */
@Composable
fun CoachSays(
    mood: Mood,
    modifier: Modifier = Modifier,
    paper: Modifier = Modifier,
    isSpeaking: Boolean = true,
    occasion: Any? = null,
    width: Dp = 64.dp,
    beside: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier) {
        Row(
            // In front of the paper, so that her paws hang over its edge.
            Modifier.fillMaxWidth().zIndex(1f).heightIn(min = width * PEEK_LEDGE),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(Modifier.weight(1f).padding(bottom = 8.dp)) { beside() }
            Box(Modifier.padding(horizontal = 12.dp).size(width, width * PEEK_LEDGE)) {
                if (isSpeaking && isPeggyHere()) Peeking(mood, occasion, width)
            }
        }
        AnimatedVisibility(isSpeaking) { Paper(paper, content) }
    }
}

/** The height of her pictures, and of the edge she holds on to in them, for each unit of their width. */
private const val PEEK_HEIGHT = 100f / 120f
private const val PEEK_LEDGE = 84f / 120f
private const val STANDING_HEIGHT = 1.2f

@Composable
private fun Peeking(mood: Mood, occasion: Any?, width: Dp) {
    val rise = remember(mood, occasion) { Animatable(0.4f) }
    LaunchedEffect(rise) { rise.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow)) }
    Image(
        painterResource(mood.picture),
        contentDescription = null,
        Modifier
            .wrapContentSize(Alignment.TopCenter, unbounded = true)
            .size(width, width * PEEK_HEIGHT)
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, PEEK_LEDGE / PEEK_HEIGHT)
                scaleY = rise.value
            },
    )
}

/** Peggy on her feet. */
@Composable
fun Standing(pose: Pose, width: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(width, width * STANDING_HEIGHT)) {
        if (!isPeggyHere()) return@Box
        val rise = remember(pose) { Animatable(0.7f) }
        LaunchedEffect(rise) { rise.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
        Image(
            painterResource(pose.picture),
            contentDescription = null,
            Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 1f)
                scaleY = rise.value
            },
        )
    }
}
