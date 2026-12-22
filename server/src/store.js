import { mkdirSync } from "node:fs";
import { dirname } from "node:path";
import { randomUUID } from "node:crypto";
import { DatabaseSync } from "node:sqlite";
import { PROVISIONAL_DEVIATION, rate } from "./rating.js";

export const WELCOME_TOKENS = 1000;
export const DAILY_BONUS = 100;
/** Staked matches the same two players may finish per day, so tokens cannot simply be handed over. */
export const STAKED_MATCHES_PER_PAIR = 3;
export const STAKES = [0, 50, 100, 250, 500, 1000];

const DAY_MS = 24 * 60 * 60 * 1000;

export class StoreError extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

// Applied in order; never edit one that has been released, add another.
const MIGRATIONS = [`
  CREATE TABLE users (
    id TEXT PRIMARY KEY,
    username TEXT NOT NULL,
    username_key TEXT NOT NULL UNIQUE,
    password_hash TEXT NOT NULL,
    balance INTEGER NOT NULL DEFAULT 0 CHECK (balance >= 0),
    wins INTEGER NOT NULL DEFAULT 0,
    losses INTEGER NOT NULL DEFAULT 0,
    draws INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    deleted_at INTEGER
  ) STRICT;
  CREATE INDEX users_by_balance ON users (balance DESC) WHERE deleted_at IS NULL;

  CREATE TABLE sessions (
    token_hash TEXT PRIMARY KEY,
    user_id TEXT NOT NULL REFERENCES users (id),
    expires_at INTEGER NOT NULL
  ) STRICT;
  CREATE INDEX sessions_by_user ON sessions (user_id);

  CREATE TABLE matches (
    id TEXT PRIMARY KEY,
    white_id TEXT NOT NULL REFERENCES users (id),
    black_id TEXT NOT NULL REFERENCES users (id),
    stake INTEGER NOT NULL CHECK (stake >= 0),
    time_ms INTEGER NOT NULL,
    increment_ms INTEGER NOT NULL,
    status TEXT NOT NULL CHECK (status IN ('active', 'finished', 'aborted')),
    winner TEXT CHECK (winner IN ('white', 'black')),
    reason TEXT,
    moves TEXT NOT NULL DEFAULT '',
    started_at INTEGER NOT NULL,
    ended_at INTEGER,
    CHECK (white_id <> black_id)
  ) STRICT;
  CREATE INDEX matches_by_white ON matches (white_id, started_at DESC);
  CREATE INDEX matches_by_black ON matches (black_id, started_at DESC);
  CREATE INDEX matches_active ON matches (status) WHERE status = 'active';

  -- Every balance change has exactly one ledger row. The unique index makes it
  -- impossible to charge a stake or pay a match out twice.
  CREATE TABLE ledger (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id TEXT NOT NULL REFERENCES users (id),
    match_id TEXT REFERENCES matches (id),
    type TEXT NOT NULL CHECK (type IN ('welcome', 'stake', 'payout')),
    amount INTEGER NOT NULL,
    balance_after INTEGER NOT NULL,
    created_at INTEGER NOT NULL
  ) STRICT;
  CREATE UNIQUE INDEX ledger_once ON ledger (user_id, type, ifnull(match_id, ''));
`, `
  ALTER TABLE users ADD COLUMN country TEXT;
  ALTER TABLE users ADD COLUMN recovery_hash TEXT;
  ALTER TABLE users ADD COLUMN rating REAL NOT NULL DEFAULT 1000;
  ALTER TABLE users ADD COLUMN rating_deviation REAL NOT NULL DEFAULT 350;
  ALTER TABLE users ADD COLUMN last_rated_at INTEGER;
  CREATE INDEX users_by_rating ON users (rating DESC) WHERE deleted_at IS NULL;

  ALTER TABLE matches ADD COLUMN white_rating_change INTEGER NOT NULL DEFAULT 0;
  ALTER TABLE matches ADD COLUMN black_rating_change INTEGER NOT NULL DEFAULT 0;

  -- Rebuilt to allow the daily bonus, which may be paid once per UTC day.
  CREATE TABLE new_ledger (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id TEXT NOT NULL REFERENCES users (id),
    match_id TEXT REFERENCES matches (id),
    day INTEGER,
    type TEXT NOT NULL CHECK (type IN ('welcome', 'stake', 'payout', 'daily')),
    amount INTEGER NOT NULL,
    balance_after INTEGER NOT NULL,
    created_at INTEGER NOT NULL,
    CHECK ((type = 'daily') = (day IS NOT NULL))
  ) STRICT;
  INSERT INTO new_ledger (id, user_id, match_id, type, amount, balance_after, created_at)
    SELECT id, user_id, match_id, type, amount, balance_after, created_at FROM ledger;
  DROP TABLE ledger;
  ALTER TABLE new_ledger RENAME TO ledger;
  CREATE UNIQUE INDEX ledger_once ON ledger (user_id, type, ifnull(match_id, ''), ifnull(day, 0));
`];

