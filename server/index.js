import { createServer } from "node:http";
import { randomUUID } from "node:crypto";
import { Chess } from "chess.js";
import { WebSocket, WebSocketServer } from "ws";

const port = Number(process.env.PORT || 8080);
const VIEW_CHANGE_TIMEOUT_MS = 15000;
const queues = new Map();
const games = new Map();

const httpServer = createServer((request, response) => {
  response.writeHead(200, { "content-type": "application/json" });
  response.end(JSON.stringify({ service: "Chess King", status: "ready" }));
});
const wss = new WebSocketServer({ server: httpServer });

function send(client, message) {
  if (client?.ws.readyState === WebSocket.OPEN) {
    client.ws.send(JSON.stringify(message));
  }
}

function finish(game, winner, reason) {
  if (game.finished) return;
  game.finished = true;
  clearPendingViewChange(game);
  const message = { type: "finished", winner, reason };
  send(game.white, message);
  send(game.black, message);
  games.delete(game.id);
  game.white.gameId = null;
  game.black.gameId = null;
}

function updateActiveClock(game) {
  const now = Date.now();
  const elapsed = now - game.lastMoveAt;
  if (game.chess.turn() === "w") game.whiteTimeMs -= elapsed;
  else game.blackTimeMs -= elapsed;
  game.lastMoveAt = now;
}

function pair(client, timeMs, incrementMs) {
  const key = `${timeMs}:${incrementMs}`;
  const waiting = queues.get(key);
  if (waiting === client) {
    send(client, { type: "waiting" });
    return;
  }
  if (!waiting || waiting.ws.readyState !== WebSocket.OPEN) {
    queues.set(key, client);
    client.queueKey = key;
    send(client, { type: "waiting" });
    return;
  }

  queues.delete(key);
  waiting.queueKey = null;
  const waitingIsWhite = Math.random() >= 0.5;
  const game = {
    id: randomUUID(),
    chess: new Chess(),
    white: waitingIsWhite ? waiting : client,
    black: waitingIsWhite ? client : waiting,
    whiteTimeMs: timeMs,
    blackTimeMs: timeMs,
    incrementMs,
    halfmoveClock: 0,
    positionCounts: new Map(),
    lastMoveAt: Date.now(),
    finished: false,
  };
  game.white.gameId = game.id;
  game.black.gameId = game.id;
  games.set(game.id, game);
  game.positionCounts.set(game.chess.fen().split(" ").slice(0, 4).join(" "), 1);

  send(game.white, {
    type: "matched",
    gameId: game.id,
    color: "white",
    whiteTimeMs: game.whiteTimeMs,
    blackTimeMs: game.blackTimeMs,
    incrementMs: game.incrementMs,
  });
  send(game.black, {
    type: "matched",
    gameId: game.id,
    color: "black",
    whiteTimeMs: game.whiteTimeMs,
    blackTimeMs: game.blackTimeMs,
    incrementMs: game.incrementMs,
  });
}

function handleMove(client, payload) {
  const game = games.get(payload.gameId);
  if (!game || game.finished || client.gameId !== game.id) return;
  const movingClient = game.chess.turn() === "w" ? game.white : game.black;
  if (client !== movingClient) {
    send(client, { type: "error", message: "It is not your turn" });
    return;
  }

  updateActiveClock(game);
  if (game.whiteTimeMs <= 0 || game.blackTimeMs <= 0) {
    finish(game, game.whiteTimeMs <= 0 ? "black" : "white", "timeout");
    return;
  }

  const notation = String(payload.move || "");
  let result;
  try {
    result = game.chess.move({
      from: notation.slice(0, 2),
      to: notation.slice(2, 4),
      promotion: notation.slice(4, 5) || "q",
    });
  } catch {
    result = null;
  }
  if (!result) {
    send(client, { type: "error", message: "Illegal move" });
    return;
  }

  if (result.color === "w") game.whiteTimeMs += game.incrementMs;
  else game.blackTimeMs += game.incrementMs;
  game.halfmoveClock = result.piece === "p" || result.captured ? 0 : game.halfmoveClock + 1;
  const positionKey = game.chess.fen().split(" ").slice(0, 4).join(" ");
  const repeats = (game.positionCounts.get(positionKey) || 0) + 1;
  game.positionCounts.set(positionKey, repeats);

  const opponent = client === game.white ? game.black : game.white;
  send(client, {
    type: "accepted",
    whiteTimeMs: Math.max(0, game.whiteTimeMs),
    blackTimeMs: Math.max(0, game.blackTimeMs),
  });
  send(opponent, {
    type: "move",
    move: notation,
    whiteTimeMs: Math.max(0, game.whiteTimeMs),
    blackTimeMs: Math.max(0, game.blackTimeMs),
  });

  if (game.chess.isCheckmate()) {
    finish(game, result.color === "w" ? "white" : "black", "checkmate");
  } else if (game.chess.isStalemate()) {
    finish(game, null, "stalemate");
  } else if (repeats >= 5) {
    finish(game, null, "fivefold repetition");
  } else if (game.chess.isInsufficientMaterial()) {
    finish(game, null, "insufficient material");
  } else if (game.halfmoveClock >= 150) {
    finish(game, null, "seventy-five-move rule");
  }
}

