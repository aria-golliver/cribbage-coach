# Correctness log

Things the app gets wrong, kept apart from the [proposals](proposals.md). Checked at commit `11da7ff` (version code 8) on 30 December 2026.

Nothing below has been fixed in the app yet. When something is, change its status and add the commit.

| # | Problem | Status |
|---|---|---|
| 1 | The discard coach ignores the score, and contradicts lesson 13 | Open, trial version works |
| 2 | The play coach mostly ignores the score too | Open, trial version works |
| 3 | A guided explanation is lost if the app closes while it is showing | Open, fix tried |
| 4 | Turning the coach off leaves its last words on screen | Open, fix tried |
| 5 | The quiz "A sure thing" doesn't say how many points the computer has | Open |

"Wins in 100" below comes from simulated games between two players as good as the Standard computer.

## 1. The discard coach ignores the score

**What happens.** Lesson 13, "Playing to the score", has a hand where you have 115 points, need 6 and count first. The right answer is to keep ace-4-4-king, because it is always worth at least 6. Put the same hand into a real game at 115–112 and the coach's hint is to toss the ace and king. Play the lesson's answer and it says "A better toss". The lesson is right: its toss wins 99.7 in 100, and the coach's wins 92.9.

**How often.** Once either player has 105 or more, the coach's toss gave up at least 5 wins in 100 in 121 of 2,120 discards, about 1 in 18. Below 90 points it almost never matters.

**Why.** `DiscardCoach.kt` and `DiscardAnalyzer.kt` rank tosses by average points and never look at either score. The tests missed it because this step is multiple choice, and only discard steps are compared with the analyzer.

**Fix.** Rank tosses by the chance of winning once either player has 105 or more.

- Add a table of the chance of winning from every pair of scores: 121 × 121 numbers, about 29 KB. Generate it with a test, the way `CribAveragesGenerator` makes the crib tables.
- For each possible toss, play out about 700 random deals and look up each result in the table. That took 63 ms per decision on one thread of a desktop PC. It has not been timed on a phone.
- Explain the choice by what the player needs: "You need 6, and this hand is worth at least 6 whatever the starter is."

A trial version picks the lesson's answer. Its table also agreed with 1,500 simulated games: where it said 60 to 70 wins in 100, the real figure was 66.

A shortcut is not enough. The rule "if you count first and a toss guarantees the win, take it" changed only 6 of the 2,120 discards.

**Test to add.** Turn "A sure thing" into a discard step that knows both scores, so `LessonAnswersTest` checks it. Add the four hands from the endgame level in the proposals.

## 2. The play coach mostly ignores the score too

**What happens.** The coach does spot a card that wins at once, and replies that would lose at once. Otherwise it goes by average points. For example, you deal at 119–113, hold 2♦ 2♥ 4♠ 9♠, and the computer has led J♣. The coach suggests a 2, which wins 77 in 100. The 9 wins 99.

**How often.** With either player at 105 or more, 85 of 4,215 choices of card gave up at least 5 wins in 100, about 1 in 50. Together with problem 1, that is roughly one clearly wrong tip for you in every 8 games.

**Fix.** Use the same table. `PlayAnalyzer.kt` already plays out every hand the computer could hold, so it can average the chance of winning instead of the points. That took 12 ms per decision here, against 9 ms today.

**Test to add.** The position above, with the 9 as the best card.

## 3. A guided explanation is lost if the app closes while it is showing

**How to see it.** Open Learn and practice, then "Play with every step explained". Close the app fully while "Choose two cards to toss" is on screen. Reopen it and continue the game. The explanation is gone for good and the cards are live.

**Why.** `showNote()` in `GameSession.kt` records an explanation as seen when it appears, not when the player dismisses it.

**Fix.** Move the two lines that record and save it from `showNote()` to `dismissNote()`. In a scratch copy the explanation came back after a restart, and all 10 tests in `GameSessionTest` still passed.

**Test to add.** Restart from the saved game while an explanation is up, and expect the same one.

## 4. Turning the coach off leaves its last words on screen

**How to see it.** Ask for a hint, open Settings, turn Coach off and go back. The hint is still there until your next move.

**Fix.** In the `settings` setter in `GameSession.kt`, clear `hint` and `feedback` when the coach is off. Tried in the same scratch copy, with the same tests passing.

**Test to add.** Switch the coach off while a comment is showing, and expect no hint or comment.

## 5. "A sure thing" doesn't say how many points the computer has

The answer depends on it. With the computer at 112 the lesson's toss is clearly right. With the computer at 116 the two choices are about even, at 89 and 90 wins in 100. Say that the computer has 112.

## Checked and found right

- **Rules and scoring.** The existing tests count all 12,994,800 possible hands against the published figures, and check thousands of random games step by step. They pass.
- **The hand-counting lessons.** Every worked answer was checked by hand.
- **The numbers in the strategy lessons.** In 40,000 simulated deals the dealer averaged 16.3 points and the other player 10.3. The lesson says 16 or 17, and 10 or 11.
- **Discard advice early in a game.** Even with the play counted in, the coach's toss gave up only 0.04 points a hand on average.
- **The crib averages it quotes.** Typically within 0.1 points of simulated deals, and within 0.4 at worst.
- **The coach's wording.** No grammar or formatting slips in 66,497 generated comments.
- **The deal.** With equal players, your seat won 50.3 in 100 of 6,000 games.
- **Saved games.** A half-played hand came back exactly as it was after the app was force-stopped.
- **Large text and tablets.** The game table was fine at 130% and 200% text, and on a tablet-sized screen both ways round.

**Not checked:** a real phone, TalkBack by ear, and the Classic look in use.
