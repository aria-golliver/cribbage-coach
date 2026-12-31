package app.cribbagecoach.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.cribbagecoach.R
import app.cribbagecoach.coach.GuideNote
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.PlayedCard
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.ShownHand
import app.cribbagecoach.rules.Skunk
import app.cribbagecoach.session.GameSession
import app.cribbagecoach.session.Scene
import app.cribbagecoach.session.ScoreFlash
import app.cribbagecoach.session.TableState
import app.cribbagecoach.session.describe
import app.cribbagecoach.ui.theme.Palette

/**
 * The table. The coach has the [opening] to say before the cut for the deal and before a toss. Once a game [isOver],
 * the buttons in [whenOver] take the place of the usual ones.
 */
@Composable
fun GameScreen(
    session: GameSession,
    onScoring: () -> Unit,
    onSettings: (() -> Unit)?,
    onClose: () -> Unit,
    opening: Remark? = null,
    isOver: (GameState) -> Boolean = { it.winner != null },
    whenOver: @Composable RowScope.() -> Unit,
) {
    val table by session.table.collectAsStateWithLifecycle()
    val counting = table.scene == Scene.SHOW || (table.scene == Scene.GAME_OVER && table.game.lastCounted != null)
    val hasCoach = session.settings.coach || table.guided
    val doubleTaps = LocalDoubleTaps.current
    // First, so that a move is said before what the coach makes of it.
    Announcement(table.news.joinToString(" "))
    Box(Modifier.fillMaxSize().semantics { paneTitle = "Game" }) {
        Column(Modifier.fillMaxSize().padding(bottom = 8.dp)) {
            Header(table, onScoring, onSettings, onClose)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp)) {
                Board(table.game.scores, table.game.backPegs)
                if (counting) {
                    CountPanel(table, hasCoach, session::submitCount, Modifier.weight(1f))
                } else {
                    // Without a gap, because the play area leaves one for the shadow of its paper.
                    Column(Modifier.weight(1f)) {
                        PlayArea(table, opening, hasCoach, Modifier.weight(1f))
                        YourHand(table) {
                            // Tapping a card twice lays it.
                            doubleTaps.areMeant = table.scene == Scene.PLAY
                            session.tap(it)
                        }
                    }
                }
                if (!table.asksForCount) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // A hand that nobody has won is not stored. It ends when the usual button would come on.
                        if (isOver(table.game) && (table.isStored || table.action.enabled)) {
                            whenOver()
                        } else {
                            if (table.canAskForHint) SideButton("Hint", session::askForHint)
                            if (table.canTakeBack) SideButton("Take it back", session::takeBack)
                            MainButton(
                                table.action.label,
                                session::act,
                                Modifier.weight(1f),
                                enabled = table.action.enabled,
                            )
                        }
                    }
                }
            }
        }
        // Out of the way of the cards that it is about.
        table.note?.let {
            val place = if (counting || it.isAboutStarter) Alignment.BottomCenter else Alignment.TopCenter
            Note(it, place, session::dismissNote)
        }
    }
}

@Composable
private fun Header(table: TableState, onScoring: () -> Unit, onSettings: (() -> Unit)?, onClose: () -> Unit) {
    Row(
        // In front of the board, where the points come from.
        Modifier.zIndex(1f).fillMaxWidth().padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(R.drawable.ic_back, "Back", onClose)
        // Kept apart from the next one, or large text reads "You deal Computer".
        ScoreChip("You", "You deal", Seat.YOU, table, Modifier.weight(0.8f).padding(end = 8.dp))
        ScoreChip("Computer", "Computer deals", Seat.COMPUTER, table, Modifier.weight(1.2f))
        BarIcon(R.drawable.ic_scoring, "Scoring chart", onScoring)
        if (onSettings != null) BarIcon(R.drawable.ic_settings, "Settings", onSettings)
    }
}

