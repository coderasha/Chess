import { Chess } from "chess.js";
import { WebSocket } from "ws";
import { STAKES, StoreError } from "./store.js";

const VIEW_CHANGE_TIMEOUT_MS = 15_000;
// The rating gap allowed between opponents grows while a player waits.
const RATING_RANGE = 100;
const RATING_RANGE_PER_SECOND = 20;
// Nobody should lose tokens to someone far out of their league. Free matches have no limit.
const STAKED_RATING_LIMIT = 400;
const opposite = (color) => (color === "white" ? "black" : "white");
const clamp = (value, min, max) => Math.max(min, Math.min(Math.trunc(value), max));

/**
 * Matchmaking and live games. Players are keyed by account, not by socket, so a
 * dropped connection can be resumed. All results and token movements are
 * decided here; clients only ever send intentions.
 */
export class MatchService {
  constructor(store, { reconnectGraceMs = 60_000 } = {}) {
    this.store = store;
    this.reconnectGraceMs = reconnectGraceMs;
    this.connections = new Map(); // userId -> ws
    this.waiting = new Map(); // userId -> search, in order of arrival
    this.games = new Map(); // gameId -> game
    this.gameByUser = new Map(); // userId -> game
    this.ticker = setInterval(() => this.#checkClocks(), 250);
    this.matchmaker = setInterval(() => this.#pairWaiting(), 1000);
  }

  // Connections --------------------------------------------------------------

  connect(user, ws) {
    const previous = this.connections.get(user.id);
    this.connections.set(user.id, ws);
    if (previous) {
      this.#leaveQueue(user.id);
      previous.close(4001, "Signed in from another device");
    }
    const game = this.gameByUser.get(user.id);
    if (game) {
      const color = this.#colorOf(game, user.id);
      clearTimeout(game.graceTimers[color]);
      delete game.graceTimers[color];
      this.#sendTo(game[opposite(color)].id, { type: "opponent_reconnected" });
    }
  }

  disconnect(user, ws) {
    if (this.connections.get(user.id) !== ws) return; // replaced by a newer connection
    this.connections.delete(user.id);
    this.#leaveQueue(user.id);
    const game = this.gameByUser.get(user.id);
    if (!game) return;

    const color = this.#colorOf(game, user.id);
    this.#closeViewChange(game, "view_change_expired");
    this.#sendTo(game[opposite(color)].id, { type: "opponent_disconnected", graceMs: this.reconnectGraceMs });
    game.graceTimers[color] = setTimeout(() => {
      // Nobody should lose tokens to a connection that failed before play began.
      if (game.chess.history().length < 2) this.#finish(game, null, "aborted", true);
      else this.#finish(game, opposite(color), "disconnect");
    }, this.reconnectGraceMs);
  }

  kick(userId) {
    this.connections.get(userId)?.close(4003, "Signed out");
  }

  activeMatch(userId) {
    const game = this.gameByUser.get(userId);
    return game ? { id: game.id, stake: game.stake } : null;
  }

  /** Ends every live game with a refund, for a clean shutdown. */
  shutdown() {
    clearInterval(this.ticker);
    clearInterval(this.matchmaker);
    for (const game of [...this.games.values()]) this.#finish(game, null, "server restart", true);
    for (const ws of this.connections.values()) ws.close(1012, "Server restarting");
  }

  // Messages -----------------------------------------------------------------

  handle(user, message) {
    if (message.type === "join") return this.#join(user, message);
    if (message.type === "cancel") {
      this.#leaveQueue(user.id);
      return;
    }
    if (message.type === "resume") return this.#resume(user, String(message.gameId || ""));

    const game = this.gameByUser.get(user.id);
    if (!game || game.id !== message.gameId) return;
    const color = this.#colorOf(game, user.id);
    switch (message.type) {
      case "move": return this.#move(game, color, String(message.move || ""));
      case "resign": return this.#finish(game, opposite(color), "resignation");
      case "claim_draw": return this.#claimDraw(game, color);
      case "offer_draw": return this.#offerDraw(game, color);
      case "respond_draw": return this.#respondDraw(game, color, message.accepted === true);
      case "view_change_request": return this.#requestViewChange(game, color, message.mode);
      case "view_change_response": return this.#respondViewChange(game, color, message.accepted === true);
      default: return this.#error(user.id, "unknown_type", "Unknown message type");
    }
  }

  #join(user, message) {
    const current = this.gameByUser.get(user.id);
    if (current) {
      this.#sendTo(user.id, this.#snapshot(current, this.#colorOf(current, user.id), "sync"));
      return;
    }
    const stake = message.stake ?? 0;
    if (!STAKES.includes(stake)) return this.#error(user.id, "invalid_stake", "Choose one of the listed stakes");
    const { balance, rating } = this.store.getUser(user.id);
    if (balance < stake) {
      return this.#error(user.id, "insufficient_tokens", "You do not have enough tokens for this stake");
    }
    this.#leaveQueue(user.id);
    const timeMs = clamp(Number(message.timeMs) || 600_000, 60_000, 3_600_000);
    const incrementMs = clamp(Number(message.incrementMs) || 0, 0, 60_000);
    this.waiting.set(user.id, { user, rating, stake, timeMs, incrementMs, since: Date.now() });
    this.#sendTo(user.id, { type: "waiting" });
    this.#pairWaiting();
  }

  /** Pairs everyone who can be, longest wait first, each with the closest rating available. */
  #pairWaiting() {
    const now = Date.now();
    const range = (search) => {
      const width = RATING_RANGE + RATING_RANGE_PER_SECOND * ((now - search.since) / 1000);
      if (search.stake > 0) return Math.min(width, STAKED_RATING_LIMIT);
      return width > STAKED_RATING_LIMIT ? Infinity : width;
    };
    for (const search of [...this.waiting.values()]) {
      if (!this.waiting.has(search.user.id)) continue; // paired earlier in this pass
      let best = null;
      let bestGap = Infinity;
      for (const other of this.waiting.values()) {
        if (other === search || other.stake !== search.stake) continue;
        if (other.timeMs !== search.timeMs || other.incrementMs !== search.incrementMs) continue;
        const gap = Math.abs(other.rating - search.rating);
        // The wider range decides, so a new arrival can rescue someone who has waited long.
        if (gap > Math.max(range(search), range(other)) || (best && gap >= bestGap)) continue;
        if (search.stake > 0 && this.store.pairLimitReached(search.user.id, other.user.id)) continue;
        best = other;
        bestGap = gap;
      }
      if (!best) continue;
      this.#leaveQueue(search.user.id);
      this.#leaveQueue(best.user.id);
      this.#start(search.user, best.user, search);
    }
  }

