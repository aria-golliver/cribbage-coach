package app.cribbagecoach.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import app.cribbagecoach.AppViewModel
import app.cribbagecoach.lessons.Endgame
import app.cribbagecoach.lessons.LastHand
import app.cribbagecoach.lessons.Lessons
import app.cribbagecoach.lessons.Track
import app.cribbagecoach.review.GameRecord
import app.cribbagecoach.ui.theme.Palette

/** Screens are plain strings so that the back stack can be saved as it is. */
private object Route {
    const val HOME = "home"
    const val GAME = "game"
    const val LEARN = "learn"
    const val COUNT_DRILL = "drill/count"
    const val DISCARD_DRILL = "drill/discard"
    const val PLAY_DRILL = "drill/play"
    const val ENDGAME = "endgame"
    const val CLOSING_GAME = "endgame/closing"
    const val FIVE = "practice/five"
    const val MISTAKES = "practice/mistakes"
    const val PAST_GAMES = "games"
    const val SETTINGS = "settings"
    const val SCORING = "scoring"

    /** These end with the id of a lesson or a hand, or with when a game ended. */
    const val LESSON = "lesson/"
    const val LESSON_DONE = "lesson-done/"
    const val LAST_HAND = "hand/"
    const val REVIEW = "review/"
}

@Composable
fun CribbageApp(model: AppViewModel) {
    val stack = rememberSaveable(saver = StackSaver) { mutableStateListOf(Route.HOME) }
    val route = stack.last()
    // Two quick taps can both arrive before the next page is up. The second one no longer counts.
    fun leave(change: () -> Unit) {
        if (stack.last() == route) change()
    }
    val back = { leave { stack.removeAt(stack.lastIndex) } }
    BackHandler(enabled = stack.size > 1, onBack = back)
    LaunchedEffect(model) { stack.leaveLostGames(model) }
    LifecycleStartEffect(model) {
        model.checkTheDate()
        onStopOrDispose {}
    }

    Box(
        Modifier
            .fillMaxSize()
            .tableBackground()
            .ignoringDoubleTaps(LocalDoubleTaps.current)
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides Palette.onTable,
            LocalWhereabouts provides remember { Whereabouts() },
        ) {
            // Keeps each screen's scroll position while another is on top of it.
            val screens = rememberSaveableStateHolder()
            screens.SaveableStateProvider(route) {
                Box(Modifier.widthIn(max = 600.dp).fillMaxSize()) {
                    Screen(route, model, open = { leave { stack.add(it) } }, back = back, replace = {
                        leave {
                            screens.removeState(route)
                            stack[stack.lastIndex] = it
                        }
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
    val lookBack: () -> Unit = { model.lastGame?.let { open(Route.REVIEW + it) } }
    when (route) {
        Route.HOME -> HomeScreen(
            hasGame = model.hasGame,
            isNewPlayer = model.isNewPlayer,
            knowsTheRules = model.knowsTheRules,
            five = model.five,
            onContinue = {
                model.resumeGame()
                open(Route.GAME)
            },
            onNewGame = {
                model.newGame()
                open(Route.GAME)
            },
            onGuidedGame = {
                model.guidedGame()
                open(Route.GAME)
            },
            onFive = { open(Route.FIVE) },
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
                DisposableEffect(session) { onDispose(model::leaveTable) }
                GameScreen(
                    session = session,
                    onScoring = { open(Route.SCORING) },
                    onSettings = { open(Route.SETTINGS) },
                    onClose = back,
                ) {
                    SideButton(HOW_IT_WENT, lookBack)
                    MainButton("Play again", model::newGame, Modifier.weight(1f))
                }
            }
        }
        Route.LEARN -> LearnScreen(
            finished = model.finishedLessons,
            hasGame = model.hasGame,
            five = model.five,
            mistakes = model.ownMistakes,
            pastGames = model.pastGames.size,
            onLesson = { open(Route.LESSON + it) },
            onGuidedGame = {
                model.guidedGame()
                open(Route.GAME)
            },
            onEndgame = { open(Route.ENDGAME) },
            onFive = { open(Route.FIVE) },
            onMistakes = {
                model.startOwnMistakes()
                open(Route.MISTAKES)
            },
            onCountDrill = { open(Route.COUNT_DRILL) },
            onDiscardDrill = { open(Route.DISCARD_DRILL) },
            onPlayDrill = { open(Route.PLAY_DRILL) },
            onPastGames = { open(Route.PAST_GAMES) },
            onClose = back,
        )
        Route.ENDGAME -> EndgameScreen(
            finished = model.finishedLessons,
            onHand = {
                model.startLastHand(it)
                open(Route.LAST_HAND + it.id)
            },
            onClosingGame = {
                model.startClosingGame()
                open(Route.CLOSING_GAME)
            },
            onClose = back,
        )
        Route.CLOSING_GAME -> {
            val game = model.levelGame
            if (game == null) {
                // Back after the app was closed in the background.
                LaunchedEffect(Unit) { model.startClosingGame() }
            } else {
                DisposableEffect(game) {
                    onDispose { if (game.session.table.value.game.winner != null) game.isPutAway = true }
                }
                ClosingGameScreen(
                    game,
                    onReview = lookBack,
                    onDone = back,
                    onScoring = { open(Route.SCORING) },
                    onClose = back,
                )
            }
        }
        Route.FIVE -> TodaysFiveScreen(model.five, model::startFive, model::answerInFive, onClose = back)
        Route.MISTAKES -> MistakesScreen(model.practice.own, model::answerInOwn, onClose = back)
        Route.COUNT_DRILL -> CountDrillScreen(onClose = back)
        Route.DISCARD_DRILL -> DiscardDrillScreen(onClose = back)
        Route.PLAY_DRILL -> PlayDrillScreen(onClose = back)
        Route.PAST_GAMES ->
            PastGamesScreen(model::readPastGames, onOpen = { open(Route.REVIEW + it.endedAt) }, onClose = back)
        Route.SETTINGS -> SettingsScreen(model.settings, onChange = model::change, onClose = back)
        Route.SCORING -> ScoringScreen(onClose = back)
        else -> {
            val id = route.substringAfterLast('/')
            when (route.removeSuffix(id)) {
                Route.LESSON -> Lessons.byId(id)?.let { lesson ->
                    val finish = {
                        model.finishLesson(id)
                        // A page of its own, so that the lesson starts over the next time.
                        replace(Route.LESSON_DONE + id)
                    }
                    LessonScreen(
                        lesson,
                        start = model.stepsReached[id]?.takeIf { it in lesson.steps.indices } ?: 0,
                        onStep = { model.reachStep(id, it) },
                        onFinished = finish,
                        onClose = back,
                    )
                }
                Route.LESSON_DONE -> Lessons.byId(id)?.let { lesson ->
                    val next = Lessons.all.getOrNull(Lessons.all.indexOf(lesson) + 1)
                    val goOn = { replace(if (next == null) Route.ENDGAME else Route.LESSON + next.id) }
                    val playGuided = {
                        model.guidedGame()
                        replace(Route.GAME)
                    }
                    val isReadyToPlay = model.isNewPlayer && lesson == Lessons.all.last { it.track == Track.RULES }
                    LessonDoneScreen(
                        lesson,
                        next?.title ?: ENDGAME,
                        onNext = goOn,
                        onGuidedGame = playGuided.takeIf { isReadyToPlay },
                        onClose = back,
                    )
                }
                Route.LAST_HAND -> Endgame.hands.find { it.id == id }?.let { hand ->
                    LastHandRoute(hand, model, open, back, replace)
                }
                Route.REVIEW -> PastGame(id, model, back) { game ->
                    val practice = {
                        model.startMistakesOf(game)
                        open(Route.MISTAKES)
                    }
                    ReviewScreen(game, onPractice = practice, onClose = back)
                }
            }
        }
    }
}

/** Shows how a past game went once it has been read. Until then, there is only the title. */
@Composable
private fun PastGame(id: String, model: AppViewModel, onClose: () -> Unit, content: @Composable (GameRecord) -> Unit) {
    var isRead by remember { mutableStateOf(false) }
    val game by produceState<GameRecord?>(null) {
        value = model.readPastGame(id.toLong())
        isRead = true
    }
    game?.let { content(it) } ?: Column {
        TopBar(HOW_IT_WENT, onClose)
        if (isRead) UnreadableGame()
    }
}

@Composable
private fun LastHandRoute(
    hand: LastHand,
    model: AppViewModel,
    open: (String) -> Unit,
    back: () -> Unit,
    replace: (String) -> Unit,
) {
    val game = model.levelGame
    if (game == null) {
        LaunchedEffect(Unit) { model.startLastHand(hand) }
    } else if (!game.isPutAway) {
        LastHandScreen(
            hand,
            game,
            onOver = { game.isPutAway = true },
            onScoring = { open(Route.SCORING) },
            onClose = back,
        )
    } else {
        val goOn = {
            val next = Endgame.hands.getOrNull(Endgame.hands.indexOf(hand) + 1)
            if (next == null) model.startClosingGame() else model.startLastHand(next)
            replace(if (next == null) Route.CLOSING_GAME else Route.LAST_HAND + next.id)
        }
        OutcomeScreen(hand, game, onAgain = { model.startLastHand(hand) }, onNext = goOn, onClose = back)
    }
}

/** If a game was over by the time Android closed the app in the background, its table is not there any more. */
private fun MutableList<String>.leaveLostGames(model: AppViewModel) {
    val lost = listOfNotNull(
        Route.GAME.takeIf { model.session == null && !model.hasGame },
        Route.CLOSING_GAME.takeIf { !model.hasClosingGame },
    )
    // If the final score was on the screen, go on with the page that tells how the game went.
    val lastGame = model.pastGames.firstOrNull()
    if (last() in lost && lastGame != null) this[lastIndex] = Route.REVIEW + lastGame
    removeAll(lost)
}

private val StackSaver = listSaver<SnapshotStateList<String>, String>(
    save = { it.toList() },
    restore = { saved -> mutableStateListOf<String>().apply { addAll(saved) } },
)
