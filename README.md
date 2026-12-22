# Chess King

A premium native Android chess app built with Kotlin and Jetpack Compose.

## Included

- Player accounts, each starting with 1,000 tokens
- Online matches for a stake of 50 to 1,000 tokens, or free; the winner takes both stakes and a draw returns them
- 100 free tokens a day, so nobody is locked out after losing
- Glicko ratings, with opponents matched by rating and the search widening while a player waits
- Country flags, rating and token leaderboards, move-by-move review of finished games
- Account recovery with a one-time code, so no email service is needed
- 50 checkmate puzzles, ordered from easiest to hardest, that work offline and accept every correct solution. They come from the [Lichess puzzle database](https://database.lichess.org/#puzzles) (CC0) and are ordered by their rating there
- Unfinished offline games are saved and can be continued; sounds and vibration can be turned off
- Match history, and rejoining a match after losing the connection
- Complete legal move validation: check, checkmate, stalemate, castling, en passant, and promotion
- Automatic and claimable draws, plus draw offers online
- Ten computer levels using iterative-deepening alpha-beta search
- Clocks from 1 minute to 1 hour, plus unlimited play
- Local two-player mode, ten board themes, and 2D and 3D boards

## Run it locally

The server needs Node.js 22.13 or newer:

```bash
cd server
npm install
npm start      # listens on :8080
npm test       # runs the server tests
```

Open the repository in Android Studio (JDK 17, Android SDK 35) and run the `app` configuration. Debug builds connect to `http://10.0.2.2:8080`, which is your computer as seen from the Android emulator. For a phone connected by USB, run `adb reverse tcp:8080 tcp:8080` and set the server URL below to `http://127.0.0.1:8080`.

## Release it

1. Deploy `server/` with its `Dockerfile` to a host that supports WebSockets, HTTPS, and a persistent disk. **Mount the disk at `/data`**: it holds every account and balance. Back it up.
2. Run exactly one instance. Live matches are held in memory and SQLite has one writer; more instances would need Redis and Postgres.
3. Point the app at it in `~/.gradle/gradle.properties`, then build a signed release:

```properties
CHESS_KING_SERVER_URL=https://your-chess-server.example.com
```

| Server variable | Default | Purpose |
| --- | --- | --- |
| `PORT` | `8080` | Port to listen on |
| `DATABASE_PATH` | `server/data/chess-king.db` (`/data/chess-king.db` in Docker) | SQLite file |
| `TRUST_PROXY` | `false` | Set to `true` behind a host's load balancer, so rate limits use the player's address |

## How tokens work

The server alone decides results and moves tokens; the app only sends moves. When two players are paired, both stakes are taken in one database transaction. When the match ends, it is settled in another, exactly once. Every change has a row in the `ledger` table, so a balance always equals the sum of its rows.

- A player who disconnects has 60 seconds to return, with their clock running, before forfeiting.
- If someone drops out before both players have moved, the match is cancelled and stakes are returned.
- If the server stops or crashes, live matches are cancelled and stakes are returned.

- Two players can meet for tokens three times in 24 hours. After that they are only paired for free matches, which stops one person feeding tokens to a second account.
- The daily bonus can be collected once per UTC day.

The amounts, limits and stakes are set in `server/src/store.js`; the app's copies of the starting amount and stakes are in `ApiClient.kt`.

## How ratings work

Ratings use Glicko-1 (`server/src/rating.js`) and start at 1000. Every finished online match counts, including free ones. A rating is provisional, shown as `1000?`, until its deviation falls to 110, and provisional players are left off the rating leaderboard. The search starts within 100 points and widens by 20 a second, up to 400 for staked matches and without limit for free ones.