function clearPendingViewChange(game) {
  if (!game || !game.pendingViewChange) return;
  delete game.pendingViewChange;
}

function expirePendingViewChange(game, reason = "expired") {
  if (!game || !game.pendingViewChange) return;
  const { mode } = game.pendingViewChange;
  clearPendingViewChange(game);
  const message = reason === "expired"
    ? { type: "view_change_expired", mode }
    : { type: "view_change_declined", mode };
  send(game.white, message);
  send(game.black, message);
}

function approvePendingViewChange(game) {
  if (!game || !game.pendingViewChange) return;
  const { mode } = game.pendingViewChange;
  game.viewMode = mode;
  clearPendingViewChange(game);
  send(game.white, { type: "view_mode_changed", mode });
  send(game.black, { type: "view_mode_changed", mode });
}

function requestViewChange(client, payload) {
  const game = games.get(payload.gameId);
  if (!game || game.finished || client.gameId !== game.id) return;

  const requester = client === game.white ? "white" : "black";
  const mode = String(payload.mode || "2d");
  if (!['2d', '3d'].includes(mode)) {
    send(client, { type: "error", message: "Unsupported view mode" });
    return;
  }
  if (game.pendingViewChange) {
    send(client, { type: "error", message: "Another view change is already pending" });
    return;
  }

  game.pendingViewChange = { requester, mode, expiresAtMs: Date.now() + VIEW_CHANGE_TIMEOUT_MS };
  const target = requester === "white" ? game.black : game.white;
  send(target, {
    type: "view_change_request",
    requestedBy: requester,
    mode,
    expiresAtMs: game.pendingViewChange.expiresAtMs,
  });

  setTimeout(() => {
    if (game.pendingViewChange && game.pendingViewChange.requester === requester) {
      expirePendingViewChange(game, "expired");
    }
  }, VIEW_CHANGE_TIMEOUT_MS);
}

function respondToViewChange(client, payload) {
  const game = games.get(payload.gameId);
  if (!game || game.finished || client.gameId !== game.id) return;
  if (!game.pendingViewChange) {
    send(client, { type: "error", message: "No pending view change request" });
    return;
  }

  const responder = client === game.white ? "white" : "black";
  if (responder === game.pendingViewChange.requester) {
    send(client, { type: "error", message: "You cannot respond to your own request" });
    return;
  }

  const accepted = payload.accepted === true;
  if (accepted) {
    approvePendingViewChange(game);
  } else {
    expirePendingViewChange(game, "declined");
  }
}

wss.on("connection", (ws) => {
  const client = { ws, playerId: null, gameId: null, queueKey: null };

  ws.on("message", (raw) => {
    let payload;
    try {
      payload = JSON.parse(raw.toString());
    } catch {
      send(client, { type: "error", message: "Invalid JSON" });
      return;
    }

    if (payload.type === "join") {
      if (client.gameId) {
        send(client, { type: "error", message: "Already playing a match" });
        return;
      }
      if (client.queueKey) {
        send(client, { type: "waiting" });
        return;
      }
      client.playerId = String(payload.playerId || randomUUID());
      const timeMs = Math.max(60_000, Math.min(Number(payload.timeMs) || 600_000, 3_600_000));
      const incrementMs = Math.max(0, Math.min(Number(payload.incrementMs) || 0, 60_000));
      pair(client, timeMs, incrementMs);
    } else if (payload.type === "move") {
      handleMove(client, payload);
    } else if (payload.type === "resign") {
      const game = games.get(payload.gameId);
      if (game && client.gameId === game.id) {
        finish(game, client === game.white ? "black" : "white", "resignation");
      }
    } else if (payload.type === "claim_draw") {
      const game = games.get(payload.gameId);
      if (!game || client.gameId !== game.id) return;
      if (game.chess.isThreefoldRepetition()) finish(game, null, "threefold repetition");
      else if (game.chess.isDrawByFiftyMoves()) finish(game, null, "fifty-move rule");
      else send(client, { type: "error", message: "This draw cannot be claimed" });
    } else if (payload.type === "view_change_request") {
      requestViewChange(client, payload);
    } else if (payload.type === "view_change_response") {
      respondToViewChange(client, payload);
    }
  });

  ws.on("close", () => {
    if (client.queueKey && queues.get(client.queueKey) === client) {
      queues.delete(client.queueKey);
    }
    const game = client.gameId ? games.get(client.gameId) : null;
    if (game && !game.finished) {
      if (game.pendingViewChange) {
        expirePendingViewChange(game, "expired");
      }
      finish(game, client === game.white ? "black" : "white", "disconnect");
    }
  });
});

setInterval(() => {
  for (const game of games.values()) {
    const elapsed = Date.now() - game.lastMoveAt;
    const remaining = game.chess.turn() === "w"
      ? game.whiteTimeMs - elapsed
      : game.blackTimeMs - elapsed;
    if (remaining <= 0) {
      finish(game, game.chess.turn() === "w" ? "black" : "white", "timeout");
    }
  }
}, 500);

httpServer.listen(port, () => {
  console.log(`Chess King server listening on :${port}`);
});