@Composable
private fun ScoreChip(name: String, dealing: String, seat: Seat, table: TableState, modifier: Modifier) {
    val score = table.game.scores[seat]
    val isDealer = table.scene != Scene.CUT_FOR_DEAL && table.game.dealer == seat
    Column(
        modifier.clearAndSetSemantics {
            contentDescription = "$name, ${inPoints(score)}" + if (isDealer) ", dealer" else ""
        },
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).background(Palette.peg(seat), CircleShape))
            OneLine("$score", MaterialTheme.typography.titleLarge)
        }
        Box {
            OneLine(if (isDealer) dealing else name, MaterialTheme.typography.labelMedium, Palette.onTableSoft)
            table.flash?.takeIf { it.seat == seat }?.let { key(it.id) { Flash(it, Modifier.matchParentSize()) } }
        }
    }
}

/** Points floating up from the board to just below the score they were added to. */
@Composable
private fun Flash(flash: ScoreFlash, modifier: Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(1400)) }
    if (progress.value == 1f) return
    Text(
        "+${flash.points}",
        modifier
            .wrapContentSize(Alignment.TopStart, unbounded = true)
            .graphicsLayer {
                alpha = (2f - 2f * progress.value).coerceAtMost(1f)
                translationY = 10.dp.toPx() * (1f - progress.value)
            }
            .background(Palette.peg(flash.seat), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp),
        color = Palette.onPeg,
        style = MaterialTheme.typography.titleLarge,
    )
}

@Composable
private fun DealCut(game: GameState, opening: Remark?, hasCoach: Boolean, modifier: Modifier) {
    val cut = game.dealCut
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        val cutting = "Cut the deck to see who deals first. The lower card deals, and aces are low."
        Instruction(cutting, hasCoach, opening)
        Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Labelled("You") { if (cut == null) CardBack(CUT_CARD) else CardFace(cut.you, CUT_CARD) }
            Labelled("Computer") { if (cut == null) CardBack(CUT_CARD) else CardFace(cut.computer, CUT_CARD) }
        }
    }
}

private val CUT_CARD = 72.dp

/** What to do next, from Peggy if the coach is on. */
@Composable
private fun Instruction(text: String, hasCoach: Boolean, opening: Remark? = null) {
    if (hasCoach) {
        CoachSays(Mood.HAPPY) {
            if (opening != null) {
                PaperText(opening.title, style = MaterialTheme.typography.titleMedium)
                PaperText(opening.text, style = MaterialTheme.typography.bodyLarge)
            }
            PaperText(text, style = MaterialTheme.typography.bodyLarge)
        }
    } else {
        TableText(text)
    }
}

/**
 * Everything between the board and the player's cards. When a small screen or large text leaves too
 * little room, the count stays in view, what is written below it scrolls, and the computer's side is
 * left out until the next move clears the advice away.
 */
@Composable
private fun PlayArea(table: TableState, opening: Remark?, hasCoach: Boolean, modifier: Modifier) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val isShort = maxHeight < 308.dp
        val isTossing = table.scene == Scene.DISCARD && !table.game.hasTossed(Seat.YOU)
        Column(Modifier.fillMaxSize()) {
            // Weighted, so it only gets the height that the rest does not need.
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val centered = Modifier.align(Alignment.Center).verticalScroll(rememberScrollState())
                when (table.scene) {
                    Scene.CUT_FOR_DEAL -> DealCut(table.game, opening, hasCoach, centered)
                    Scene.GAME_OVER -> Result(table.game, centered)
                    else -> TheirSide(table.game, Modifier.allOrNothing())
                }
            }
            if (table.scene == Scene.PLAY) LaidCards(table.laid, table.count, isShort)
            // On a small screen this makes way for a note, which would otherwise cover the cards laid.
            val room = if (isShort && table.note != null) Modifier.height(0.dp) else Modifier
            Box(room.verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
                // Two lines are set aside for the log, so that the table does not jump about.
                val lines = if (isShort) Modifier else Modifier.heightIn(min = 40.dp)
                Remarks(table, opening.takeIf { isTossing }, isShort) { Log(table.log, lines) }
            }
        }
    }
}

/** Shows nothing at all when there is not enough height for everything. */
private fun Modifier.allOrNothing(): Modifier = layout { measurable, constraints ->
    val content = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val fits = content.height <= constraints.maxHeight
    layout(content.width, if (fits) content.height else 0) { if (fits) content.place(0, 0) }
}

