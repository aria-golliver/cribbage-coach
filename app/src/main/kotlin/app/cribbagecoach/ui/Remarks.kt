package app.cribbagecoach.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.session.TableState
import app.cribbagecoach.ui.theme.Palette

/** What the coach has to say at the table. Only a comment on a move has a [verdict]. */
data class Remark(val title: String, val text: String, val verdict: Verdict? = null)

private fun TableState.remark(): Remark? =
    hint?.let { Remark(it.title, it.text) } ?: feedback?.let { Remark(it.title, it.text, it.verdict) }

/** What has just happened, and what the coach makes of it. Until she has something to say, that is the [opening]. */
@Composable
fun Remarks(table: TableState, opening: Remark?, isShort: Boolean, log: @Composable () -> Unit) {
    val current = table.remark() ?: opening
    // The last remark stays on its paper while that folds away.
    var remark by remember { mutableStateOf(current) }
    if (current != null) remark = current
    // Praise is one line, for those who already know why.
    var isOpen by remember(remark) { mutableStateOf(remark?.verdict == null || remark?.verdict == Verdict.COSTLY) }
    val unfold = Modifier.clickable(
        remember { MutableInteractionSource() },
        indication = null,
        role = Role.Button,
        onClick = { isOpen = true },
    )

    CoachSays(
        mood = when (remark?.verdict) {
            null -> if (table.hint == null) Mood.HAPPY else Mood.THINKING
            Verdict.BEST -> Mood.CHEERING
            Verdict.FINE -> Mood.HAPPY
            // Once the move is taken back, she is thinking about it with you.
            Verdict.COSTLY -> if (table.canTakeBack) Mood.SORRY else Mood.THINKING
        },
        isSpeaking = current != null,
        occasion = remark,
        width = if (isShort) 48.dp else 64.dp,
        beside = log,
        paper = if (isOpen) Modifier else unfold,
    ) {
        val said = remark ?: return@CoachSays
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PaperText(
                said.title,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = when (said.verdict) {
                    null -> Palette.ink
                    Verdict.COSTLY -> Palette.caution
                    else -> Palette.good
                },
            )
            if (!isOpen) PaperText("Why?", style = MaterialTheme.typography.labelLarge, color = Palette.inkSoft)
        }
        if (isOpen) PaperText(said.text)
    }
    // Two moves in a row can both be a "Good play", for different reasons.
    val occasion = current?.text.orEmpty()
    Announcement(current?.title.orEmpty(), occasion)
    Announcement(current?.text?.takeIf { isOpen }.orEmpty())
}
