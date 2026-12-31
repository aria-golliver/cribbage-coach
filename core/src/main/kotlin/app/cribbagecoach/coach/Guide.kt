package app.cribbagecoach.coach

import app.cribbagecoach.rules.COUNT_LIMIT
import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GAME_POINTS
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.PlayState
import app.cribbagecoach.rules.Rank
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.ShowTurn
import app.cribbagecoach.rules.cardsOf

/** An explanation of the stage a hand has reached. Each [id] is shown once per game. */
data class GuideNote(val id: String, val title: String, val text: String, val isAboutStarter: Boolean = false)

/** Walks a new player through their first game, a stage at a time. */
object Guide {
    /** Who deals the guided first hand, and the deck it is dealt from. */
    val firstDealer: Seat = Seat.COMPUTER
    val firstDeck: List<Card> = deckFor(
        you = cardsOf("KH 3C 6D 2S KS QS"),
        computer = cardsOf("QH 3H KC JD 10D KD"),
        starter = Card.parse("AS"),
    )

    /** What to explain to the human player when the game reaches [state], or null for nothing new. */
    fun noteFor(state: GameState): GuideNote? = when (state.phase) {
        Phase.DISCARD -> if (state.hasTossed(Seat.YOU)) null else discardNote(state)
        Phase.CUT_STARTER -> GuideNote(
            "starter",
            "The starter",
            "The crib now has four cards. Next, one card is cut from the deck and turned face up. " +
                "It is called the starter, and it counts as a fifth card in every hand and in the crib.",
            isAboutStarter = true,
        )
        Phase.PLAY -> state.play?.let { playNote(state, it) }
        Phase.SHOW -> showNote(state)
        Phase.CUT_FOR_DEAL, Phase.GAME_OVER -> null
    }

    private fun discardNote(state: GameState): GuideNote =
        if (state.dealer == Seat.YOU) {
            GuideNote(
                "discard-dealer",
                "This crib is yours",
                "Two cards go to the crib, an extra hand that counts for the dealer. " +
                    "That is you this time, so its points are yours. " +
                    "Keep the four best cards, and try to toss two that could score together.",
            )
        } else {
            GuideNote(
                "discard-non-dealer",
                "Choose two cards to toss",
                "Keep four cards that work together: ones that add up to 15, pairs, or runs like 6-7-8. " +
                    "The other two go to the crib, an extra hand that counts for the dealer. " +
                    "The computer is dealing, so try not to give it anything useful.",
            )
        }

    private fun playNote(state: GameState, play: PlayState): GuideNote? {
        val isYourTurn = play.turn == Seat.YOU
        val isFirstRound = play.finished.isEmpty()
        val laid = play.sequence.map { it.seat }
        return when {
            laid.isEmpty() && isFirstRound && state.starter?.rank == Rank.JACK -> heelsNote(state)
            laid.isEmpty() && !isFirstRound -> restartNote(play)
            !isYourTurn -> null
            laid.isEmpty() -> GuideNote(
                "lead",
                "You play first",
                "The player who did not deal starts, which is called leading. You take turns laying a card and " +
                    "adding it to the count: aces are 1 and face cards are 10. " +
                    "The safest start is a 4 or lower, because no single card can bring that to 15.",
            )
            state.mustSayGo(Seat.YOU) -> GuideNote(
                "go",
                "Say go",
                "The count can never pass 31, and none of your cards fit on ${play.count}. That is when you say go. " +
                    "The computer keeps playing if it can, and whoever lays the last card scores 1 point, " +
                    "or 2 for making exactly 31.",
            )
            play.saidGo == Seat.COMPUTER -> GuideNote(
                "computer-go",
                "The computer says go",
                "None of its cards fit under 31, so you carry on alone while yours do. " +
                    "The last card scores 1 point, or 2 if it brings the count to exactly 31.",
            )
            laid == listOf(Seat.COMPUTER) -> answerLeadNote(play)
            laid == listOf(Seat.YOU, Seat.COMPUTER) && isFirstRound -> secondCardNote(play)
            else -> null
        }
    }

