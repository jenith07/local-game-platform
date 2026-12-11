# local-game-platform

Game Night (`com.sqftware.gamenight`): card, dice, domino and board games with friends in the same room, with no internet, or elsewhere by invite. It is a platform, not one game: each game is a rules module on shared constructs. Native Kotlin + Jetpack Compose, built and tested entirely from the CLI.

How each part works is in its KDoc. A PR adds a line here only for a new invariant or product decision, never for a feature.

## Invariants

- **The host is the authority.** It runs the rules and builds every view. A guest has no game logic: it sends moves, and is sent only what its seat may see.
- **A game is pure rules,** with a seeded shuffle: its state, each seat's choices and their effects, and its views. What players should see happen by itself is a step of its own (`Game.onward`).
- **One table screen plays every game,** from its piles and legal moves alone, through `SeatLink`, whichever phone hosts. A screen of a game's own is the escape hatch, not the norm.
- **The page in the browser is a second table screen,** with no build step and nothing from the internet. What a seat can do is worked out in both `Picking.kt` and `offer.js`: a change to one is a change to both, as is a new kind of move or view.
- **Devices sit together only if two versions agree.** Raise `PROTOCOL` with any change to the messages that an older app could not read, and `TABLE_WIRE` with any to the moves and views in them. `WireTest` and `TableWireTest` pin both.
- **A tap never plays into what its player has not seen.** A move answers a snapshot and goes stale (`Match.play`), and one newly offered cannot be touched for a moment (`Offered`), except where a game has no choices, as War.
- **A race goes to whoever moved first on their own screen,** so hosting is no advantage (`HostedMatch`). That holds up every move, so only while `Game.isContested`.
- **A secret lies face down even on its own player's screen,** until they peek, where a game says so (`PileOf.peekers`). Nothing else there may tell of it: moves, sounds or whose turn it is.
- **The cards stay where they are as what can be done changes,** so buttons keep to one line. Nothing touchable waits for an animation.
- **A move is heard as it is made,** never after its piece is down, so a recording starts without silence. `RecordingsTest` lists the few that wait.
- **The cards come first on a small screen:** a hand's are at least 48dp wide down to a 360x640dp phone (pieces that never overlap are as wide as fits), and text among them follows the font scale only up to 1.3.
- **Any website can link into the app,** so a link joins by itself only a table nearby.
- **Anyone can reach a port opened to the internet,** so a line that does not know the invite's secret never reaches the `Room` (`Seal`, and `seal.js` on the page).

## Product decisions

- The rules are enforced: the app deals, keeps the turns, allows only legal moves and names the winner. A table without rules is just another game (Open Table).
- A game looks as it does in person: its cards, board and pieces are drawn to match photos of the real ones, in the app and on the page, never to a design of our own.
- A game sounds as it does in person: each sound is a recording that the owner picked by ear.
- Only the phone that hosts plays music, so that a room of phones does not play over itself, and it gives way to anything else that phone plays.
- Players are friends on Android 14 or newer. No accounts: a player is a name kept on the device.
- Play nearby is over a shared Wi-Fi or a hotspot, which a browser can join too. Nearby Connections, for Android alone, could be a second transport.
- Anything without the app plays in its browser. The lobby's QR code opens the app, or the page without it.
- Friends elsewhere come straight to the host's home by an invite: one link, to open in a browser or paste in the app. There is no server, so a home with no public address cannot host them.
- Every seat at one phone is offered only where seats take turns. With hands or a score sheet, the phone is passed around and shows a hand only while its player looks.
- A table outlasts its games: its host picks the next, or has everyone vote, where each checks every game they would play and a tie is drawn at random.
- A guest's seat is held while its game lasts, even after a Leave, and a dropped guest asks for it back for 30 seconds. The host can end a game and keep the table.
- The app stays at its table while out of sight, and says so in a notification if its player allows.
- Everyone at a table sees the look its host likes.
- The host keeps the night's scoreboard from table to table, until it is cleared, the app closes or six hours pass without a game. Each phone keeps its own player's stats. Games at one phone count for nobody.
- An update is offered at home, never at a table.
- Cards won in a round or a trick lie on the table until their winner takes them.
- A setup starts from the house rules last played with on that phone.
- Shithead, on by default: swapping before play, a 2 on anything, a 10 or four of a kind burns. Off: jokers, a 5 or 7 to play under (which may go on anything), more decks (two or more past 5 players), an 8 skips (with two left, its player goes again only if they can follow it). Fixed: 3 down, 3 up and 3 in hand; equal or higher; several of a rank only from the hand; a burn plays again; the pile may be taken by choice; the first to play the lowest rank starts.
- War is played until one player has every card. Its rules: how many cards a war lays face down, and jokers that beat aces (off).
- Naming: Shithead in the app, "Palace" in the store listing, where Play allows no profanity. Censored mode shows Poophead, and Liar for BS, so a screen passes all of a game's words through `Wording`.
- A game's words are plain English in its module. Translating them would mean sending keys.
- Not yet: bots, and games not played with pieces in piles, such as party games.

## Don't

