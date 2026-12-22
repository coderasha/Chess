import { fileURLToPath } from "node:url";
import { createApp } from "./src/app.js";

const port = Number(process.env.PORT || 8080);
const app = createApp({
  databasePath: process.env.DATABASE_PATH || fileURLToPath(new URL("./data/chess-king.db", import.meta.url)),
  trustProxy: process.env.TRUST_PROXY === "true",
});

app.httpServer.listen(port, () => console.log(`Chess King server listening on :${port}`));

let stopping = false;
for (const signal of ["SIGINT", "SIGTERM"]) {
  process.on(signal, async () => {
    if (stopping) return;
    stopping = true;
    await app.close();
    process.exit(0);
  });
}
