package app.cribbagecoach.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cribbagecoach.AppViewModel
import app.cribbagecoach.lessons.Lessons
import app.cribbagecoach.ui.theme.Palette

/** Screens are plain strings so that the back stack can be saved as it is. */
private object Route {
    const val HOME = "home"
    const val GAME = "game"
    const val LEARN = "learn"
    const val COUNT_DRILL = "drill/count"
    const val DISCARD_DRILL = "drill/discard"
    const val PLAY_DRILL = "drill/play"
    const val SETTINGS = "settings"
    const val SCORING = "scoring"
    const val LESSON = "lesson/"
    const val LESSON_DONE = "lesson-done/"
}

@Composable
fun CribbageApp(model: AppViewModel) {
    val stack = rememberSaveable(saver = StackSaver) { mutableStateListOf(Route.HOME) }
    val back: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.size > 1, onBack = back)

    Box(
        Modifier
            .fillMaxSize()
            .tableBackground()
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides Palette.onTable,
            LocalWhereabouts provides remember { Whereabouts() },
        ) {
            // Keeps each screen's scroll position while another is on top of it.
            val screens = rememberSaveableStateHolder()
            val route = stack.last()
            screens.SaveableStateProvider(route) {
                Box(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
                    Screen(route, model, open = { stack.add(it) }, back = back, replace = {
                        screens.removeState(route)
                        stack[stack.lastIndex] = it
                    })
                }
            }
        }
    }
}

@Composable
private fun Screen(
    route: String,
    model: AppViewModel,
    open: (String) -> Unit,
    back: () -> Unit,
    replace: (String) -> Unit,
) {
    when (route) {
        Route.HOME -> HomeScreen(
            hasGame = model.hasGame,
            isNewPlayer = model.finishedLessons.isEmpty(),
            onContinue = {
                model.resumeGame()
                open(Route.GAME)
            },
            onNewGame = {
                model.newGame()
                open(Route.GAME)
            },
            onLearn = { open(Route.LEARN) },
            onScoring = { open(Route.SCORING) },
            onSettings = { open(Route.SETTINGS) },
        )
        Route.GAME -> {
            val session = model.session
            if (session == null) {
                // Back after the app was closed in the background.
                LaunchedEffect(Unit) { model.resumeGame() }
            } else {
                GameScreen(
                    session = session,
                    onNewGame = model::newGame,
                    onScoring = { open(Route.SCORING) },
                    onSettings = { open(Route.SETTINGS) },
                    onClose = back,
                )
            }
        }
        Route.LEARN -> LearnScreen(
            finished = model.finishedLessons,
            hasGame = model.hasGame,
            onLesson = { open(Route.LESSON + it) },
            onGuidedGame = {
                model.guidedGame()
                open(Route.GAME)
            },
            onCountDrill = { open(Route.COUNT_DRILL) },
            onDiscardDrill = { open(Route.DISCARD_DRILL) },
            onPlayDrill = { open(Route.PLAY_DRILL) },
            onClose = back,
        )
        Route.COUNT_DRILL -> CountDrillScreen(onClose = back)
        Route.DISCARD_DRILL -> DiscardDrillScreen(onClose = back)
        Route.PLAY_DRILL -> PlayDrillScreen(onClose = back)
        Route.SETTINGS -> SettingsScreen(model.settings, onChange = model::change, onClose = back)
        Route.SCORING -> ScoringScreen(onClose = back)
        else -> {
            val lesson = Lessons.byId(route.substringAfter('/')) ?: return
            if (route.startsWith(Route.LESSON)) {
                val finish = {
                    model.finishLesson(lesson.id)
                    // A page of its own, so that the lesson starts over the next time.
                    replace(Route.LESSON_DONE + lesson.id)
                }
                LessonScreen(lesson, onFinished = finish, onClose = back)
            } else {
                val next = Lessons.all.getOrNull(Lessons.all.indexOf(lesson) + 1)
                LessonDoneScreen(lesson, next, onNext = { next?.let { replace(Route.LESSON + it.id) } }, onClose = back)
            }
        }
    }
}

private val StackSaver = listSaver<SnapshotStateList<String>, String>(
    save = { it.toList() },
    restore = { saved -> mutableStateListOf<String>().apply { addAll(saved) } },
)
