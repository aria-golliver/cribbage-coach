# Proposals

Proposals 1 to 5 are built, in version 1.1. Proposals 6 and 7 and the smaller ideas are still open. Things the app got wrong are in the [correctness log](correctness-log.md).

Each proposal says how it was checked. "Simulated" means computer players rather than people, so treat those numbers as a guide.

| # | Proposal | Status |
|---|---|---|
| 1 | An endgame level | Built |
| 2 | Stop after a costly move, and allow a take-back | Built |
| 3 | A review after each game | Built |
| 4 | Practice for the play, and for your own mistakes | Built |
| 5 | One signing key | Built, but not yet tried on GitHub |
| 6 | A gentler opponent | Open, small |
| 7 | Find the points you missed | Open, small |

## 1. An endgame level

**What you see.** "The endgame", the last entry under Strategy. You play four last hands, each with one idea, and then a real game that starts close to the end. After each hand you see where it was lost, and how often each toss wins.

| Idea | You–computer | Your cards | Right toss | Tempting toss | Wins in 100, right and tempting |
|---|---|---|---|---|---|
| Take the sure points | 115–110, computer deals | 2♦ 4♦ 4♠ 6♣ 7♦ 9♥ | 6♣ 7♦ | 2♦ 9♥ | 100, 84 |
| Go for the hand that can get there | 107–115, computer deals | 5♣ 5♥ 7♣ 8♦ J♠ K♠ | 7♣ 8♦ | 8♦ K♠ | 43, 17 |
| The play comes before the show | 118–119, computer deals | A♠ 4♣ 4♦ 5♠ 6♦ 6♥ | 6♦ 6♥ | A♠ 6♦ | 60, 25 |
| You count second, so win it in the play | 118–117, you deal | 2♣ 4♦ 5♣ K♣ K♦ K♠ | K♣ K♦ | 2♣ 4♦ | 75, 47 |

**Different from the proposal.**

- **The closing game starts at 110–110**, not 104–104. From 104, whoever deals first wins 80 games in 100. From 110 it is 55, and nearly every game ends in the first hand.
- **Hand 2 is at 107–115**, not 107–117. At 117 the right toss wins only about 1 game in 4, which would be a poor reward for finding it.
- **Hand 4 has other cards.** In the proposed hand another toss was nearly as good.
- **In hand 3 the 5 and a 6 do nearly as well.** Played out, that toss wins 57 games in 100 and the two 6s win 59. The coach calls it slightly worse, and the hand counts as done with either.
- The level has screens of its own, so `Guide.kt` and saved games stayed as they were.

**Tests** confirm all four answers, and that the coach's hint agrees with each one.

## 2. Stop after a costly move, and allow a take-back

**What you see.** When a move costs you, the table waits. The comment stands beside the position it is about, with two buttons: "Carry on" and "Take it back".

**Tests** confirm that nothing on the table changes meanwhile, and that taking a move back restores the position exactly.

## 3. A review after each game

**What you see.** "How it went", after the final score: how many of your choices were as good as any, and the three that cost the most. Each shows the table as it was, what you chose, what was better and why. The last 50 games are kept, under "Past games".

**Tests** confirm that a review survives closing the app. A game without costly choices says so.

## 4. Practice for the play, and for your own mistakes

**What you see.** "Choose a card to play", next to counting and discards. "Today's five" on the home screen, which starts with your own mistakes and fills up with new positions. "Your own mistakes" asks the ones that are due. A mistake counts as learned once you get it right twice, on different days.

**Tests** confirm that every question about a card has one clearly best answer, and that a mistake from a game turns up in practice.

## 5. One signing key

**What you see.** Updates that install over the old version and keep your progress. The version on your phone has another key, so it has to be uninstalled once.

**Done so far.** There is a new key, and it is not in the repository. A release built with it installs over an older one and keeps the saved game, on an emulator. GitHub is set up to run the tests and build the signed app on every push, but that has not run yet. It needs the two secrets described under "Signing" in the [README](../README.md).

## 6. A gentler opponent

**What you'd see.** A level below Easy, and a suggestion to move up once you win most games.

**How it was checked.** Easy misses points only 1 time in 10. A simulated beginner who misses a third of the points won 29 in 100 games against it. Against an opponent that misses half, the same beginner won 62.

**Build.** Add a level to `ComputerPlayer.kt` that misses about half the points, and an option in `InfoScreens.kt`.

**Done when** a test shows that beginner winning 55 to 65 games in 100 against it.

## 7. Find the points you missed

**What you'd see.** After a wrong count, "Find what you missed" lets you tap the cards that score before the answer is shown.

**How it was checked.** Today the app says "You said 12. It's 29." and lists the answer. The lessons already have the better exercise, where you tap the cards that make each score. That this would help is a judgment; there is no data on how people miscount.

**Build.** Reuse `Find` from `LessonScreen.kt`, with the answers from `HandScorer.score`.

**Done when** it works for any hand or crib, in games and in practice.

## Smaller ideas, not measured

- **Check a real hand.** Pick any five cards and see the count, for games at a real table. `CountBreakdown.kt` does the work; only a card picker is new.
- **Vibration when you score.** The app has no sound or vibration today. It needs no permission.

## Left out

- **An Expert level.** A player that knew the score beat Standard only 51.8 in 100 games, give or take 0.5. That is too small to notice.
- **Tablet work.** It was tested and there was nothing to fix.
- **Online play and a chat coach.** Both need a network, and the app promises to work offline with no permissions. Today's explanations are also checked by tests, which a chat coach's could not be.
- **Two people on one phone.** "You" and "the computer" are written into the rules code and all the text, so it is a lot of work for little teaching.