/** Accounts, sessions, matches and the token ledger, stored in SQLite. */
export class Store {
  constructor(path = ":memory:") {
    if (path !== ":memory:") mkdirSync(dirname(path), { recursive: true });
    this.db = new DatabaseSync(path);
    this.db.exec("PRAGMA journal_mode = WAL; PRAGMA synchronous = FULL; PRAGMA foreign_keys = ON; PRAGMA busy_timeout = 5000;");
    const { user_version: version } = this.db.prepare("PRAGMA user_version").get();
    for (let next = version; next < MIGRATIONS.length; next++) {
      this.transaction(() => this.db.exec(`${MIGRATIONS[next]} PRAGMA user_version = ${next + 1};`));
    }
  }

  close() {
    this.db.close();
  }

  transaction(work) {
    this.db.exec("BEGIN IMMEDIATE");
    try {
      const result = work();
      this.db.exec("COMMIT");
      return result;
    } catch (error) {
      this.db.exec("ROLLBACK");
      throw error;
    }
  }

  // Accounts -----------------------------------------------------------------

  createUser(username, passwordHash, { country = null, recoveryHash = null } = {}) {
    return this.transaction(() => {
      const key = username.toLowerCase();
      if (this.db.prepare("SELECT 1 FROM users WHERE username_key = ?").get(key)) {
        throw new StoreError("username_taken", "That username is already taken");
      }
      const id = randomUUID();
      this.db
        .prepare(`INSERT INTO users (id, username, username_key, password_hash, country, recovery_hash, created_at)
                  VALUES (?, ?, ?, ?, ?, ?, ?)`)
        .run(id, username, key, passwordHash, country, recoveryHash, Date.now());
      this.#adjust(id, WELCOME_TOKENS, "welcome");
      return this.getUser(id);
    });
  }

  getUser(id) {
    return this.db.prepare("SELECT * FROM users WHERE id = ? AND deleted_at IS NULL").get(id);
  }

  findUserByName(username) {
    return this.db
      .prepare("SELECT * FROM users WHERE username_key = ? AND deleted_at IS NULL")
      .get(username.toLowerCase());
  }

  setCountry(id, country) {
    this.db.prepare("UPDATE users SET country = ? WHERE id = ?").run(country, id);
  }

  setRecoveryHash(id, recoveryHash) {
    this.db.prepare("UPDATE users SET recovery_hash = ? WHERE id = ?").run(recoveryHash, id);
  }

  /** Sets a new password and signs out every device. */
  resetPassword(id, passwordHash, recoveryHash) {
    this.transaction(() => {
      this.db.prepare("UPDATE users SET password_hash = ?, recovery_hash = ? WHERE id = ?").run(passwordHash, recoveryHash, id);
      this.db.prepare("DELETE FROM sessions WHERE user_id = ?").run(id);
    });
  }

  /** Removes personal data; anonymous match and ledger rows keep opponents' history intact. */
  deleteUser(id) {
    this.transaction(() => {
      this.db.prepare("DELETE FROM sessions WHERE user_id = ?").run(id);
      this.db
        .prepare("UPDATE users SET username = 'Deleted player', username_key = ?, password_hash = '', recovery_hash = NULL, country = NULL, deleted_at = ? WHERE id = ?")
        .run(`deleted:${id}`, Date.now(), id);
    });
  }

