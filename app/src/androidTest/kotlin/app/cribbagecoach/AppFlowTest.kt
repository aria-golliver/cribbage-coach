package app.cribbagecoach

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cribbagecoach.ai.DiscardAnalyzer
import app.cribbagecoach.lessons.CountStep
import app.cribbagecoach.lessons.DiscardStep
import app.cribbagecoach.lessons.FindStep
import app.cribbagecoach.lessons.Lesson
import app.cribbagecoach.lessons.Lessons
import app.cribbagecoach.lessons.PlayStep
import app.cribbagecoach.lessons.QuizStep
import app.cribbagecoach.lessons.ReadStep
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.HandScorer
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

/** Uses the app the way a person would, through what is on the screen. Run it on an emulator. */
@RunWith(AndroidJUnit4::class)
class AppFlowTest {
    /** Starts every test as if the app had just been installed, which erases whatever it had saved. */
    @get:Rule(order = 0)
    val freshInstall = object : ExternalResource() {
        override fun before() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            context.getSharedPreferences("cribbage", Context.MODE_PRIVATE).edit(commit = true) { clear() }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun everyLessonCanBeFinished() {
        button("Learn to play").performClick()
        openFromList(Lessons.all.first().title)
        Lessons.all.forEachIndexed { i, lesson ->
            finish(lesson)
            if (i < Lessons.all.lastIndex) button("Next: ${Lessons.all[i + 1].title}").performClick()
        }
        button("Back to all lessons").performClick()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("The rules"))
        compose.onNodeWithText("The rules").assertIsDisplayed()
    }

    @Test
    fun aLessonGoesOnWhereItWasLeftAndStartsOverOnceItIsDone() {
        val lesson = Lessons.all.first()
        button("Learn to play").performClick()
        openFromList(lesson.title)
        button("Next").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        openFromList(lesson.title)
        compose.onNodeWithText(lesson.steps[1].title).assertExists()

        button("Back").performClick()
        finish(lesson)
        button("Back to all lessons").performClick()
        openFromList(lesson.title)
        compose.onNodeWithText(lesson.steps.first().title).assertExists()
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
                    compose.onNodeWithText("$total is right").assertExists()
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
        var wasRecreated = false
        repeat(MOST_MOVES_IN_A_HAND) {
            waitFor(isYourMove)
            when {
                exists(hasText("Deal the next hand")) -> return
                exists(hasText("Choose two for the crib")) -> layCards(2)
                exists(hasText("Choose a card to play")) -> {
                    if (!wasRecreated) {
                        compose.activityRule.scenario.recreate()
                        waitFor(hasText("Choose a card to play"))
                        wasRecreated = true
                    }
                    // Whatever the coach has to say, the count stays in view.
                    compose.onNodeWithText("Count").assertIsDisplayed()
                    layCards(1)
                }
                else -> pressMain()
            }
        }
        throw AssertionError("The hand never ended")
    }

    @Test
    fun aCostlyMoveWaitsUntilItIsTakenBackOrLeftToStand() {
        button("New game").performClick()
        waitFor(isYourMove)
        while (!exists(hasText("Choose two for the crib"))) {
            pressMain()
            waitFor(isYourMove)
        }
        val hand = FullDeck.filter { exists(hasContentDescription(it.spokenName) and isSelectable()) }
        val isDealer = exists(hasContentDescription("You, 0 points, dealer"))
        val toss = DiscardAnalyzer.analyze(hand, isDealer).last().toss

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

    /** The main button either asks for cards or can be pressed. While the computer is busy it does neither. */
    private val isYourMove: SemanticsMatcher =
        hasText("Choose t", substring = true) or hasText("Choose a card", substring = true) or
            MainButtons.map { hasText(it, substring = true) and hasClickAction() and isEnabled() }
                .reduce(SemanticsMatcher::or)

    private fun layCards(n: Int) {
        val live = compose.onAllNodes(isSelectable() and isEnabled())
        repeat(n) { live[it].performClick() }
        pressMain()
    }

    private fun pressMain() {
        val label = MainButtons.first { exists(hasText(it, substring = true) and hasClickAction() and isEnabled()) }
        compose.onNode(hasText(label, substring = true) and hasClickAction() and isEnabled()).performClick()
    }

    @Test
    fun bothDrillsAskAnswerAndMoveOn() {
        button("Learn to play").performClick()
        openFromList("Count hands")
        compose.onNodeWithContentDescription("0 points").performScrollTo().performClick()
        button("Next hand").performClick()
        compose.onNodeWithContentDescription("0 points").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()

        openFromList("Choose discards")
        waitFor(isSelectable())
        val hand = compose.onAllNodes(isSelectable())
        repeat(2) { hand[it].performClick() }
        button("Toss these two").performClick()
        compose.onNodeWithText("On average").assertExists()
        button("Next hand").performClick()
        waitFor(hasText("Toss these two"))
    }

    @Test
    fun settingsAndTheScoringChartOpenAndClose() {
        button("Settings").performScrollTo().performClick()
        button("Count my own hands").performScrollTo().performClick()
        for (look in listOf("Classic", "Cute")) button(look).performScrollTo().performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        button("Scoring chart").performScrollTo().performClick()
        compose.onNodeWithText("During the play").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        button("Learn to play").assertExists()
    }

    private fun button(text: String): SemanticsNodeInteraction = compose.onNode(hasText(text) and hasClickAction())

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
        const val MOST_MOVES_IN_A_HAND = 60
        val MainButtons = listOf("Cut", "Deal the", "Toss to", "Play ", "Say ", "Count ", "Carry on")
    }
}
