# Proposals

The app already teaches the rules well, and its advice is sound for most of a game. What is missing is the rest of a coach's job: stopping when you make a mistake, remembering it, and having you practice it. No single change makes the app ten times better. Proposals 1 to 4 together are the big step.

Each proposal says how it was checked. "Simulated" means computer players rather than people, so treat those numbers as a guide. Things the app gets wrong are in the [correctness log](correctness-log.md).

| # | Proposal | Size | Needs first |
|---|---|---|---|
| 1 | An endgame level | Medium | Correctness log, 1 and 2 |
| 2 | Stop after a costly move, and allow a take-back | Small | |
| 3 | A review after each game | Medium | Proposal 5 |
| 4 | Practice for the play, and for your own mistakes | Small | Second half needs 3 |
| 5 | One signing key | Small | |
| 6 | A gentler opponent | Small | |
| 7 | Find the points you missed | Small | |

**Suggested order:** 5, 2, the correctness log, 1, 3, 4, then 6 and 7.

## 1. An endgame level

**What you'd see.** A new entry after the strategy lessons. You play four last hands, each with one idea, and then a real game that starts at 104–104.

| Idea | You–computer | Your cards | Right toss | Tempting toss | Wins in 100 |
|---|---|---|---|---|---|
| Take the sure points | 115–110, computer deals | 2♦ 4♦ 4♠ 6♣ 7♦ 9♥ | 6♣ 7♦ | 2♦ 9♥ | 100 against 83 |
| Go for the only hand that gets there | 107–117, computer deals | 5♣ 5♥ 7♣ 8♦ J♠ K♠ | 7♣ 8♦ | 8♦ K♠ | 23 against 9 |
| The play comes before the count | 118–119, computer deals | A♠ 4♣ 4♦ 5♠ 6♦ 6♥ | 6♦ 6♥ | A♠ 6♦ | 59 against 16 |
| You count second, so win it in the play | 117–116, you deal | 2♠ 4♣ 5♣ 7♦ 9♦ 9♥ | 9♦ 9♥ | 5♣ 7♦ | 68 against 41 |

**How it was checked.** Each toss was played out in 3,000 games with the app's own engine and Standard computer. The hands need picking in advance: depending on the score, no more than about 15 in 100 random late hands have one clear answer that average points would miss. A fifth idea, starving the computer's crib, produced no clear hands in 2,600 at the score tried, and was dropped. Starting at 104–104 already works with today's engine: 60 of 60 trial games finished, in about one and a half hands and 20 taps.

**Build.**

- Fix the coach first (log items 1 and 2). Today its hint is the tempting toss in all four hands, and it calls the right toss costly in two of them.
- Start each hand with `GameEngine().newGame(dealer, deck).copy(scores = …, backPegs = …)`.
- Give `Guide.kt` a second set of explanations. Change `SavedGame.guided` from yes/no to which guide is running, and still read old saves.
- Add the entry in `LearnScreen.kt`. After each hand, show how often each toss wins, with "Try again" for the same cards.

**Done when** the tests confirm all four answers, and the coach's hint agrees with each one.

## 2. Stop after a costly move, and allow a take-back

**What you'd see.** When a move costs you, the table waits. The comment sits beside the position it is about, with two buttons: "Carry on" and "Take it back". Praise shrinks to one line.

**How it was checked.** A correction in the play averages 38 words, but the computer moves 0.9 seconds after it appears. That happened to 210 of 216 corrections in 30 simulated games. If your card ended the count, the comment only appears once the cards have been cleared away. About three-quarters of the coach's words in a game are praise. A trial version in a scratch copy finished 40 of 40 simulated games, stopped 3.4 times a game, and put the position back exactly.

**Build.** In `GameSession.perform`, show the comment as the card is laid, and wait for the player if the verdict is `COSTLY`. Add the second button in `GameScreen.kt`. Two existing tests in `GameSessionTest` expect the game to keep moving, so they need updating.

**Done when** nothing on the table changes while a costly move is being explained, however long the player takes.

## 3. A review after each game

**What you'd see.** After the final score: how many of your choices were as good as any, and the three that cost most. Each shows the table as it was, what you chose, what was better and why. For example, from a trial run:

> Hand 8, at 97–81. You held 2♥ 7♠ on 6♦ 3♦ 7♣ 4♠ and played the 2. Better: the 7. Of the cards the computer could have, 12 score on the 2 and only 3 on the 7. Cost: about 3 points.

**How it was checked.** Today each comment is thrown away at your next move, and only the current game is saved. In two trial games, the existing coach found 32 and 35 choices, of which 10 and 12 could have been better. A game's record takes about 8 KB.

**Build.** Have `GameSession` record what you could see, what you chose and what it cost. Keep the last 50 games in a file rather than in the app's settings store. Add a review screen, opened from the end of a game. The coach already works out the better move in `Feedback.better`, which nothing uses yet.

**Done when** a review survives closing the app, and a game with no costly choices says so.

## 4. Practice for the play, and for your own mistakes

**What you'd see.** A third exercise, "Choose a card to play", next to counting and discards. Later, a "Today's five" button on the home screen, made from your own recent mistakes.

**How it was checked.** A simulated beginner gave up about 14 points a game on discards and 10 in the play, yet there is no practice for the play at all. In 1,914 positions from simulated games, 43 in 100 had one clearly best card. Two-thirds of those needed some thought, not just taking the points on offer.

**Build.** Add `nextPlay()` to `Drills.kt`, with the same "one good answer" rule that `nextDiscard()` uses, and a screen in `DrillScreens.kt`. Once reviews exist, bring back positions the player got wrong until they get them right twice.

**Done when** every question has one clearly best card, and a mistake from a game turns up in practice.

## 5. One signing key

**What you'd see.** Updates that install over the old version and keep your progress.

**How it was checked.** `app/build.gradle.kts` signs releases with the debug key of whichever machine builds them, and Android refuses an update signed with a different key. The README says the same. According to the cloud session that built the copy on your phone, that copy has its own key. The key lives in the session's temporary container and disappears with it. Do this before proposal 3, which gives the app progress worth keeping.

**Build.** Save the key from that container if it still exists. Otherwise make a new one and uninstall once. Keep the key out of the repository, read it from `local.properties` or the environment, and have GitHub run the tests and build the signed app on every push.

**Done when** a build from another machine updates the app on your phone without losing the saved game.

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
- **Tablet and large-text work.** It was tested and there was nothing to fix.
- **Online play and a chat coach.** Both need a network, and the app promises to work offline with no permissions. Today's explanations are also checked by tests, which a chat coach's could not be.
- **Two people on one phone.** "You" and "the computer" are written into the rules code and all the text, so it is a lot of work for little teaching.