/** The computer's cards, the crib and the starter. */
@Composable
private fun TheirSide(game: GameState, modifier: Modifier) {
    Row(modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.SpaceBetween, Alignment.Top) {
        val theirs = game.inHand(Seat.COMPUTER).size
        val label = if (theirs == 0) "Computer is out of cards" else "Computer's hand"
        // Weighted, so it gets the width that the crib and the starter leave, and closes up if that is little.
        Labelled(label, Modifier.weight(1f, fill = false)) {
            BoxWithConstraints(
                Modifier.clearAndSetSemantics { contentDescription = "The computer holds ${inCards(theirs)}" },
            ) {
                val gap = minOf((-10).dp, (maxWidth - SMALL_CARD * theirs) / maxOf(theirs - 1, 1))
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(theirs) { CardBack(SMALL_CARD) }
                    if (theirs == 0) CardSlot(SMALL_CARD)
                }
            }
        }
        Row(Modifier.padding(start = 12.dp), Arrangement.spacedBy(12.dp)) {
            Labelled(if (game.dealer == Seat.YOU) "Your crib" else "Their crib") {
                if (game.crib.isEmpty()) CardSlot(SMALL_CARD) else CardBack(SMALL_CARD)
            }
            Labelled("Starter") {
                val starter = game.starter
                if (starter == null) CardBack(SMALL_CARD) else CardFace(starter, SMALL_CARD)
            }
        }
    }
}

private val SMALL_CARD = 40.dp

@Composable
private fun LaidCards(laid: List<PlayedCard>, count: Int, isShort: Boolean) {
    val cardWidth = if (isShort) SMALL_CARD else 52.dp
    val stagger = if (isShort) 8.dp else 16.dp
    val countStyle = with(MaterialTheme.typography) { if (isShort) headlineSmall else displaySmall }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(
            Modifier.semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Count", style = MaterialTheme.typography.labelMedium, color = Palette.onTableSoft)
            Text("$count", style = countStyle)
        }
        BoxWithConstraints(Modifier.weight(1f).heightIn(min = cardHeight(cardWidth) + stagger)) {
            // Cards overlap just enough to fit, and each player's sit at their own height.
            val step = if (laid.size < 2) 0.dp else minOf(cardWidth + 4.dp, (maxWidth - cardWidth) / (laid.size - 1))
            laid.forEachIndexed { i, played ->
                val y = if (played.seat == Seat.YOU) stagger else 0.dp
                key(played.card) { LaidCard(played, cardWidth, Modifier.offset(x = step * i, y = y)) }
            }
        }
    }
}

@Composable
private fun LaidCard(played: PlayedCard, width: Dp, modifier: Modifier) {
    val arrival = remember { Animatable(0f) }
    LaunchedEffect(Unit) { arrival.animateTo(1f, tween(250)) }
    val from = if (played.seat == Seat.YOU) 60.dp else (-60).dp
    CardFace(
        played.card,
        width,
        modifier.graphicsLayer {
            translationY = from.toPx() * (1f - arrival.value)
            alpha = arrival.value
        },
    )
}

/** The show: each hand as it is counted, or the number pad when the player is counting their own. */
@Composable
private fun CountPanel(table: TableState, hasCoach: Boolean, onCount: (Int) -> Unit, modifier: Modifier) {
    val last = table.game.lastCounted
    val next = table.game.nextCount?.let(table.game::shownHand)
    // Each hand starts at the top of the page, however far the one before was scrolled.
    val scroll = key(table.asksForCount, table.game.counted) { rememberScrollState() }
    Column(
        modifier.fillMaxSize().verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when {
            next != null && table.asksForCount -> {
                UpNext(next, table, isFaceUp = true)
                Instruction("How many points is it worth, with the starter?", hasCoach)
                ScorePad(onCount)
            }
            last != null -> Counted(last, table, hasCoach)
            next != null -> {
                Log(table.log)
                UpNext(next, table, isFaceUp = next.owner == Seat.YOU)
            }
        }
    }
}

