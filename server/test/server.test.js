import assert from "node:assert/strict";
import { mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { afterEach, beforeEach, test } from "node:test";
import { WebSocket } from "ws";
import { createApp } from "../src/app.js";
import { rate } from "../src/rating.js";
import { Store } from "../src/store.js";

let app;
let base;
let sockets;

beforeEach(async () => {
  sockets = [];
  app = createApp({ reconnectGraceMs: 150, registrationsPerHour: 100 });
  await new Promise((resolve) => app.httpServer.listen(0, "127.0.0.1", resolve));
  base = `127.0.0.1:${app.httpServer.address().port}`;
});

afterEach(async () => {
  sockets.forEach((ws) => ws.terminate());
  await app.close();
});

async function api(method, path, { token, body } = {}) {
  const response = await fetch(`http://${base}${path}`, {
    method,
    headers: { ...(token && { authorization: `Bearer ${token}` }) },
    body: body && JSON.stringify(body),
  });
  return { status: response.status, body: await response.json() };
}

async function register(username) {
  const { status, body } = await api("POST", "/v1/register", { body: { username, password: "correct horse" } });
  assert.equal(status, 200);
  return { username, token: body.token, user: body.user };
}

const balanceOf = async (player) => (await api("GET", "/v1/me", player)).body.balance;

/** A connected player whose messages can be awaited by type. */
async function connect(player) {
  const ws = new WebSocket(`ws://${base}/v1/play`, { headers: { authorization: `Bearer ${player.token}` } });
  sockets.push(ws);
  const inbox = [];
  const waiters = [];
  ws.on("message", (raw) => {
    const message = JSON.parse(raw);
    const index = waiters.findIndex((waiter) => waiter.type === message.type);
    if (index >= 0) waiters.splice(index, 1)[0].resolve(message);
    else inbox.push(message);
  });
  await new Promise((resolve, reject) => ws.on("open", resolve).on("error", reject));
  return {
    ws,
    player,
    send: (message) => ws.send(JSON.stringify({ gameId: undefined, ...message })),
    next(type) {
      const index = inbox.findIndex((message) => message.type === type);
      if (index >= 0) return Promise.resolve(inbox.splice(index, 1)[0]);
      return new Promise((resolve, reject) => {
        const timer = setTimeout(() => reject(new Error(`No "${type}" message`)), 3000);
        waiters.push({ type, resolve: (message) => { clearTimeout(timer); resolve(message); } });
      });
    },
  };
}

async function startMatch(stake, names = ["alice", "bob"]) {
  const clients = [];
  for (const name of names) clients.push(await connect(await register(name)));
  clients[0].send({ type: "join", timeMs: 600_000, stake });
  await clients[0].next("waiting");
  clients[1].send({ type: "join", timeMs: 600_000, stake });
  const match = {};
  for (const client of clients) {
    const matched = await client.next("matched");
    match[matched.color] = client;
    match.gameId = matched.gameId;
  }
  return match;
}

async function play(match, moves) {
  let color = "white";
  for (const move of moves) {
    match[color].send({ type: "move", gameId: match.gameId, move });
    await match[color].next("accepted");
    color = color === "white" ? "black" : "white";
  }
}

test("registration awards 1000 tokens and usernames are unique", async () => {
  const alice = await register("Alice");
  assert.equal(alice.user.balance, 1000);
  const again = await api("POST", "/v1/register", { body: { username: "aLICE", password: "another password" } });
  assert.equal(again.status, 409);
});

test("sign in checks the password and does not award tokens again", async () => {
  await register("alice");
  const wrong = await api("POST", "/v1/login", { body: { username: "alice", password: "wrong password" } });
  assert.equal(wrong.status, 401);
  const right = await api("POST", "/v1/login", { body: { username: "ALICE", password: "correct horse" } });
  assert.equal(right.body.user.balance, 1000);
  await api("POST", "/v1/logout", { token: right.body.token });
  assert.equal((await api("GET", "/v1/me", { token: right.body.token })).status, 401);
});

test("checkmate gives the winner both stakes", async () => {
  const match = await startMatch(250);
  assert.equal(await balanceOf(match.white.player), 750);
  assert.equal(await balanceOf(match.black.player), 750);
  await play(match, ["f2f3", "e7e5", "g2g4", "d8h4"]);

  const won = await match.black.next("finished");
  assert.deepEqual([won.winner, won.reason, won.tokenChange, won.balance], ["black", "checkmate", 250, 1250]);
  const lost = await match.white.next("finished");
  assert.deepEqual([lost.tokenChange, lost.balance], [-250, 750]);

  const history = (await api("GET", "/v1/history", match.white.player)).body.matches;
  assert.equal(history[0].result, "loss");
  assert.equal(history[0].tokenChange, -250);
  const board = (await api("GET", "/v1/leaderboard?by=tokens", match.white.player)).body.players;
  assert.equal(board[0].username, match.black.player.username);
  assert.equal(board[1].isYou, true);
});

test("an all-in loss leaves zero tokens; only free matches remain", async () => {
  const match = await startMatch(1000);
  match.white.send({ type: "resign", gameId: match.gameId });
  assert.equal((await match.white.next("finished")).balance, 0);
  assert.equal((await match.black.next("finished")).balance, 2000);
  match.white.send({ type: "join", timeMs: 600_000, stake: 50 });
  assert.equal((await match.white.next("error")).code, "insufficient_tokens");
  match.white.send({ type: "join", timeMs: 600_000, stake: 0 });
  await match.white.next("waiting");
});

test("an agreed draw returns both stakes", async () => {
  const match = await startMatch(100);
  match.white.send({ type: "offer_draw", gameId: match.gameId });
  await match.black.next("draw_offered");
  match.black.send({ type: "respond_draw", gameId: match.gameId, accepted: true });
  assert.equal((await match.white.next("finished")).balance, 1000);
  assert.equal((await match.black.next("finished")).balance, 1000);
});

test("running out of time loses the stake, unless the opponent only has a king", async () => {
  const match = await startMatch(100);
  app.matches.games.get(match.gameId).clocks.white = 0;
  const result = await match.black.next("finished");
  assert.deepEqual([result.reason, result.balance], ["timeout", 1100]);

  const second = await startMatch(100, ["carol", "dave"]);
  const game = app.matches.games.get(second.gameId);
  game.chess.load("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1");
  game.clocks.white = 0;
  const drawn = await second.white.next("finished");
  assert.deepEqual([drawn.reason, drawn.balance], ["timeout draw", 1000]);
});

test("stakes outside the list are refused", async () => {
  const alice = await connect(await register("alice"));
  for (const stake of [-100, 1, 100.5, "100", 5000]) {
    alice.send({ type: "join", timeMs: 600_000, stake });
    assert.equal((await alice.next("error")).code, "invalid_stake");
  }
});

test("players with different stakes are not paired, and nobody meets themselves", async () => {
  const [alice, bob] = [await connect(await register("alice")), await connect(await register("bob"))];
  alice.send({ type: "join", timeMs: 600_000, stake: 50 });
  await alice.next("waiting");
  alice.send({ type: "join", timeMs: 600_000, stake: 50 });
  await alice.next("waiting");
  bob.send({ type: "join", timeMs: 600_000, stake: 100 });
  await bob.next("waiting");
});

test("an illegal move is rejected and the board is resent", async () => {
  const match = await startMatch(50);
  match.white.send({ type: "move", gameId: match.gameId, move: "e2e5" });
  assert.equal((await match.white.next("error")).code, "move_rejected");
  assert.deepEqual((await match.white.next("sync")).moves, []);
});

test("a dropped player can resume within the grace period", async () => {
  const match = await startMatch(100);
  await play(match, ["e2e4", "e7e5"]);
  match.white.ws.terminate();
  await match.black.next("opponent_disconnected");
  const back = await connect(match.white.player);
  back.send({ type: "resume", gameId: match.gameId });
  assert.deepEqual((await back.next("sync")).moves, ["e2e4", "e7e5"]);
  await match.black.next("opponent_reconnected");
  await new Promise((resolve) => setTimeout(resolve, 250));
  assert.equal((await api("GET", "/v1/me", match.white.player)).body.activeMatch.id, match.gameId);
});

test("abandoning a match in progress forfeits the stake, and the result is reported later", async () => {
  const match = await startMatch(100);
  await play(match, ["e2e4", "e7e5"]);
  match.white.ws.terminate();
  assert.equal((await match.black.next("finished")).balance, 1100);
  const back = await connect(match.white.player);
  back.send({ type: "resume", gameId: match.gameId });
  const result = await back.next("finished");
  assert.deepEqual([result.reason, result.tokenChange, result.balance], ["disconnect", -100, 900]);
});

test("a connection lost before play begins refunds both players", async () => {
  const match = await startMatch(100);
  match.black.ws.terminate();
  const result = await match.white.next("finished");
  assert.deepEqual([result.reason, result.balance], ["aborted", 1000]);
  assert.equal(await balanceOf(match.black.player), 1000);
});

test("the socket requires a valid session", async () => {
  await assert.rejects(connect({ token: "x".repeat(43) }));
});

test("deleting an account needs the password and frees the username", async () => {
  const alice = await register("alice");
  const refused = await api("POST", "/v1/delete-account", { ...alice, body: { password: "nope nope" } });
  assert.equal(refused.status, 403);
  const deleted = await api("POST", "/v1/delete-account", { ...alice, body: { password: "correct horse" } });
  assert.equal(deleted.status, 200);
  assert.equal((await api("GET", "/v1/me", alice)).status, 401);
  await register("alice");
});

test("the daily bonus is paid once per UTC day and appears in the ledger", async () => {
  const alice = await register("alice");
  const claimed = await api("POST", "/v1/daily-bonus", alice);
  assert.equal(claimed.body.balance, 1100);
  assert.ok(claimed.body.dailyBonusInMs > 0);
  assert.equal((await api("POST", "/v1/daily-bonus", alice)).status, 409);
  const { id } = app.store.findUserByName("alice");
  app.store.claimDailyBonus(id, Date.now() + 24 * 60 * 60 * 1000);
  assert.equal(await balanceOf(alice), 1200);
});

test("Glicko matches the worked example in Glickman's paper", () => {
  // The paper rates three games as one period; updating game by game lands within a point or two.
  let player = { rating: 1500, deviation: 200 };
  for (const [rating, deviation, score] of [[1400, 30, 1], [1550, 100, 0], [1700, 300, 0]]) {
    player = rate(player, { rating, deviation }, score);
  }
  assert.ok(Math.abs(player.rating - 1464) < 3, `rating ${player.rating}`);
  assert.ok(Math.abs(player.deviation - 151.4) < 3, `deviation ${player.deviation}`);
});

test("results move both ratings; a cancelled match does not", async () => {
  const match = await startMatch(0);
  match.white.send({ type: "resign", gameId: match.gameId });
  const [lost, won] = [await match.white.next("finished"), await match.black.next("finished")];
  assert.ok(won.ratingChange > 0 && lost.ratingChange === -won.ratingChange);
  assert.equal(won.rating, 1000 + won.ratingChange);

  const second = await startMatch(0, ["carol", "dave"]);
  second.white.ws.terminate();
  assert.equal((await second.black.next("finished")).ratingChange, 0);
});

const setRating = (name, rating) =>
  app.store.db.prepare("UPDATE users SET rating = ? WHERE username_key = ?").run(rating, name);

test("staked players are only paired within 400 points; free players eventually meet anyone", async () => {
  const clients = [];
  for (const [name, rating] of [["alice", 800], ["bob", 1500], ["carol", 1150]]) {
    const player = await register(name);
    setRating(name, rating);
    clients.push(await connect(player));
  }
  const [alice, bob, carol] = clients;
  const waitLong = () => app.matches.waiting.forEach((search) => { search.since -= 60_000; });
  for (const client of [alice, bob]) {
    client.send({ type: "join", timeMs: 600_000, stake: 50 });
    await client.next("waiting");
  }
  waitLong();
  await new Promise((resolve) => setTimeout(resolve, 1200));
  assert.equal(app.matches.waiting.size, 2);
  carol.send({ type: "join", timeMs: 600_000, stake: 50 });
  await carol.next("matched");
  assert.equal(app.matches.waiting.size, 1);
});

test("free matches have no rating limit after a wait", async () => {
  const [alice, bob] = [await connect(await register("alice")), await connect(await register("bob"))];
  setRating("bob", 2400);
  for (const client of [alice, bob]) {
    client.send({ type: "join", timeMs: 600_000, stake: 0 });
    await client.next("waiting");
  }
  app.matches.waiting.forEach((search) => { search.since -= 60_000; });
  assert.equal((await alice.next("matched")).opponentRating, 2400);
});

test("two players cannot keep passing tokens to each other", async () => {
  const match = await startMatch(50);
  const pair = [match.white, match.black];
  let { gameId } = match;
  for (let played = 1; ; played++) {
    pair[0].send({ type: "resign", gameId });
    for (const client of pair) await client.next("finished");
    if (played === 3) break;
    for (const client of pair) setRating(client.player.username, 1000);
    for (const client of pair) client.send({ type: "join", timeMs: 600_000, stake: 50 });
    ({ gameId } = await pair[0].next("matched"));
    await pair[1].next("matched");
  }
  for (const client of pair) setRating(client.player.username, 1000);
  for (const client of pair) client.send({ type: "join", timeMs: 600_000, stake: 50 });
  await new Promise((resolve) => setTimeout(resolve, 1200));
  assert.equal(app.matches.waiting.size, 2);
});

test("a recovery code resets the password once and signs out other devices", async () => {
  const { body } = await api("POST", "/v1/register", { body: { username: "alice", password: "correct horse", country: "IN" } });
  assert.equal(body.user.country, "IN");
  const recover = (recoveryCode) =>
    api("POST", "/v1/recover", { body: { username: "alice", recoveryCode, password: "battery staple" } });
  assert.equal((await recover("AAAA-AAAA-AAAA-AAAA")).status, 401);
  const typed = body.recoveryCode.toLowerCase().replaceAll("-", " ");
  const recovered = await recover(typed);
  assert.equal(recovered.status, 200);
  assert.equal((await api("GET", "/v1/me", { token: body.token })).status, 401);
  assert.equal((await api("POST", "/v1/login", { body: { username: "alice", password: "battery staple" } })).status, 200);
  assert.equal((await recover(typed)).status, 401);
  assert.equal((await recover(recovered.body.recoveryCode)).status, 200);
});

test("stakes survive a crash: live matches are refunded on restart, once", () => {
  const directory = mkdtempSync(join(tmpdir(), "chess-king-"));
  try {
    const path = join(directory, "test.db");
    let store = new Store(path);
    const a = store.createUser("alice", "x");
    const b = store.createUser("bob", "x");
    const id = store.startMatch({ whiteId: a.id, blackId: b.id, stake: 500, timeMs: 1, incrementMs: 0 });
    store.close();

    store = new Store(path);
    assert.equal(store.getUser(a.id).balance, 500);
    assert.equal(store.refundInterruptedMatches(), 1);
    assert.equal(store.refundInterruptedMatches(), 0);
    assert.equal(store.settleMatch(id, { winner: "white", reason: "checkmate" }), false);
    assert.equal(store.getUser(a.id).balance, 1000);
    const { total } = store.db.prepare("SELECT sum(amount) AS total FROM ledger").get();
    assert.equal(total, 2000);
    store.close();
  } finally {
    rmSync(directory, { recursive: true });
  }
});
