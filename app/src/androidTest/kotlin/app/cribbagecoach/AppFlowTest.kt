package app.cribbagecoach

import android.content.Context
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.toSize
import androidx.core.content.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.lessons.CountStep
import app.cribbagecoach.lessons.DiscardStep
import app.cribbagecoach.lessons.Endgame
import app.cribbagecoach.lessons.FindStep
import app.cribbagecoach.lessons.Lesson
import app.cribbagecoach.lessons.Lessons
import app.cribbagecoach.lessons.PlayStep
import app.cribbagecoach.lessons.QuizStep
import app.cribbagecoach.lessons.ReadStep
import app.cribbagecoach.lessons.Track
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.HandScorer
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.cardsOf
import app.cribbagecoach.session.SavedGame
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Uses the app the way a person would, through what is on the screen. Run it on an emulator. */
@RunWith(AndroidJUnit4::class)
class AppFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var app: ActivityScenario<MainActivity>
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = context.getSharedPreferences("cribbage", Context.MODE_PRIVATE)

    /** Starts every test as if the app had just been installed, which erases whatever it had saved. */
    @Before
    fun install() {
        preferences.edit(commit = true) { clear() }
        for (saved in listOf("games", "practice.json")) File(context.filesDir, saved).deleteRecursively()
        open()
    }

    private fun open() {
        app = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun close() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.setOnAccessibilityEventListener(null)
        app.close()
    }

    @Test
    fun everyLessonCanBeFinished() {
        button("Learn to play").performClick()
        openFromList(Lessons.all.first().title)
        for ((lesson, next) in Lessons.all.zip(Lessons.all.drop(1).map { it.title } + "The endgame")) {
            finish(lesson)
            button("Next: $next").performClick()
        }
        button(Endgame.hands.first().title).assertExists()
    }

    @Test
    fun aLessonGoesOnWhereItWasLeftAndStartsOverOnceItIsDone() {
        val lesson = Lessons.all.first()
        button("Learn to play").performClick()
        openFromList(lesson.title)
        button("Next").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        openFromList(lesson.title)
        val question = lesson.steps[1] as QuizStep
        button(question.options[question.answer]).performClick()
        app.recreate()
        compose.onNodeWithText(question.explanation).assertExists()

        close()
        open()
        button("Learn to play").performClick()
        openFromList(lesson.title)
        compose.onNodeWithText(lesson.steps[1].title).assertExists()

        button("Back").tapTwice()
        finish(lesson)
        button("Back to all lessons").performClick()
        openFromList(lesson.title)
        compose.onNodeWithText(lesson.steps.first().title).assertExists()
    }

    @Test
    fun theReplyToAnAnswerComesIntoViewOnASmallScreen() {
        val lesson = Lessons.all.first()
        val question = lesson.steps[1] as QuizStep
        button("Learn to play").performClick()
        openFromList(lesson.title)
        button("Next").performClick()
        app.onActivity { it.window.setLayout(LayoutParams.MATCH_PARENT, it.window.decorView.height / 2) }

        button(question.options.first { it != question.options[question.answer] }).performScrollTo().performClick()
        compose.onNodeWithText("Not quite").assertIsDisplayed()
        button(question.options[question.answer]).performScrollTo().performClick()
        compose.onNodeWithText("That's right").assertIsDisplayed()
    }

    @Test
    fun theReplyToAWrongAnswerStaysUntilTheNextOne() {
        val lesson = Lessons.all.first { lesson -> lesson.steps.any { it is FindStep } }
        val i = lesson.steps.indexOfFirst { it is FindStep }
        close()
        Store(preferences, context.filesDir).stepsReached = mapOf(lesson.id to i)
        open()
        button("Learn to play").performClick()
        openFromList(lesson.title)
        val (one, another) = (lesson.steps[i] as FindStep).cards
        val said = listen()
        card(one).performClick()
        button("Check").performClick()
        compose.onNodeWithText("That wasn't it").assertExists()
        // If the reply went away now, the cards could move away from under the next tap.
        card(another).performClick()
        compose.onNodeWithText("That wasn't it").assertExists()
        card(one).performClick()
        button("Check").performClick()
        compose.waitUntil(TIMEOUT) { said.count { it == "That wasn't it" } == 2 }
    }

    /** What a screen reader is told from now on. */
    private fun listen(): List<String> {
        val said = CopyOnWriteArrayList<String>()
        InstrumentationRegistry.getInstrumentation().uiAutomation.setOnAccessibilityEventListener {
            @Suppress("DEPRECATION")
            if (it.eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT) said += it.text.joinToString()
        }
        return said
    }

    @Test
    fun whoeverKnowsTheRulesFindsAFirstGameOnTheHomeScreen() {
        close()
        Store(preferences, context.filesDir).finishedLessons =
            Lessons.all.filter { it.track == Track.RULES }.map { it.id }.toSet()
        open()
        button("Play with every step explained").performClick()
        waitFor(hasText("Choose two cards to toss"))
    }

    @Test
    fun theRulesLeadToAFirstGameUnlessThereIsOneAlready() {
        val lesson = Lessons.all.last { it.track == Track.RULES }
        button("Learn to play").performClick()
        openFromList(lesson.title)
        finish(lesson)
        button("Play with every step explained").performClick()
        waitFor(hasText("Choose two cards to toss"))
        button("Got it").performClick()

        compose.onNodeWithContentDescription("Back").performClick()
        openFromList(lesson.title)
        finish(lesson)
        button("Play with every step explained").assertDoesNotExist()
    }

    private fun finish(lesson: Lesson) {
        lesson.steps.forEachIndexed { i, step ->
            compose.onNodeWithText(step.title).assertExists()
            when (step) {
                is ReadStep -> Unit
                is FindStep -> for (answer in step.answers) {
                    for (c in answer) card(c).performScrollTo().performClick()
                    button("Check").performScrollTo().performClick()
                }
                is CountStep -> {
                    val total = HandScorer.points(step.hand, step.starter, step.isCrib)
                    compose.onNodeWithContentDescription("$total points").performScrollTo().performClick()
                    compose.onNodeWithText("$total is right!").assertExists()
                }
                is DiscardStep -> {
                    for (c in step.best) card(c).performScrollTo().performClick()
                    button("Toss these two").performScrollTo().performClick()
                    compose.onNodeWithText("Good toss").assertExists()
                }
                is PlayStep -> {
                    card(step.answers.first()).performScrollTo().performClick()
                    compose.onNode(hasText("Play ", substring = true) and hasClickAction())
                        .performScrollTo().performClick()
                    compose.onNodeWithText("Good play").assertExists()
                }
                is QuizStep -> {
                    button(step.options[step.answer]).performScrollTo().performClick()
                    compose.onNodeWithText("That's right").assertExists()
                }
            }
            button(if (i == lesson.steps.lastIndex) "Finish" else "Next").assertIsEnabled().performClick()
        }
        compose.onNodeWithText("Lesson done").assertExists()
    }

    @Test
    fun aGameCanBePlayedThroughItsFirstHandAndPickedUpAgain() {
        button("New game").performClick()
        playUntil(hasText("Choose a card to play"))
        val hand = yourHand()
        for (interrupt in listOf(app::recreate, ::closeInTheBackground)) {
            interrupt()
            waitFor(hasText("Choose a card to play"))
            for (c in hand) card(c).assertExists()
        }
        playUntil(hasText("Deal the next hand"))
    }

    @Test
    fun aFinishedGameStaysFinishedAfterAndroidHasClosedTheApp() {
        for (page in listOf("the table", "how it went")) {
            close()
            Store(preferences, context.filesDir).game = SavedGame(aboutToEnd())
            open()
            button("Continue your game").performClick()
            waitFor(hasText("How it went"))
            if (page == "how it went") button("How it went").performClick()
            closeInTheBackground()
            waitFor(hasText(" won, ", substring = true))
            compose.onNodeWithContentDescription("Back").performClick()
            button("New game").assertExists()
            button("Continue your game").assertDoesNotExist()
        }
    }

    @Test
    fun theClosingGameStaysFinishedAfterAndroidHasClosedTheApp() {
        close()
        Store(preferences, context.filesDir).closingGame = SavedGame(aboutToEnd())
        open()
        button("Learn to play").performClick()
        openFromList("The endgame")
        openFromList("A close finish")
        waitFor(hasText("How it went"))
        closeInTheBackground()
        waitFor(hasText(" won, ", substring = true))
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNode(hasText("A close finish") and hasContentDescription("Finished")).assertExists()
    }

    /** The computer goes on before a screen reader is done with the comment on a toss. */
    @Test
    fun aScreenReaderIsToldEachThingThatHappensOnce() {
        close()
        Store(preferences, context.filesDir).game = SavedGame(GameEngine().newGame(Seat.YOU, FullDeck))
        open()
        button("Continue your game").performClick()
        waitFor(hasText("Choose two for the crib"))
        val said = listen()
        for (c in DiscardAnalyzer.analyze(yourHand(), isDealer = true).first().toss) card(c).performClick()
        pressMain()
        waitFor(hasText("Choose a card to play"))
        // On the way back from another page, nothing has happened at the table.
        compose.onNodeWithContentDescription("Scoring chart").performClick()
        compose.onNodeWithText("During the play").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor(hasText("Choose a card to play"))

        val lead = said.lastOrNull().orEmpty()
        assertTrue("The computer's card is not in $said", lead.startsWith("The computer plays "))
        val starter = "The starter is ${FullDeck[12]}."
        assertEquals(listOf("Good toss", "The computer tosses two cards.", starter, lead), said)
    }

    /** All that Android keeps when it closes an app in the background is which page was open, and where on it. */
    private fun closeInTheBackground() {
        app.onActivity { it.viewModelStore.clear() }
        app.recreate()
    }

    @Test
    fun theFirstGameExplainsEveryStep() {
        button("Learn to play").performClick()
        openFromList("Play with every step explained")
        for (c in cardsOf("KH 3C 6D 2S KS QS")) card(c).assertExists()
        compose.onNodeWithText("Choose two cards to toss").assertExists()
        playUntil(hasText("Deal the next hand"))
    }

    @Test
    fun anExplanationLeavesTheCountInViewOnASmallScreen() {
        button("Learn to play").performClick()
        openFromList("Play with every step explained")
        app.onActivity {
            it.window.setLayout(LayoutParams.MATCH_PARENT, (600 * it.resources.displayMetrics.density).toInt())
        }
        playUntil(hasText("Look for points"))
        val explanation = button("Got it").fetchSemanticsNode().boundsInRoot
        val count = compose.onNodeWithText("Count").fetchSemanticsNode().boundsInRoot
        assertTrue("The count at $count is behind the explanation", count.top > explanation.bottom)
    }

    @Test
    fun aGameThatIsGivenUpLeavesItsMistakesToPracticeOn() {
        button("New game").performClick()
        playUntil(hasText("Choose two for the crib"))
        for (c in worstToss()) card(c).performClick()
        pressMain()
        waitFor(hasText("Carry on"))
        button("Carry on").performClick()
        waitFor(isYourMove)

        compose.onNodeWithContentDescription("Back").performClick()
        button("New game").performClick()
        goOn("Start new game")
        compose.onNodeWithContentDescription("Back").performClick()
        button("Learn and practice").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Your own mistakes"))
    }

    @Test
    fun aCostlyMoveWaitsUntilItIsTakenBackOrLeftToStand() {
        button("New game").performClick()
        playUntil(hasText("Choose two for the crib"))
        val hand = yourHand()
        val toss = worstToss()

        for (c in toss) card(c).performClick()
        pressMain()
        waitFor(hasText("Take it back"))
        for (c in toss) card(c).assertDoesNotExist()
        button("Take it back").performClick()
        for (c in hand) card(c).assertExists()

        for (c in toss) card(c).performClick()
        pressMain()
        waitFor(hasText("Carry on"))
        button("Carry on").performClick()
        waitFor(isYourMove)
        for (c in toss) card(c).assertDoesNotExist()
    }

    @Test
    fun aFinishedGameIsKeptAndItsMistakesComeBackInPractice() {
        button("Learn to play").performClick()
        openFromList("The endgame")
        openFromList("A close finish")
        playUntil(hasText("Choose two for the crib"))
        // The same mistake twice is still only one to practice on.
        val toss = worstToss()
        for (c in toss) card(c).performClick()
        pressMain()
        waitFor(hasText("Take it back"))
        button("Take it back").performClick()
        for (c in toss) card(c).performClick()
        pressMain()
        playUntil(hasText("How it went"))
        button("How it went").performClick()
        waitFor(hasText("cost you the most", substring = true))

        close()
        open()
        button("Learn and practice").performClick()
        openFromList("See how they went")
        waitFor(hasText(" won, ", substring = true))
        compose.onNode(hasText(" won, ", substring = true) and hasClickAction()).performClick()
        waitFor(hasText("cost you the most", substring = true))
        button("Practice your mistakes").performClick()
        waitFor(hasText("This is from one of your games", substring = true))
        answer()
        waitFor(hasText("Next"))
        app.recreate()
        goOn("Next")
        button("Next").assertDoesNotExist()
    }

    @Test
    fun theEndgameLevelGoesFromOneHandToTheNext() {
        val (hand, next) = Endgame.hands
        button("Learn to play").performClick()
        openFromList("The endgame")
        button(hand.title).performClick()
        compose.onNodeWithText(hand.intro).assertExists()
        for (c in hand.best) card(c).performClick()
        pressMain()
        playUntil(hasText("How it went"))
        assertTrue(hand.id in Store(preferences, context.filesDir).finishedLessons)
        button("How it went").performClick()
        compose.onNodeWithText(hand.takeaway).assertExists()
        waitFor(hasText("(yours)", substring = true))
        button("Next").performClick()
        compose.onNodeWithText(next.intro).assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNode(hasText(hand.title) and hasContentDescription("Finished")).assertExists()
    }

    @Test
    fun todaysFiveCanBeAnsweredOnce() {
        button("Learn to play").performClick()
        openFromList("Today's five")
        for (i in 1..5) {
            waitFor(hasText("$i of 5"))
            answer()
            waitFor(hasText("Next"))
            // The question will not be asked again, so what the coach says about the answer has to survive this.
            if (i == 1) app.recreate()
            // A double tap does no more than one, so it does not skip how it went.
            goOn("Next") { doubleClick() }
        }
        compose.onNodeWithText("of 5 right", substring = true).assertExists()
        goOn("Done")
        compose.onNodeWithText("Done for today", substring = true).performClick()
        button("Next").assertDoesNotExist()
        compose.onNodeWithText("of 5 right", substring = true).assertExists()
    }

    @Test
    fun everyDrillAsksAnswersAndMovesOn() {
        button("Learn to play").performClick()
        openFromList("Count hands")
        compose.onNodeWithContentDescription("0 points").performScrollTo().performClick()
        app.recreate()
        goOn("Next hand")
        compose.onNodeWithContentDescription("0 points").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()

        openFromList("Choose discards")
        waitFor(isSelectable())
        answer()
        waitFor(hasText("On average"))
        app.recreate()
        waitFor(hasText("On average"))
        compose.onNodeWithText("of 1 right", substring = true).assertExists()
        goOn("Next hand")
        waitFor(hasText("Toss these two"))
        compose.onNodeWithContentDescription("Back").performClick()

        openFromList("Choose a card to play")
        waitFor(isSelectable())
        answer()
        goOn("Next hand")
        waitFor(hasText("Choose a card"))
    }

    @Test
    fun aDoubleTapOpensOnlyOnePage() {
        // The second tap comes when the list is already up, with a lesson in the same place.
        button("Learn to play").performTouchInput { doubleClick() }
        compose.onNodeWithText("Learn and practice").assertExists()
    }

    @Test
    fun aDoubleTapOnAQuestionStopsAtThePageBehindIt() {
        button("New game").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        button("New game").performClick()
        waitFor(hasText("Keep playing") and isEnabled())
        val answer = button("Keep playing").fetchSemanticsNode()
        val place = answer.positionOnScreen + answer.size.toSize().center
        tapScreen(place)
        // Once the question is gone, a tap can reach the page, which has a button in the same place.
        compose.waitUntil(TIMEOUT) { isOnTop() }
        tapScreen(place)
        compose.onNodeWithText("Start a new game?").assertDoesNotExist()
        button("Continue your game").assertExists()
    }

    /** The answers can lie right on the button that brings the question up. */
    @Test
    fun aDoubleTapDoesNotAnswerTheQuestionItBringsUp() {
        button("New game").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        button("New game").performClick()
        button("Start new game").performClick()
        button("Keep playing").performClick()
        compose.onNodeWithText("Start a new game?").assertExists()

        goOn("Keep playing")
        button("Continue your game").assertExists()
    }

    private fun isOnTop(): Boolean {
        var isOnTop = false
        app.onActivity { isOnTop = it.hasWindowFocus() }
        return isOnTop
    }

    /** Taps whatever is there, because the second of two taps can land in another window. */
    private fun tapScreen(place: Offset) {
        val start = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, place.x, place.y, 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            InstrumentationRegistry.getInstrumentation().uiAutomation.injectInputEvent(event, true)
        }
    }

    @Test
    fun aDoubleTapLaysACard() {
        button("New game").performClick()
        playUntil(hasText("Choose a card to play"))
        val lowest = yourHand().minBy { it.rank }
        card(lowest).performTouchInput { doubleClick() }
        compose.waitUntil(TIMEOUT) { lowest !in yourHand() }
    }

    @Test
    fun settingsAndTheScoringChartOpenAndClose() {
        // Two taps that both arrive before the page is up still open it only once.
        val open = checkNotNull(button("Settings").fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        compose.runOnUiThread { repeat(2) { open() } }
        button("Count my own hands").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        button("Scoring chart").performScrollTo().performClick()
        compose.onNodeWithText("During the play").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        button("Learn to play").assertExists()
    }

    /** The main button either asks for cards or can be pressed. While the computer is busy it does neither. */
    private val isYourMove: SemanticsMatcher =
        hasText("Choose two for", substring = true) or hasText("Choose a card", substring = true) or hasText("Got it") or
            MainButtons.map { hasText(it, substring = true) and hasClickAction() and isEnabled() }
                .reduce(SemanticsMatcher::or)

    /** Plays whichever cards come first, whatever the coach makes of that, until there is an [end] to it. */
    private fun playUntil(end: SemanticsMatcher) {
        repeat(MOST_MOVES) {
            waitFor(isYourMove or end)
            when {
                exists(end) -> return
                exists(hasText("Got it")) -> button("Got it").performClick()
                exists(hasText("Choose two for the crib")) -> layCards(2)
                exists(hasText("Choose a card to play")) -> {
                    // Whatever the coach has to say, the count stays in view.
                    compose.onNodeWithText("Count").assertIsDisplayed()
                    layCards(1)
                }
                else -> pressMain()
            }
        }
        throw AssertionError("Nothing where ${end.description}, however long the game went on")
    }

    private fun yourHand(): List<Card> =
        FullDeck.filter { exists(hasContentDescription(it.spokenName) and isSelectable()) }

    private fun worstToss(): List<Card> {
        val isDealer = exists(hasContentDescription("You, ", substring = true) and hasContentDescription("dealer", true))
        return DiscardAnalyzer.analyze(yourHand(), isDealer).last().toss
    }

    /** Answers a question in practice, rightly or not. The second tap must not skip what the coach says about it. */
    private fun answer() {
        selectCards(if (exists(hasText("Which two", substring = true))) 2 else 1)
        mainButton().performTouchInput { doubleClick() }
    }

    /** Goes on from the coach's comment, which stays up for a moment whatever the player does. */
    private fun goOn(label: String, tap: TouchInjectionScope.() -> Unit = { click() }) {
        waitFor(hasText(label) and hasClickAction() and isEnabled())
        button(label).performTouchInput(tap)
    }

    private fun layCards(n: Int) {
        selectCards(n)
        pressMain()
    }

    private fun selectCards(n: Int) {
        val live = compose.onAllNodes(isSelectable() and isEnabled())
        repeat(n) { live[it].performClick() }
    }

    private fun pressMain() {
        mainButton().performClick()
    }

    private fun mainButton(): SemanticsNodeInteraction {
        val label = MainButtons.first { exists(hasText(it, substring = true) and hasClickAction() and isEnabled()) }
        return compose.onNode(hasText(label, substring = true) and hasClickAction() and isEnabled())
    }

    private fun button(text: String): SemanticsNodeInteraction = compose.onNode(hasText(text) and hasClickAction())

    /** So quickly that the screen has not changed yet when the second tap arrives. */
    private fun SemanticsNodeInteraction.tapTwice() {
        val tap = checkNotNull(fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        compose.runOnUiThread { repeat(2) { tap() } }
    }

    private fun card(card: Card): SemanticsNodeInteraction =
        compose.onNode(hasContentDescription(card.spokenName) and isSelectable())

    /** The list only builds the entries that are on screen, so it has to be scrolled to the others. */
    private fun openFromList(title: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(title))
        button(title).performClick()
    }

    private fun exists(matcher: SemanticsMatcher) =
        compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    /** Says what was on the screen if [matcher] never turns up. */
    private fun waitFor(matcher: SemanticsMatcher) {
        try {
            compose.waitUntil(TIMEOUT) { exists(matcher) }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("Nothing where ${matcher.description}. On the screen: ${textOnScreen()}", e)
        }
    }

    private fun textOnScreen(): List<String> =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
            .map { node -> node.config[SemanticsProperties.Text].joinToString() }

    private companion object {
        /** Generous, because an emulator without hardware support can be many times slower than a phone. */
        const val TIMEOUT = 60_000L
        const val MOST_MOVES = 200
        val MainButtons = listOf("Cut", "Deal the", "Toss t", "Play ", "Say ", "Count ", "Carry on")
    }
}