@Composable
private fun UpNext(hand: ShownHand, table: TableState, isFaceUp: Boolean) {
    val starter = table.game.starter ?: return
    Title(hand)
    if (isFaceUp) {
        CardRow(hand.cards.sortedWith(Card.ByRank), starter = starter)
    } else {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            repeat(hand.cards.size) { CardBack(56.dp) }
            CardFace(starter, 56.dp, Modifier.padding(start = 8.dp))
        }
        TableText("The non-dealer's hand is always counted first.", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Title(hand: ShownHand) = Text(
    hand.describe().replaceFirstChar(Char::uppercase),
    Modifier.semantics { heading() },
    style = MaterialTheme.typography.titleLarge,
)

@Composable
private fun Counted(hand: ShownHand, table: TableState, hasCoach: Boolean) {
    val starter = table.game.starter ?: return
    if (table.game.winner != null) Result(table.game)
    val ownCount = table.ownCount?.takeIf { it.turn == hand.turn }
    if (ownCount == null) {
        Title(hand)
    } else {
        val result = "You said ${ownCount.guess}" +
            if (ownCount.isRight) ", and that's right." else ". It's ${ownCount.actual}."
        // Once the game is over, the coach is needed beside the result.
        if (hasCoach && table.game.winner == null) {
            CoachSays(if (ownCount.isRight) Mood.CHEERING else Mood.SORRY, beside = { Title(hand) }) {
                PaperText(result, style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            Title(hand)
            TableText(result)
        }
    }
    CountBreakdown(hand.cards, starter, hand.isCrib)
}

@Composable
private fun Result(game: GameState, modifier: Modifier = Modifier) {
    val won = game.winner == Seat.YOU
    val margin = when (game.skunk) {
        Skunk.NONE -> ""
        Skunk.SKUNK -> "\nThat's a skunk: the loser never reached 91."
        Skunk.DOUBLE_SKUNK -> "\nThat's a double skunk: the loser never reached 61."
    }
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Standing(if (won) Pose.CHEERING else Pose.COMFORTING, 96.dp)
        Column(Modifier.weight(1f)) {
            Text(
                if (won) "You win" else "The computer wins",
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.displaySmall,
            )
            TableText("${game.scores.you} to ${game.scores.computer}.$margin")
        }
    }
}

/** What has just happened. The line before is a little softer, so that the newest reads first. */
@Composable
private fun Log(lines: List<String>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), Arrangement.Bottom) {
        lines.takeLast(2).forEachIndexed { i, line ->
            val isNewest = i == lines.takeLast(2).lastIndex
            TableText(
                line,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isNewest) Palette.onTable else Palette.onTableSoft,
            )
        }
    }
}

@Composable
private fun YourHand(table: TableState, onTap: (Card) -> Unit) {
    val hand = table.game.inHand(Seat.YOU)
    if (table.scene == Scene.CUT_FOR_DEAL) return
    val playable = table.game.playable(Seat.YOU)
    Box(Modifier.fillMaxWidth().heightIn(min = 96.dp), contentAlignment = Alignment.BottomCenter) {
        if (hand.isEmpty()) {
            Text("You're out of cards", Modifier.align(Alignment.Center), color = Palette.onTableSoft)
        } else {
            CardRow(
                hand,
                maxCardWidth = 72.dp,
                slots = maxOf(hand.size, 4),
                markOf = { card ->
                    when {
                        card in table.selected -> CardMark.SELECTED
                        card in table.hint?.cards.orEmpty() -> CardMark.ANSWER
                        table.scene == Scene.PLAY && card !in playable -> CardMark.FADED
                        else -> CardMark.NONE
                    }
                },
                onTap = onTap,
            )
        }
    }
}

/** An explanation the game waits for. It scrolls rather than taking up more than its half of the screen. */
@Composable
private fun Note(note: GuideNote, place: Alignment, onDismiss: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .semantics { paneTitle = note.title }
            // Dims past the edges too, because this box stops short of the system bars.
            .drawBehind { drawRect(Palette.shade, Offset(-size.width, -size.height), size * 3f) }
            // Keeps the table behind it from being touched.
            .pointerInput(Unit) {}
            .padding(16.dp),
        contentAlignment = place,
    ) {
        Box(Modifier.fillMaxHeight(0.5f), contentAlignment = place) {
            CoachSays(Mood.HAPPY, paper = Modifier.border(2.dp, Palette.action, MaterialTheme.shapes.medium)) {
                PaperText(note.title, style = MaterialTheme.typography.titleLarge)
                PaperText(
                    note.text,
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.bodyLarge,
                )
                MainButton("Got it", onDismiss, Modifier.align(Alignment.End))
            }
        }
    }
}