  addSession(tokenHash, userId, expiresAt) {
    this.db.prepare("DELETE FROM sessions WHERE expires_at < ?").run(Date.now());
    this.db.prepare("INSERT INTO sessions (token_hash, user_id, expires_at) VALUES (?, ?, ?)").run(tokenHash, userId, expiresAt);
  }

  userForSession(tokenHash) {
    return this.db
      .prepare(`SELECT users.* FROM sessions JOIN users ON users.id = sessions.user_id
                WHERE token_hash = ? AND expires_at > ? AND deleted_at IS NULL`)
      .get(tokenHash, Date.now());
  }

  removeSession(tokenHash) {
    this.db.prepare("DELETE FROM sessions WHERE token_hash = ?").run(tokenHash);
  }

  // Daily bonus --------------------------------------------------------------

  /** Milliseconds until the bonus can be claimed; 0 when it is ready. Days are UTC for everyone. */
  dailyBonusWait(userId, now = Date.now()) {
    const day = Math.floor(now / DAY_MS);
    const claimed = this.db.prepare("SELECT 1 FROM ledger WHERE user_id = ? AND type = 'daily' AND day = ?").get(userId, day);
    return claimed ? (day + 1) * DAY_MS - now : 0;
  }

  claimDailyBonus(userId, now = Date.now()) {
    this.transaction(() => {
      if (this.dailyBonusWait(userId, now) > 0) {
        throw new StoreError("bonus_claimed", "You have already collected today's bonus");
      }
      this.#adjust(userId, DAILY_BONUS, "daily", { day: Math.floor(now / DAY_MS) });
    });
  }

  // Matches and tokens -------------------------------------------------------

  /** Creates the match and moves both stakes into escrow, or does neither. */
  startMatch({ whiteId, blackId, stake, timeMs, incrementMs }) {
    return this.transaction(() => {
      const id = randomUUID();
      this.db
        .prepare(`INSERT INTO matches (id, white_id, black_id, stake, time_ms, increment_ms, status, started_at)
                  VALUES (?, ?, ?, ?, ?, ?, 'active', ?)`)
        .run(id, whiteId, blackId, stake, timeMs, incrementMs, Date.now());
      if (stake > 0) {
        this.#adjust(whiteId, -stake, "stake", { matchId: id });
        this.#adjust(blackId, -stake, "stake", { matchId: id });
      }
      return id;
    });
  }

  /**
   * Settles a match exactly once. The winner takes the whole pot; a draw or an
   * aborted match returns each stake. Returns false if already settled.
   */
  settleMatch(id, { winner = null, reason, moves = "", aborted = false }) {
    return this.transaction(() => {
      const match = this.db.prepare("SELECT * FROM matches WHERE id = ?").get(id);
      if (!match || match.status !== "active") return false;
      this.db
        .prepare("UPDATE matches SET status = ?, winner = ?, reason = ?, moves = ?, ended_at = ? WHERE id = ?")
        .run(aborted ? "aborted" : "finished", aborted ? null : winner, reason, moves, Date.now(), id);

      if (match.stake > 0) {
        if (winner && !aborted) {
          this.#adjust(winner === "white" ? match.white_id : match.black_id, match.stake * 2, "payout", { matchId: id });
        } else {
          this.#adjust(match.white_id, match.stake, "payout", { matchId: id });
          this.#adjust(match.black_id, match.stake, "payout", { matchId: id });
        }
      }
      if (!aborted) {
        const count = (column, userId) =>
          this.db.prepare(`UPDATE users SET ${column} = ${column} + 1 WHERE id = ?`).run(userId);
        if (winner) {
          count("wins", winner === "white" ? match.white_id : match.black_id);
          count("losses", winner === "white" ? match.black_id : match.white_id);
        } else {
          count("draws", match.white_id);
          count("draws", match.black_id);
        }
        this.#rate(match, winner);
      }
      return true;
    });
  }

  /** Refunds matches that were live when the process stopped. */
  refundInterruptedMatches() {
    const rows = this.db.prepare("SELECT id FROM matches WHERE status = 'active'").all();
    for (const { id } of rows) this.settleMatch(id, { reason: "server restart", aborted: true });
    return rows.length;
  }

