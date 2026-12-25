# Nachzug

Android app that analyses chess games from PGN files. Stockfish rates every move right on your phone: no internet, no account, no ads. Then you go through the game move by move.

*Nachzug* is German chess slang for playing the second move, in other words the black side.

## Features

- Paste a PGN, open it as a file or share it from another app
- Every move rated from “Brilliant” to “Blunder”, with a short explanation
- Accuracy of both sides and a graph of the winning chances
- Play through the better line on the board
- Missed mates play automatically until checkmate
- Enter your username and the app recognises your side and shows whether you won
- English and German, following the language of your phone

## Install

Download the APK from [Releases](../../releases). It runs on ARM devices with Android 8 or later. The first time, Android asks whether you want to allow apps from this source. There are no plans for an iOS version.

Please only analyse finished games. Chess platforms prohibit engine help in ongoing games.

## Build

Requires JDK 17 and Android SDK 37 (set `ANDROID_HOME`).

```sh
cd android
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

Without your own key, the APK is signed with the debug key. To use your own, create `android/keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.

## Structure

- `android/`: the app (Kotlin, Jetpack Compose)
- `android/tools/`: generate the opening book, the pieces and the app icon
- `algorithm/`: reference implementation of the ratings in Node. The tests compare the app against it. Run it with `npm i && node analyze.cjs opera.pgn 16 > out.json`
- `design/pieces/`: the pieces as SVG

## How moves are rated

Stockfish evaluates the position before and after each move at depth 16. The evaluation is converted to a winning chance, and the rating depends on how many percentage points the move costs. The thresholds are in `algorithm/thresholds.json`. “Brilliant”, “Great” and “Miss” as well as the accuracy are approximations. Accuracy can vary by a few points between runs.

## License

Nachzug is licensed under the [GPL-3.0](LICENSE). It uses:

| Part | Source | License |
|---|---|---|
| Engine | [Stockfish](https://github.com/official-stockfish/Stockfish) 18 | GPL-3.0 |
| Engine on Android | [Stockfish Multiplatform](https://github.com/Axl-Lvy/Stockfish-Multiplatform) 0.2.0 | GPL-3.0 |
| Engine in `algorithm/` | [stockfish.js](https://github.com/nmrugg/stockfish.js) 18 | GPL-3.0 |
| Calibration, rules for Brilliant, Great and Miss | [Chess Yes](https://github.com/fahad-96/chessYes), modified | GPL-3.0 |
| Openings | [lichess-org/chess-openings](https://github.com/lichess-org/chess-openings) | CC0 |
| Pieces | Colin M. L. Burnett (“cburnett”) | GPL-2.0+ |
| Font | [Atkinson Hyperlegible Next](https://github.com/googlefonts/atkinson-hyperlegible-next) | [OFL 1.1](licenses/OFL-Atkinson-Hyperlegible-Next.txt) |

Nachzug is an independent project and not affiliated with any chess platform.
