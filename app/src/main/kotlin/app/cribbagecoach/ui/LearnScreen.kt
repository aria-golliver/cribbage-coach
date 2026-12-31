package app.cribbagecoach.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cribbagecoach.LevelGame
import app.cribbagecoach.R
import app.cribbagecoach.lessons.Endgame
import app.cribbagecoach.lessons.Lessons
import app.cribbagecoach.lessons.Track
import app.cribbagecoach.review.OwnMistakes
import app.cribbagecoach.review.Round
import app.cribbagecoach.ui.theme.Palette

const val GUIDED_GAME = "Play with every step explained"

@Composable
fun LearnScreen(
    finished: Set<String>,
    hasGame: Boolean,
    five: Round?,
    mistakes: OwnMistakes,
    pastGames: Int,
    onLesson: (String) -> Unit,
    onGuidedGame: () -> Unit,
    onEndgame: () -> Unit,
    onFive: () -> Unit,
    onMistakes: () -> Unit,
    onCountDrill: () -> Unit,
    onDiscardDrill: () -> Unit,
    onPlayDrill: () -> Unit,
    onPastGames: () -> Unit,
    onClose: () -> Unit,
) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Learn and practice", onClose)
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { SectionTitle("The rules") }
            items(Lessons.all.filter { it.track == Track.RULES }, key = { it.id }) { lesson ->
                Entry(
                    lesson.title,
                    lesson.summary,
                    number = Lessons.all.indexOf(lesson) + 1,
                    isDone = lesson.id in finished,
                    onClick = { onLesson(lesson.id) },
                )
            }
            item { SectionTitle("Your first game") }
            item {
                Entry(
                    GUIDED_GAME,
                    "A real game, starting with a hand picked to show you the ropes.",
                    onClick = { if (hasGame) isAsking = true else onGuidedGame() },
                )
            }
            item { SectionTitle("Strategy") }
            items(Lessons.all.filter { it.track == Track.STRATEGY }, key = { it.id }) { lesson ->
                Entry(
                    lesson.title,
                    lesson.summary,
                    number = Lessons.all.indexOf(lesson) + 1,
                    isDone = lesson.id in finished,
                    onClick = { onLesson(lesson.id) },
                )
            }
            item {
                Entry(
                    ENDGAME,
                    "Close games to win at the real table.",
                    number = Lessons.all.size + 1,
                    isDone = finished.containsAll(Endgame.hands.map { it.id } + LevelGame.CLOSING),
                    onClick = onEndgame,
                )
            }
            item { SectionTitle("Practice") }
            item { Entry(TODAYS_FIVE, five.progress(), onClick = onFive) }
            if (mistakes.due + mistakes.resting > 0) {
                item { Entry(OWN_MISTAKES, mistakes.summary(), enabled = mistakes.due > 0, onClick = onMistakes) }
            }
            item { Entry("Count hands", "Work out what a hand is worth, then check.", onClick = onCountDrill) }
            item {
                Entry("Choose discards", "Pick two for the crib and see how they compare.", onClick = onDiscardDrill)
            }
            item {
                Entry("Choose a card to play", "Find the best card in the middle of a count.", onClick = onPlayDrill)
            }
            if (pastGames > 0) {
                item { SectionTitle(PAST_GAMES) }
                item {
                    val summary = if (pastGames == 1) "One game to go over again." else "$pastGames games to go over again."
                    Entry("See how they went", summary, onClick = onPastGames)
                }
            }
        }
    }
    if (isAsking) {
        ReplaceGameDialog(onDismiss = { isAsking = false }) {
            isAsking = false
            onGuidedGame()
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
}

@Composable
fun Entry(
    title: String,
    summary: String,
    number: Int? = null,
    isDone: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        onClick,
        Modifier.fillMaxWidth().semantics { role = Role.Button },
        shape = MaterialTheme.shapes.medium,
        enabled = enabled,
        color = if (enabled) Palette.raised else Palette.raised.copy(alpha = 0.5f),
        contentColor = Palette.onTable,
    ) {
        Row(
            Modifier.padding(16.dp, 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (number != null) Badge(number, isDone)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = Palette.onTableSoft)
            }
        }
    }
}

@Composable
private fun Badge(number: Int, isDone: Boolean) {
    Surface(
        Modifier.size(34.dp),
        shape = CircleShape,
        color = if (isDone) Palette.action else Palette.background.last(),
        contentColor = if (isDone) Palette.onAction else Palette.onTable,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isDone) {
                Icon(painterResource(R.drawable.ic_done), "Finished", Modifier.size(20.dp))
            } else {
                Text("$number", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