    private fun heelsNote(state: GameState): GuideNote = GuideNote(
        "heels",
        "A jack for the dealer",
        "The starter is ${state.starter}. " +
            "When it is a jack, the dealer scores 2 points right away, called his heels. " +
            if (state.dealer == Seat.YOU) "You are the dealer, so they are yours."
            else "Now you start the play: lay any card.",
        isAboutStarter = true,
    )

    private fun answerLeadNote(play: PlayState): GuideNote {
        val lead = play.sequence.single().card
        return GuideNote(
            "answer-lead",
            "Your answer",
            "The computer led $lead, so the count is ${play.count}. " +
                if (play.count < 5) {
                    "No single card makes 15 from here, but matching it with another ${lead.rank.short} " +
                        "scores 2 points."
                } else {
                    "You score 2 points for bringing it to 15, or for matching it with another ${lead.rank.short}. " +
                        "If you can do neither, just lay any card for now."
                },
        )
    }

    private fun secondCardNote(play: PlayState): GuideNote = GuideNote(
        "second-card",
        "Look for points",
        "The computer played ${play.sequence.last().card}, so the count is ${play.count}. " +
            if (play.count in 5..14) {
                "You score 2 points if you bring it to 15 now or to 31 later, and 2 if you match the last card. "
            } else {
                "No single card makes 15 or 31 from here, but you score 2 points if you match the last card. "
            } +
            "If the last three or more cards make a run, in any order, you score 1 point for each.",
    )

    private fun restartNote(play: PlayState): GuideNote {
        val round = play.finished.last()
        val last = round.last().seat
        val reason =
            if (round.sumOf { it.card.rank.value } == COUNT_LIMIT) "The count reached 31, so it"
            else "Nobody could add a card without passing 31, so the count"
        val lead = when {
            play.turn == last && last == Seat.YOU -> "The computer has no cards left, so you carry on alone."
            play.turn == last -> "You have no cards left, so the computer carries on alone."
            play.turn == Seat.YOU -> "You lead this time, because the computer laid the last card."
            else -> "The computer leads this time, because you laid the last card."
        }
        return GuideNote("restart", "Back to zero", "$reason starts again from 0. $lead")
    }

    private fun showNote(state: GameState): GuideNote {
        val isYourDeal = state.dealer == Seat.YOU
        return when (state.nextCount) {
            ShowTurn.NON_DEALER_HAND -> GuideNote(
                "count-non-dealer",
                if (isYourDeal) "The computer counts first" else "Count your hand",
                "Each player's four cards are now counted together with the starter. " +
                    (if (isYourDeal) "The computer goes first" else "You go first") +
                    ", because the dealer always waits. " +
                    "Every 15 scores 2, every pair scores 2, and a run scores 1 for each card.",
            )
            ShowTurn.DEALER_HAND -> GuideNote(
                "count-dealer",
                if (isYourDeal) "Your turn to count" else "The dealer's hand",
                "Next is the dealer's hand, which is ${if (isYourDeal) "yours" else "the computer's"}. " +
                    "It is counted the same way, with the same starter. " +
                    "The order matters late in a game, because the first to reach $GAME_POINTS wins on the spot.",
            )
            ShowTurn.CRIB -> GuideNote(
                "count-crib",
                if (isYourDeal) "Your crib" else "The computer's crib",
                "Last comes the crib: the two cards you tossed, the two from the computer, and the starter. " +
                    if (isYourDeal) "You dealt, so you get its points."
                    else "The computer dealt, so it gets the points.",
            )
            null -> GuideNote(
                "next-deal",
                "The deal passes over",
                "That is the end of the hand. The deal changes sides every time, so " +
                    if (isYourDeal) "the computer deals next and gets the crib."
                    else "you deal next and the crib will be yours.",
            )
        }
    }

    /** A full deck that deals these cards, the first of them to the non-dealer. */
    internal fun deckFor(you: List<Card>, computer: List<Card>, starter: Card): List<Card> {
        val dealt = you.zip(computer).flatMap { it.toList() } + starter
        return dealt + (FullDeck - dealt.toSet())
    }
}