  /** True once two players have finished their share of staked matches for the day. */
  pairLimitReached(a, b) {
    const { played } = this.db
      .prepare(`SELECT count(*) AS played FROM matches
                WHERE stake > 0 AND status = 'finished' AND started_at > :since
                  AND ((white_id = :a AND black_id = :b) OR (white_id = :b AND black_id = :a))`)
      .get({ a, b, since: Date.now() - DAY_MS });
    return played >= STAKED_MATCHES_PER_PAIR;
  }

  getMatch(id) {
    return this.db.prepare("SELECT * FROM matches WHERE id = ?").get(id);
  }

  history(userId, limit = 50) {
    return this.db
      .prepare(`SELECT m.id, m.stake, m.status, m.winner, m.reason, m.moves, m.ended_at,
                       m.white_id = :user AS is_white, o.username AS opponent, o.country AS opponent_country,
                       CASE WHEN m.white_id = :user THEN m.white_rating_change ELSE m.black_rating_change END AS rating_change
                FROM matches m
                JOIN users o ON o.id = CASE WHEN m.white_id = :user THEN m.black_id ELSE m.white_id END
                WHERE (m.white_id = :user OR m.black_id = :user) AND m.status <> 'active'
                ORDER BY m.ended_at DESC LIMIT :limit`)
      .all({ user: userId, limit })
      .map((row) => {
        const color = row.is_white ? "white" : "black";
        const result = row.status === "aborted" ? "aborted" : !row.winner ? "draw" : row.winner === color ? "win" : "loss";
        return {
          id: row.id,
          opponent: row.opponent,
          opponentCountry: row.opponent_country,
          color,
          stake: row.stake,
          result,
          reason: row.reason,
          tokenChange: result === "win" ? row.stake : result === "loss" ? -row.stake : 0,
          ratingChange: row.rating_change,
          moves: row.moves ? row.moves.split(" ") : [],
          endedAt: row.ended_at,
        };
      });
  }

  /** Provisional ratings are left out of the rating table: one lucky win proves little. */
  leaderboard(by, limit = 50) {
    const [filter, order] = by === "rating"
      ? [`AND rating_deviation <= ${PROVISIONAL_DEVIATION}`, "rating DESC"]
      : ["", "balance DESC"];
    return this.db
      .prepare(`SELECT id, username, country, balance, round(rating) AS rating, wins, losses, draws FROM users
                WHERE deleted_at IS NULL ${filter} ORDER BY ${order}, wins DESC, created_at LIMIT ?`)
      .all(limit);
  }

  #rate(match, winner) {
    const now = Date.now();
    const [white, black] = [match.white_id, match.black_id].map((id) => {
      const row = this.db.prepare("SELECT rating, rating_deviation, last_rated_at FROM users WHERE id = ?").get(id);
      return { id, rating: row.rating, deviation: row.rating_deviation, lastRatedAt: row.last_rated_at };
    });
    const score = !winner ? 0.5 : winner === "white" ? 1 : 0;
    const save = (player, next) => {
      this.db
        .prepare("UPDATE users SET rating = ?, rating_deviation = ?, last_rated_at = ? WHERE id = ?")
        .run(next.rating, next.deviation, now, player.id);
      return Math.round(next.rating) - Math.round(player.rating);
    };
    const whiteChange = save(white, rate(white, black, score, now));
    const blackChange = save(black, rate(black, white, 1 - score, now));
    this.db
      .prepare("UPDATE matches SET white_rating_change = ?, black_rating_change = ? WHERE id = ?")
      .run(whiteChange, blackChange, match.id);
  }

  #adjust(userId, amount, type, { matchId = null, day = null } = {}) {
    const row = this.db
      .prepare("UPDATE users SET balance = balance + ? WHERE id = ? AND balance + ? >= 0 RETURNING balance")
      .get(amount, userId, amount);
    if (!row) throw new StoreError("insufficient_tokens", "Not enough tokens for this stake");
    this.db
      .prepare("INSERT INTO ledger (user_id, match_id, day, type, amount, balance_after, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)")
      .run(userId, matchId, day, type, amount, row.balance, Date.now());
  }
}
