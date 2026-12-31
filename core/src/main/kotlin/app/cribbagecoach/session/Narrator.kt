package app.cribbagecoach.session

import app.cribbagecoach.rules.Card
import app.cribbagecoach.rules.GameEvent
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.PegItem
import app.cribbagecoach.rules.PegKind
import app.cribbagecoach.rules.Phase
import app.cribbagecoach.rules.Seat
import app.cribbagecoach.rules.ShownHand
import app.cribbagecoach.rules.Skunk

/** Puts what happens at the table into words. */
internal object Narrator {

    /** The main button while something is in motion, and once the game is over, when it has nothing left to do. */
    val WAIT = TableAction("One moment", enabled = false)

    /** One line for each thing worth saying, in order. */
    fun describe(events: List<GameEvent>): List<String> {
        val lines = mutableListOf<String>()
        for (event in events) {
            when (event) {
                is GameEvent.DealCut -> lines += dealCut(event)
                is GameEvent.Dealt -> lines += when (event.dealer) {
                    Seat.YOU -> "You deal, so the crib is yours."
                    Seat.COMPUTER -> "The computer deals, so the crib is theirs."
                }
                is GameEvent.Discarded -> if (event.seat == Seat.COMPUTER) {
                    lines += "The computer tosses two cards."
                }
                is GameEvent.StarterCut -> lines += "The starter is ${event.card}."
                is GameEvent.CardPlayed -> lines += when (event.seat) {
                    Seat.YOU -> "You play ${event.card}."
                    Seat.COMPUTER -> "The computer plays ${event.card}."
                }
                is GameEvent.SaidGo -> lines += when (event.seat) {
                    Seat.YOU -> "You say \"go\"."
                    Seat.COMPUTER -> "The computer says \"go\"."
                }
                is GameEvent.Pegged -> lines += pegged(event)
                is GameEvent.HandCounted -> lines += counted(event)
                is GameEvent.GameWon -> lines += won(event)
                is GameEvent.CountRestarted, GameEvent.PlayFinished -> Unit
            }
        }
        return lines
    }

    /** What the main button says when it is up to the player to go on. */
    fun mainButton(game: GameState, selected: List<Card>): TableAction = when (game.phase) {
        Phase.CUT_FOR_DEAL -> when {
            game.dealCut == null -> TableAction("Cut for deal")
            game.dealSettled -> TableAction("Deal the cards")
            else -> TableAction("Cut again")
        }
        Phase.DISCARD -> when {
            selected.size < 2 -> TableAction("Choose two for the crib", enabled = false)
            game.dealer == Seat.YOU -> TableAction("Toss to your crib")
            else -> TableAction("Toss to the computer's crib")
        }
        Phase.CUT_STARTER -> TableAction("Cut the starter")
        Phase.PLAY -> when {
            game.mustSayGo(Seat.YOU) -> TableAction("Say \"go\"")
            selected.isEmpty() -> TableAction("Choose a card to play", enabled = false)
            else -> {
                val card = selected.single()
                TableAction("Play $card to make ${(game.play?.count ?: 0) + card.rank.value}")
            }
        }
        Phase.SHOW -> when (val turn = game.nextCount) {
            null -> TableAction("Deal the next hand")
            else -> TableAction("Count ${game.shownHand(turn).describe()}")
        }
        Phase.GAME_OVER -> WAIT
    }

    private fun dealCut(event: GameEvent.DealCut): String {
        val (yours, theirs) = event.cards
        return when (event.dealer) {
            null -> "You both cut ${yours.rank.pluralName}. Cut again."
            Seat.YOU -> "You cut $yours, the computer cuts $theirs. Low card deals first, so it's you."
            Seat.COMPUTER -> "You cut $yours, the computer cuts $theirs. Low card deals first, so it's the computer."
        }
    }

    private fun pegged(event: GameEvent.Pegged): String {
        val who = if (event.seat == Seat.YOU) "You peg" else "The computer pegs"
        return "$who ${event.points} for ${event.items.map(::reason).joinWithAnd()}."
    }

    private fun reason(item: PegItem): String = when (item.kind) {
        PegKind.FIFTEEN -> "fifteen"
        PegKind.THIRTY_ONE -> "thirty-one"
        PegKind.PAIR -> "a pair"
        PegKind.PAIR_ROYAL -> "three of a kind"
        PegKind.DOUBLE_PAIR_ROYAL -> "four of a kind"
        PegKind.RUN -> "a run of ${item.points}"
        PegKind.GO -> "the go"
        PegKind.LAST_CARD -> "last card"
        PegKind.HEELS -> "his heels, a jack as the starter"
    }

    private fun counted(event: GameEvent.HandCounted): String {
        val hand = event.hand
        val whose = if (hand.owner == Seat.YOU) "Your" else "The computer's"
        val what = if (hand.isCrib) "crib" else "hand"
        val worth = if (hand.score.total == 0) "worth nothing" else "worth ${hand.score.total}"
        return "$whose $what is $worth."
    }

    private fun won(event: GameEvent.GameWon): String {
        val result = if (event.winner == Seat.YOU) "You win" else "The computer wins"
        return when (event.skunk) {
            Skunk.NONE -> "$result."
            Skunk.SKUNK -> "$result with a skunk."
            Skunk.DOUBLE_SKUNK -> "$result with a double skunk."
        }
    }

    private fun List<String>.joinWithAnd(): String =
        if (size < 2) joinToString() else dropLast(1).joinToString() + " and " + last()
}

/** "your hand", "the computer's crib" and so on. */
fun ShownHand.describe(): String {
    val whose = if (owner == Seat.YOU) "your" else "the computer's"
    return "$whose ${if (isCrib) "crib" else "hand"}"
}
