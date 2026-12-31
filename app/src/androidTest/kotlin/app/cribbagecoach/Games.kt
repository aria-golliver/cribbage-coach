package app.cribbagecoach

import app.cribbagecoach.rules.FullDeck
import app.cribbagecoach.rules.GameAction
import app.cribbagecoach.rules.GameEngine
import app.cribbagecoach.rules.GameState
import app.cribbagecoach.rules.PerSeat
import app.cribbagecoach.rules.Seat

/** A game that ends by itself: only the computer has a card left, and the next point wins. */
fun aboutToEnd(): GameState {
    val engine = GameEngine()
    var game = engine.newGame(Seat.COMPUTER, FullDeck)
    for (seat in Seat.entries) game = engine.apply(game, GameAction.Discard(seat, game.hands[seat].take(2))).state
    game = engine.apply(game, GameAction.CutStarter).state
    while (game.inHand(Seat.YOU).isNotEmpty() || game.inHand(Seat.COMPUTER).size > 1) {
        val turn = checkNotNull(game.play).turn
        val card = game.playable(turn).firstOrNull()
        game = engine.apply(game, if (card == null) GameAction.SayGo(turn) else GameAction.PlayCard(turn, card)).state
    }
    return game.copy(scores = PerSeat(120, 120))
}
