# Cribbage Coach

Two-player cribbage for Android against a computer opponent, with a tutorial for learning the rules and
then the strategy. It works offline and asks for no permissions.

- **Lessons**: short interactive lessons on the rules, then on strategy, and close finishes to win at the table.
- **A guided first game**: a real game that explains each stage as you reach it.
- **Coach**: a cat who gives hints before a move and comments after it, in any game. When a move is costly the game
  waits, and you can take it back. Turn her off in Settings.
- **Review**: after each game, how many of your choices were as good as any, and the three that cost the most. The
  last 50 games are kept.
- **Practice**: endless hands to count, discards to choose and cards to play. Your own mistakes come back until you
  get them right. There are five questions for each day, first the mistakes that are due and then new ones.

## Install

Build `app-release.apk` as described below, copy it to a phone running Android 8 or later and open it. Android asks
you to allow installs from wherever you opened it, because the app did not come from a store.

## Build

Open this folder in Android Studio and press Run, or from a terminal with the Android SDK installed:

```
./gradlew :app:installDebug      # build and install on a connected phone
./gradlew :app:assembleRelease   # smaller, faster APK in app/build/outputs/apk/release
./gradlew test                   # everything that can be tested without a phone
./gradlew connectedDebugAndroidTest   # uses the app like a person would; needs an emulator
```

The last one erases everything the app has saved, so run it on an emulator, not on your phone.

## Signing

Android only updates an app when the new version is signed with the same key as the old one. Otherwise the old
one has to be uninstalled first, and its games and progress go with it. So releases need one key that lasts,
kept somewhere safe and out of Git.

On your own computer, put these lines in `local.properties`, which Git ignores:

```
signing.storeFile=/path/to/cribbage-coach.jks
signing.storePassword=...
```

To make a new key, choose a password and run:

```
keytool -genkeypair -keystore cribbage-coach.jks -storetype PKCS12 -alias cribbage-coach -keyalg RSA -keysize 4096 -validity 18250 -dname "CN=Cribbage Coach"
```

On every push, GitHub runs the tests that need no phone and builds the app, in `.github/workflows/build.yml`. To
have it signed and kept with the run, add two secrets to the repository, under Settings, Secrets and variables,
Actions:

| Secret | What goes in it |
| --- | --- |
| `SIGNING_KEY` | The key file as base64 text: `base64 -w0 cribbage-coach.jks` |
| `SIGNING_PASSWORD` | Its password |

With no key set up, a release is signed with the debug key of the computer that builds it. That is fine for
trying it out, but it will not update a copy from anywhere else.

## Code

| Where | What |
| --- | --- |
| `core/.../rules` | Cards, scoring and the rules of the game. `GameEngine.apply` turns a state and an action into the next state. |
| `core/.../ai` | What each discard and each card played is worth on average, how often it wins late in a game, and the computer player. |
| `core/.../coach` | Explains decisions in words, and guides the first game. |
| `core/.../lessons` | The lessons and practice hands, as data. |
| `core/.../session` | Runs a game against the clock: turns, pauses, messages, hints, and a record of each choice. |
| `core/.../review` | What is kept of a finished game, and the practice that follows from it. |
| `app` | The Compose UI, and saving to the device. |

`core` is plain Kotlin with no Android in it. The computer and the coach only ever see a `PlayerView`,
which leaves out the other hand, the crib and the deck, so neither can cheat.

The lettering is [Fredoka](https://github.com/hafontia/Fredoka-One), used under the SIL Open Font
License. The license is in `app/src/main/assets/licenses`.

To add a lesson, add it to `Lessons.all`. The tests check every example and answer against the scoring
code and the discard and play analysis.
