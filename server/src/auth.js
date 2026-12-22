import { createHash, randomBytes, randomInt, scrypt, timingSafeEqual } from "node:crypto";
import { promisify } from "node:util";

const scryptAsync = promisify(scrypt);
const SCRYPT = { N: 32768, r: 8, p: 1, maxmem: 64 * 1024 * 1024 };
const SESSION_MS = 180 * 24 * 60 * 60 * 1000;
// Verified against when a username does not exist, so both cases take equally long.
const DUMMY_HASH = `${"00".repeat(16)}:${"00".repeat(32)}`;

const hashToken = (token) => createHash("sha256").update(token).digest("hex");

export async function hashPassword(password) {
  const salt = randomBytes(16);
  const key = await scryptAsync(password, salt, 32, SCRYPT);
  return `${salt.toString("hex")}:${key.toString("hex")}`;
}

export async function verifyPassword(password, stored) {
  const [salt, key] = (stored || DUMMY_HASH).split(":");
  const actual = await scryptAsync(password, Buffer.from(salt, "hex"), 32, SCRYPT);
  return timingSafeEqual(actual, Buffer.from(key, "hex")) && Boolean(stored);
}

/** Only a hash of the token is stored, so a leaked database cannot be used to sign in. */
// No 0/O or 1/I/L, so a code copied by hand is hard to misread.
const CODE_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";

/** A one-time code (about 79 bits) that replaces a forgotten password without needing email. */
export function createRecoveryCode() {
  const characters = Array.from({ length: 16 }, () => CODE_ALPHABET[randomInt(CODE_ALPHABET.length)]);
  return characters.join("").match(/.{4}/g).join("-");
}

export const normalizeRecoveryCode = (code) => code.toUpperCase().replace(/[^A-Z0-9]/g, "");

export function issueSession(store, userId) {
  const token = randomBytes(32).toString("base64url");
  store.addSession(hashToken(token), userId, Date.now() + SESSION_MS);
  return token;
}

function bearerToken(request) {
  return /^Bearer ([\w-]{43})$/.exec(request.headers.authorization || "")?.[1] ?? null;
}

export function authenticate(store, request) {
  const token = bearerToken(request);
  return token ? store.userForSession(hashToken(token)) ?? null : null;
}

export function revokeSession(store, request) {
  const token = bearerToken(request);
  if (token) store.removeSession(hashToken(token));
}

/** Fixed-window limiter, kept in memory because the service runs as one process. */
export class RateLimiter {
  constructor(limit, windowMs) {
    this.limit = limit;
    this.windowMs = windowMs;
    this.hits = new Map();
  }

  allow(key) {
    const now = Date.now();
    if (this.hits.size > 10_000) {
      for (const [id, hit] of this.hits) if (hit.resetAt <= now) this.hits.delete(id);
    }
    const hit = this.hits.get(key);
    if (!hit || hit.resetAt <= now) {
      this.hits.set(key, { count: 1, resetAt: now + this.windowMs });
      return true;
    }
    hit.count += 1;
    return hit.count <= this.limit;
  }
}
