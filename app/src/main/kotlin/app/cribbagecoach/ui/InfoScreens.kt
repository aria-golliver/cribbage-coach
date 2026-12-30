package app.cribbagecoach.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cribbagecoach.ai.Level
import app.cribbagecoach.session.Look
import app.cribbagecoach.session.Settings
import app.cribbagecoach.ui.theme.palette

@Composable
fun SettingsScreen(settings: Settings, onChange: (Settings) -> Unit, onClose: () -> Unit) {
    Page("Settings", onClose) {
        Heading("The computer plays")
        Column(Modifier.selectableGroup()) {
            Choice("Easy", "Like a casual beginner, mistakes and all", settings.level == Level.EASY) {
                onChange(settings.copy(level = Level.EASY))
            }
            Choice("Standard", "Sensible discards and careful play", settings.level == Level.STANDARD) {
                onChange(settings.copy(level = Level.STANDARD))
            }
        }
        Heading("Table and cards")
        Column(Modifier.selectableGroup()) {
            Choice("Cute", "Pastels, and suits with little faces", settings.look == Look.CUTE) {
                onChange(settings.copy(look = Look.CUTE))
            }
            Choice("Classic", "Green felt and a wooden board", settings.look == Look.CLASSIC) {
                onChange(settings.copy(look = Look.CLASSIC))
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Heading("Help while you play", Modifier.weight(1f))
            Standing(if (settings.coach) Pose.HELLO else Pose.COMFORTING, 64.dp)
        }
        Toggle("Coach", "Offers hints and comments on your moves", settings.coach) {
            onChange(settings.copy(coach = it))
        }
        Toggle("Count my own hands", "Asks you for the score before showing it", settings.countOwnHands) {
            onChange(settings.copy(countOwnHands = it))
        }
    }
}

@Composable
private fun Choice(title: String, text: String, isSelected: Boolean, onSelect: () -> Unit) {
    OptionRow(
        title,
        text,
        Modifier.selectable(isSelected, role = Role.RadioButton, onClick = onSelect),
    ) { RadioButton(isSelected, onClick = null) }
}

@Composable
private fun Toggle(title: String, text: String, isOn: Boolean, onChange: (Boolean) -> Unit) {
    OptionRow(
        title,
        text,
        Modifier.toggleable(isOn, role = Role.Switch, onValueChange = onChange),
    ) { Switch(isOn, onCheckedChange = null) }
}

@Composable
private fun OptionRow(title: String, text: String, modifier: Modifier, control: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = palette.onTableSoft)
        }
        control()
    }
}

@Composable
fun ScoringScreen(onClose: () -> Unit) {
    Page("Scoring chart", onClose) {
        Heading("Counting hands and the crib")
        PointsTable(
            listOf(
                "Any cards adding up to 15" to "2",
                "Pair" to "2",
                "Three of a kind" to "6",
                "Four of a kind" to "12",
                "Run of 3 or more" to "1 a card",
                "Flush: all four cards in your hand" to "4",
                "Flush with the starter too" to "5",
                "Flush in the crib: all five only" to "5",
                "Nobs: jack in the starter's suit" to "1",
            ),
        )
        Heading("During the play")
        PointsTable(
            listOf(
                "Bringing the count to 15" to "2",
                "Bringing the count to 31" to "2",
                "Pair, matching the last card" to "2",
                "Third of a kind in a row" to "6",
                "Fourth of a kind in a row" to "12",
                "Finishing a run of 3 or more" to "1 a card",
                "Last to play before the count restarts" to "1",
                "Heels: the starter is a jack" to "2 to the dealer",
            ),
        )
        Heading("What cards are worth")
        PointsTable(
            listOf("Ace" to "1", "2 to 10" to "Face value", "Jack, queen, king" to "10"),
        )
    }
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(top = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
}

@Composable
private fun Page(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar(title, onClose)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { content() }
    }
}
