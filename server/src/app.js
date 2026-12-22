import { createServer } from "node:http";
import { WebSocketServer } from "ws";
import {
  authenticate, createRecoveryCode, hashPassword, issueSession, normalizeRecoveryCode, RateLimiter, revokeSession,
  verifyPassword,
} from "./auth.js";
import { MatchService } from "./matches.js";
import { PROVISIONAL_DEVIATION } from "./rating.js";
import { DAILY_BONUS, Store, StoreError } from "./store.js";

const MAX_BODY_BYTES = 4096;
const HEARTBEAT_MS = 15_000;

class HttpError extends Error {
  constructor(status, code, message) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

export function createApp({
  databasePath = ":memory:",
  reconnectGraceMs,
  trustProxy = false,
  registrationsPerHour = 20,
} = {}) {
  const store = new Store(databasePath);
  const refunded = store.refundInterruptedMatches();
  if (refunded) console.log(`Refunded ${refunded} interrupted match(es)`);
  const matches = new MatchService(store, { reconnectGraceMs });
  const registrations = new RateLimiter(registrationsPerHour, 60 * 60 * 1000);
  const logins = new RateLimiter(20, 15 * 60 * 1000);

  // Behind a host's load balancer the last forwarded address is the one it added.
  const addressOf = (request) =>
    (trustProxy && request.headers["x-forwarded-for"]?.split(",").at(-1).trim()) || request.socket.remoteAddress;

  const profile = (user) => ({
    username: user.username,
    balance: user.balance,
    wins: user.wins,
    losses: user.losses,
    draws: user.draws,
    country: user.country,
    rating: Math.round(user.rating),
    provisional: user.rating_deviation > PROVISIONAL_DEVIATION,
    dailyBonus: DAILY_BONUS,
    dailyBonusInMs: store.dailyBonusWait(user.id),
    activeMatch: matches.activeMatch(user.id),
  });

  const requireUser = (request) => {
    const user = authenticate(store, request);
    if (!user) throw new HttpError(401, "unauthorized", "Please sign in again");
    return user;
  };

  const limit = (limiter, key) => {
    if (!limiter.allow(key)) throw new HttpError(429, "rate_limited", "Too many attempts. Please try again later");
  };

  const checkPassword = (password) => {
    if (typeof password !== "string" || password.length < 8 || password.length > 128) {
      throw new HttpError(400, "invalid_password", "Use a password of at least 8 characters");
    }
  };

  const checkCountry = (country) => {
    if (country !== null && !(typeof country === "string" && /^[A-Z]{2}$/.test(country))) {
      throw new HttpError(400, "invalid_country", "Choose a country from the list");
    }
  };

  /** Asks for the password again before a change that could lock the owner out. */
  const confirmPassword = async (request, user, password) => {
    limit(logins, `${addressOf(request)}|${user.username.toLowerCase()}`);
    if (typeof password !== "string" || !(await verifyPassword(password, user.password_hash))) {
      throw new HttpError(403, "invalid_credentials", "Incorrect password");
    }
  };

  const newRecoveryCode = async () => {
    const code = createRecoveryCode();
    return { code, hash: await hashPassword(normalizeRecoveryCode(code)) };
  };

  const routes = {
    "GET /": () => ({ service: "Chess King", status: "ready" }),
    "GET /health": () => ({ status: "ready" }),

    "POST /v1/register": async (request) => {
      const { username, password, country = null } = await readJson(request);
      if (typeof username !== "string" || !/^[A-Za-z0-9_]{3,20}$/.test(username)) {
        throw new HttpError(400, "invalid_username", "Use 3–20 letters, numbers or underscores");
      }
      checkPassword(password);
      checkCountry(country);
      limit(registrations, addressOf(request));
      const recovery = await newRecoveryCode();
      const user = store.createUser(username, await hashPassword(password), { country, recoveryHash: recovery.hash });
      return { token: issueSession(store, user.id), user: profile(user), recoveryCode: recovery.code };
    },

    "POST /v1/login": async (request) => {
      const { username, password } = await readJson(request);
      if (typeof username !== "string" || typeof password !== "string" || password.length > 128) {
        throw new HttpError(400, "invalid_request", "Enter your username and password");
      }
      limit(logins, `${addressOf(request)}|${username.toLowerCase()}`);
      const user = store.findUserByName(username);
      if (!(await verifyPassword(password, user?.password_hash))) {
        throw new HttpError(401, "invalid_credentials", "Incorrect username or password");
      }
      return { token: issueSession(store, user.id), user: profile(user) };
    },

    // A used code is replaced, so each one works once.
    "POST /v1/recover": async (request) => {
      const { username, recoveryCode, password } = await readJson(request);
      if (typeof username !== "string" || typeof recoveryCode !== "string" || recoveryCode.length > 64) {
        throw new HttpError(400, "invalid_request", "Enter your username and recovery code");
      }
      checkPassword(password);
      limit(logins, `${addressOf(request)}|${username.toLowerCase()}`);
      const user = store.findUserByName(username);
      if (!(await verifyPassword(normalizeRecoveryCode(recoveryCode), user?.recovery_hash))) {
        throw new HttpError(401, "invalid_credentials", "Incorrect username or recovery code");
      }
      const recovery = await newRecoveryCode();
      store.resetPassword(user.id, await hashPassword(password), recovery.hash);
      matches.kick(user.id);
      return { token: issueSession(store, user.id), user: profile(user), recoveryCode: recovery.code };
    },

    "POST /v1/recovery-code": async (request) => {
      const user = requireUser(request);
      await confirmPassword(request, user, (await readJson(request)).password);
      const recovery = await newRecoveryCode();
      store.setRecoveryHash(user.id, recovery.hash);
      return { recoveryCode: recovery.code };
    },

    "POST /v1/country": async (request) => {
      const { id } = requireUser(request);
      const { country = null } = await readJson(request);
      checkCountry(country);
      store.setCountry(id, country);
      return profile(store.getUser(id));
    },

    "POST /v1/daily-bonus": (request) => {
      const { id } = requireUser(request);
      store.claimDailyBonus(id);
      return profile(store.getUser(id));
    },

    "POST /v1/logout": (request) => {
      revokeSession(store, request);
      return {};
    },

    "GET /v1/me": (request) => profile(requireUser(request)),

    "GET /v1/history": (request) => ({ matches: store.history(requireUser(request).id) }),

    "GET /v1/leaderboard": (request) => {
      const { id } = requireUser(request);
      const by = new URL(request.url, "http://localhost").searchParams.get("by") === "tokens" ? "tokens" : "rating";
      return {
        players: store.leaderboard(by).map(({ id: playerId, ...player }) => ({ ...player, isYou: playerId === id })),
      };
    },

    "POST /v1/delete-account": async (request) => {
      const user = requireUser(request);
      await confirmPassword(request, user, (await readJson(request)).password);
      if (matches.activeMatch(user.id)) {
        throw new HttpError(409, "match_active", "Finish your current match first");
      }
      matches.kick(user.id);
      store.deleteUser(user.id);
      return {};
    },
  };

  const httpServer = createServer(async (request, response) => {
    const reply = (status, body) => {
      response.writeHead(status, { "content-type": "application/json", "cache-control": "no-store" });
      response.end(JSON.stringify(body));
    };
    try {
      const route = routes[`${request.method} ${request.url.split("?")[0]}`];
      if (!route) throw new HttpError(404, "not_found", "Not found");
      reply(200, await route(request));
    } catch (error) {
      if (error instanceof HttpError) reply(error.status, { code: error.code, message: error.message });
      else if (error instanceof StoreError) reply(409, { code: error.code, message: error.message });
      else {
        console.error(error);
        reply(500, { code: "server_error", message: "Something went wrong. Please try again" });
      }
    }
  });

  const wss = new WebSocketServer({ noServer: true, maxPayload: MAX_BODY_BYTES });
  httpServer.on("upgrade", (request, socket, head) => {
    const user = request.url.split("?")[0] === "/v1/play" ? authenticate(store, request) : null;
    if (!user) {
      socket.end("HTTP/1.1 401 Unauthorized\r\nConnection: close\r\n\r\n");
      return;
    }
    wss.handleUpgrade(request, socket, head, (ws) => {
      const player = { id: user.id, username: user.username };
      const messages = new RateLimiter(50, 5000);
      ws.isAlive = true;
      ws.on("pong", () => { ws.isAlive = true; });
      ws.on("error", () => ws.terminate());
      ws.on("close", () => matches.disconnect(player, ws));
      ws.on("message", (raw) => {
        if (ws.readyState !== ws.OPEN) return;
        if (!messages.allow("messages")) return ws.close(1008, "Too many messages");
        let message;
        try {
          message = JSON.parse(raw.toString());
        } catch {
          return ws.close(1007, "Invalid JSON");
        }
        if (typeof message !== "object" || message === null) return ws.close(1007, "Invalid message");
        try {
          matches.handle(player, message);
        } catch (error) {
          console.error(error);
          ws.close(1011, "Server error");
        }
      });
      matches.connect(player, ws);
    });
  });

  const heartbeat = setInterval(() => {
    for (const ws of wss.clients) {
      if (!ws.isAlive) {
        ws.terminate();
        continue;
      }
      ws.isAlive = false;
      ws.ping();
    }
  }, HEARTBEAT_MS);

  return {
    store,
    matches,
    httpServer,
    async close() {
      clearInterval(heartbeat);
      matches.shutdown();
      const closed = new Promise((resolve) => httpServer.close(resolve));
      setTimeout(() => wss.clients.forEach((ws) => ws.terminate()), 1000).unref();
      httpServer.closeIdleConnections();
      await closed;
      store.close();
    },
  };
}

async function readJson(request) {
  let size = 0;
  const chunks = [];
  for await (const chunk of request) {
    size += chunk.length;
    if (size > MAX_BODY_BYTES) throw new HttpError(413, "too_large", "Request is too large");
    chunks.push(chunk);
  }
  try {
    const body = JSON.parse(Buffer.concat(chunks).toString());
    if (typeof body === "object" && body !== null) return body;
  } catch {
    // Reported below.
  }
  throw new HttpError(400, "invalid_json", "Invalid request");
}
