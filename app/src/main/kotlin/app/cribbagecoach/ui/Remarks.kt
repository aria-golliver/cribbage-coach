package app.cribbagecoach.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cribbagecoach.coach.Verdict
import app.cribbagecoach.session.TableState
import app.cribbagecoach.ui.theme.Palette

/** A hint, or a comment on a move. */
private data class Remark(val title: String, val text: String, val verdict: Verdict?)

private fun TableState.remark(): Remark? =
    hint?.let { Remark(it.title, it.text, verdict = null) }
        ?: feedback?.let { Remark(it.title, it.text, it.verdict) }

/** What has just happened, and under it what the coach makes of it. */
@Composable
fun Remarks(table: TableState, isShort: Boolean, log: @Composable () -> Unit) {
    val current = table.remark()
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
            null -> Mood.THINKING
            Verdict.BEST -> Mood.CHEERING
            Verdict.FINE -> Mood.HAPPY
            // Once the move is taken back, she is thinking about it with you.
            Verdict.COSTLY -> if (table.canTakeBack) Mood.SORRY else Mood.THINKING
        },
        isSpeaking = current != null,
        occasion = remark,
        width = if (isShort) 48.dp else 64.dp,
        beside = log,
        paper = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.then(if (isOpen) Modifier else unfold),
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
}