- Give a platform, table or game module an Android dependency.
- Put one game's rule in a shared module. A game first says what it needs with what exists (a pile, a fact, a notice, a word). A shared type gains a field or a case only where that cannot say it, and it is named for what it is, never for the game.
- Have package `table` import anything from package `cards`.
- Trust what another device sends with this phone's screen: its text goes through `shown()`, the guide to the game included.
- Add libraries (DI, navigation, Hilt) before a feature needs them.

## Commands

```bash
./gradlew testDebugUnitTest          # all JVM tests, screen tests too; one class: :app:testDebugUnitTest --tests '*LobbyScreenTest'
./gradlew assembleDebug lintDebug
NIGHTS=500 FIRST_NIGHT=1000 nice -n 19 ./gradlew --no-daemon :tools:nights:testDebugUnitTest  # more random nights; change FIRST_NIGHT for new ones
scripts/emulator-lock.sh ./gradlew connectedDebugAndroidTest  # on the emulator; pictures too: -Pandroid.testInstrumentationRunnerArguments.shots=true
scripts/emulator-lock.sh scripts/run.sh  # install and open the app (VARIANT=Release for the minified build)
scripts/screenshot.sh [name]         # → screenshots/<name>.png
scripts/pr-media.sh <file> <caption>...  # upload shots, print the PR's media table
./gradlew -q :tools:guest:run --args="<host> <port> <name> [pause ms]"  # a player from the Mac
./gradlew -q :tools:host:run --args="<name> [players] [port] [seed] [game]"  # a host on the Mac: emulator types 10.0.2.2, browser opens http://localhost:29452 or the invite it prints
<python with playwright> scripts/browser-night.py  # two browsers play; first :tools:host:installDist
# The app and players on the Mac play a real night. First assembleDebug assembleDebugAndroidTest (or assembleRelease), :tools:guest:installDist :tools:host:installDist
scripts/emulator-lock.sh scripts/hosted-night.sh [debug|release] [scenario...]  # night shithead hearts dominoes train uno phase10 flip7 (debug), smoke (release), silent away visit link invited; browser needs PYTHON=<python with playwright>
```

## Layout

Dependencies point one way, `games/* → table ← platform ← transport/*`, then `device` implements their ports on Android and `app` wires it all together.

```text
table/               # what rules are written in: Game, Match, Move, pieces, views, Offer; package cards is for card games alone (Card is with the other pieces)
games/<game>/        # one game's rules; games/catalog lists them all
platform/            # sessions: Room (host), Guest, the messages between them, what a device remembers, and the ports
transport/socket/    # a line over a WebSocket, for both below
transport/lan/       # the local network, and the browser's page (in resources)
transport/internet/  # friends elsewhere: the router, the invite, the encryption
device/              # the ports on Android; sounds/ holds its recordings (CC0, from Kenney's packs and FSD50K; the two chimes are synthesized)
app/                 # MainActivity, GameNightModel (which screen shows) and ui/ (tools/pigs.html, blocks.html, court.html and resistance.html draw its pigs, blocks and the cards of Coup and The Resistance)
app/src/sharedTest/  # screen tests, run on the JVM and on the emulator; androidTest/ has what needs a device
tools/               # for development only: guest, host, nights (whole nights at random, with everything going wrong), and music (the scores of what the app plays)
build-logic/         # the Gradle setup modules share
```

## Recipes

- **A new game:** follow the `new-game` skill, from the rules to the PR. In code it is a folder under `games/` with the one-line build file, a line in `Catalog`, a picture in `pictures.svg` beside it, and its place in `CatalogTest`. A card game is a `CardGame` whose tests extend `CardGameContract`, or with a deck of its own a `DeckGame` and `DeckGameContract`; any other is a `Game` that makes its own views and extends `GameContract`. Rule tests deal known cards, bottom first: `cards("7H KS")`.
- **A new medium,** as dominoes were: a `Piece` and its `PieceKind`, its look in the app (`PieceLook`) and on the page (`pieces.js`), its sounds (`Cue`, `DeviceCues`, the page), then its games. Raise `TABLE_WIRE`. A square of a board is a pile of its own, at a `PilePlace.Cell`.
- **A new kind of move:** a case of `Move`. `Offer` and the contract then fail to compile until they know of it, and `PageWordsTest` fails until `offer.js` names it; nothing tells you of `table.js` and `SensibleMove`. Raise `TABLE_WIRE`.
- **A new transport:** a `Neighborhood`, which fails only with an `IOException`, and whose tests extend `NeighborhoodContract`.

## How we work

- Claude owns this app's design and upkeep; the user reviews, merges and plays it. Push back on a request that would hurt the design, and propose what keeps the app easy to maintain.
- The user merges every PR, except one that only refreshes shared files.
- A screen test must be right both on the JVM and on a device. On the JVM it runs on the main thread, so it waits with `await` or `waitUntil`, never by blocking, and presses back with `compose.back()`.
- One emulator cannot play against itself. Run `scripts/hosted-night.sh` after a change to a transport, `device`, the room or the screens between phones; `PhonesNearby` tests those screens with two models on one device. Real phones are the user's to test.
