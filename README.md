# Chess King

A premium native Android chess app built with Kotlin and Jetpack Compose.

## Included

- Complete legal move validation: check, checkmate, stalemate, castling, en passant, and promotion
- Automatic fifty-move, threefold-repetition, and insufficient-material draws
- Ten computer levels using iterative-deepening alpha-beta search
- 1, 2, 5, 10, 15, 30, and 60 minute clocks, plus unlimited play
- Local two-player mode
- Online matchmaking with authoritative server-side move validation and clocks
- Ten free board skins
- Dark premium interface designed for phones

## Open the Android app

1. Install Android Studio with JDK 17 and Android SDK 35.
2. Open this repository.
3. Let Android Studio sync the Gradle project.
4. Run the `app` configuration on an Android 8.0+ device or emulator.

To preconfigure online play, add this to `~/.gradle/gradle.properties`:

```properties
CHESS_KING_SERVER_URL=wss://your-chess-server.example.com
```

Players can also enter the server URL on the Online screen.

## Run the multiplayer server

The server requires Node.js 20+:

```bash
cd server
npm install
npm start
```

Deploy `server/` to a Node host such as Render, Railway, Fly.io, or Cloud Run. The host must support WebSockets. Use `ws://10.0.2.2:8080` from an Android emulator when running the server on your development machine.

The service keeps active matches in memory. For a large production deployment, replace the in-memory queues with Redis and add persistent user accounts, ratings, moderation, and horizontal-session routing.