  #start(first, second, { stake, timeMs, incrementMs }) {
    const [white, black] = Math.random() < 0.5 ? [first, second] : [second, first];
    let id;
    try {
      id = this.store.startMatch({ whiteId: white.id, blackId: black.id, stake, timeMs, incrementMs });
    } catch (error) {
      if (!(error instanceof StoreError)) throw error;
      for (const player of [first, second]) this.#error(player.id, error.code, error.message);
      return;
    }
    const seat = ({ id: userId }) => {
      const { username, country, rating } = this.store.getUser(userId);
      return { id: userId, username, country, rating: Math.round(rating) };
    };
    const game = {
      id,
      stake,
      incrementMs,
      white: seat(white),
      black: seat(black),
      chess: new Chess(),
      moves: [],
      clocks: { white: timeMs, black: timeMs },
      lastMoveAt: Date.now(),
      halfmoveClock: 0,
      positions: new Map(),
      graceTimers: {},
      drawOffer: null,
      drawOfferedAt: { white: -Infinity, black: -Infinity },
      viewMode: null,
      viewChange: null,
    };
    game.positions.set(positionKey(game.chess), 1);
    this.games.set(id, game);
    for (const color of ["white", "black"]) {
      this.gameByUser.set(game[color].id, game);
      this.#sendTo(game[color].id, this.#snapshot(game, color, "matched"));
    }
  }

  #resume(user, gameId) {
    const game = this.gameByUser.get(user.id);
    if (game) {
      this.#sendTo(user.id, this.#snapshot(game, this.#colorOf(game, user.id), "sync"));
      return;
    }
    // The match ended while this player was away: report how.
    const match = this.store.getMatch(gameId);
    if (!match || (match.white_id !== user.id && match.black_id !== user.id)) {
      return this.#error(user.id, "match_not_found", "That match is no longer available");
    }
    const color = match.white_id === user.id ? "white" : "black";
    this.#sendResult(user.id, color, match);
  }

  #move(game, color, notation) {
    if (turnOf(game) !== color) return this.#rejectMove(game, color, "It is not your turn");
    if (this.#flagged(game)) return;
    let result = null;
    if (/^[a-h][1-8][a-h][1-8][qrbn]?$/.test(notation)) {
      try {
        result = game.chess.move({
          from: notation.slice(0, 2),
          to: notation.slice(2, 4),
          promotion: notation[4] || "q",
        });
      } catch {
        // chess.js throws on an illegal move.
      }
    }
    if (!result) return this.#rejectMove(game, color, "Illegal move");

    const move = result.from + result.to + (result.promotion || "");
    const now = Date.now();
    game.clocks[color] += game.incrementMs - (now - game.lastMoveAt);
    game.lastMoveAt = now;
    game.moves.push(move);
    game.drawOffer = null;
    game.halfmoveClock = result.piece === "p" || result.captured ? 0 : game.halfmoveClock + 1;
    const key = positionKey(game.chess);
    const repeats = (game.positions.get(key) || 0) + 1;
    game.positions.set(key, repeats);

    const clocks = { whiteTimeMs: game.clocks.white, blackTimeMs: game.clocks.black };
    this.#sendTo(game[color].id, { type: "accepted", ...clocks });
    this.#sendTo(game[opposite(color)].id, { type: "move", move, ...clocks });

    if (game.chess.isCheckmate()) this.#finish(game, color, "checkmate");
    else if (game.chess.isStalemate()) this.#finish(game, null, "stalemate");
    else if (game.chess.isInsufficientMaterial()) this.#finish(game, null, "insufficient material");
    else if (repeats >= 5) this.#finish(game, null, "fivefold repetition");
    else if (game.halfmoveClock >= 150) this.#finish(game, null, "seventy-five-move rule");
  }

  #rejectMove(game, color, message) {
    this.#error(game[color].id, "move_rejected", message);
    this.#sendTo(game[color].id, this.#snapshot(game, color, "sync"));
  }

  #claimDraw(game, color) {
    if ((game.positions.get(positionKey(game.chess)) || 0) >= 3) this.#finish(game, null, "threefold repetition");
    else if (game.halfmoveClock >= 100) this.#finish(game, null, "fifty-move rule");
    else this.#error(game[color].id, "draw_unavailable", "This draw cannot be claimed");
  }

  #offerDraw(game, color) {
    if (game.drawOffer === opposite(color)) return this.#respondDraw(game, color, true);
    if (game.drawOffer === color) return;
    // One offer per own move, so offers cannot be used to pester an opponent.
    if (game.drawOfferedAt[color] >= game.moves.length - 1) {
      return this.#error(game[color].id, "draw_unavailable", "Make a move before offering again");
    }
    game.drawOffer = color;
    game.drawOfferedAt[color] = game.moves.length;
    this.#sendTo(game[opposite(color)].id, { type: "draw_offered" });
  }

  #respondDraw(game, color, accepted) {
    if (game.drawOffer !== opposite(color)) return;
    game.drawOffer = null;
    if (accepted) this.#finish(game, null, "draw agreement");
    else this.#sendTo(game[opposite(color)].id, { type: "draw_declined" });
  }

  // Shared 2D/3D view --------------------------------------------------------

  #requestViewChange(game, color, mode) {
    const userId = game[color].id;
    if (!["2d", "3d"].includes(mode)) return this.#error(userId, "invalid_view", "Unsupported view mode");
    if (game.viewChange) return this.#error(userId, "view_pending", "Another view change is already pending");
    const expiresAtMs = Date.now() + VIEW_CHANGE_TIMEOUT_MS;
    game.viewChange = {
      requester: color,
      mode,
      timer: setTimeout(() => this.#closeViewChange(game, "view_change_expired"), VIEW_CHANGE_TIMEOUT_MS),
    };
    this.#sendTo(game[opposite(color)].id, { type: "view_change_request", requestedBy: color, mode, expiresAtMs });
  }

  #respondViewChange(game, color, accepted) {
    if (!game.viewChange || game.viewChange.requester === color) return;
    if (accepted) game.viewMode = game.viewChange.mode;
    this.#closeViewChange(game, accepted ? "view_mode_changed" : "view_change_declined");
  }

  #closeViewChange(game, type) {
    if (!game.viewChange) return;
    const { mode, timer } = game.viewChange;
    clearTimeout(timer);
    game.viewChange = null;
    for (const color of ["white", "black"]) this.#sendTo(game[color].id, { type, mode });
  }

  // Results ------------------------------------------------------------------

  #finish(game, winner, reason, aborted = false) {
    if (!this.games.has(game.id)) return;
    // Settle first: if the write fails the game stays live instead of being
    // reported as finished without the tokens having moved.
    this.store.settleMatch(game.id, { winner, reason, moves: game.moves.join(" "), aborted });
    const match = this.store.getMatch(game.id);
    clearTimeout(game.viewChange?.timer);
    Object.values(game.graceTimers).forEach(clearTimeout);
    this.games.delete(game.id);
    for (const color of ["white", "black"]) {
      this.gameByUser.delete(game[color].id);
      this.#sendResult(game[color].id, color, match);
    }
  }

  #sendResult(userId, color, { stake, winner, reason, ...match }) {
    const { balance, rating } = this.store.getUser(userId);
    this.#sendTo(userId, {
      type: "finished",
      winner,
      reason,
      tokenChange: !winner ? 0 : winner === color ? stake : -stake,
      balance,
      ratingChange: match[`${color}_rating_change`],
      rating: Math.round(rating),
    });
  }

  #checkClocks() {
    for (const game of [...this.games.values()]) {
      try {
        this.#flagged(game);
      } catch (error) {
        console.error("Could not settle match", game.id, error);
      }
    }
  }

  #flagged(game) {
    const color = turnOf(game);
    if (game.clocks[color] - (Date.now() - game.lastMoveAt) > 0) return false;
    // Running out of time is only a loss if the opponent could still win.
    const winner = opposite(color);
    const canWin = game.chess.board().flat().some((piece) => piece && piece.color === winner[0] && piece.type !== "k");
    this.#finish(game, canWin ? winner : null, canWin ? "timeout" : "timeout draw");
    return true;
  }

  // Helpers ------------------------------------------------------------------

  #snapshot(game, color, type) {
    const clocks = { ...game.clocks };
    clocks[turnOf(game)] -= Date.now() - game.lastMoveAt;
    const opponent = game[opposite(color)];
    return {
      type,
      gameId: game.id,
      color,
      whiteTimeMs: Math.max(0, clocks.white),
      blackTimeMs: Math.max(0, clocks.black),
      incrementMs: game.incrementMs,
      stake: game.stake,
      opponent: opponent.username,
      opponentRating: opponent.rating,
      opponentCountry: opponent.country,
      opponentConnected: this.connections.has(opponent.id),
      drawOffered: game.drawOffer === opposite(color),
      viewMode: game.viewMode,
      moves: game.moves,
    };
  }

  #colorOf(game, userId) {
    return game.white.id === userId ? "white" : "black";
  }

  #leaveQueue(userId) {
    this.waiting.delete(userId);
  }

  #error(userId, code, message) {
    this.#sendTo(userId, { type: "error", code, message });
  }

  #sendTo(userId, message) {
    const ws = this.connections.get(userId);
    if (ws?.readyState === WebSocket.OPEN) ws.send(JSON.stringify(message));
  }
}

const turnOf = (game) => (game.chess.turn() === "w" ? "white" : "black");
const positionKey = (chess) => chess.fen().split(" ").slice(0, 4).join(" ");
