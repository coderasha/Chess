// Glicko-1 (Mark Glickman, http://www.glicko.net/glicko/glicko.pdf), updated after every match.

export const INITIAL_RATING = 1000;
export const INITIAL_DEVIATION = 350;
/** Above this deviation a rating is still an estimate, shown as "1000?". */
export const PROVISIONAL_DEVIATION = 110;

const MIN_DEVIATION = 45; // keeps ratings responsive for very active players
const MIN_RATING = 100;
const DAY_MS = 24 * 60 * 60 * 1000;
// Uncertainty regained per idle day: a settled player is fully uncertain again after two years.
const DRIFT = (INITIAL_DEVIATION ** 2 - 50 ** 2) / 730;
const Q = Math.LN10 / 400;

const g = (deviation) => 1 / Math.sqrt(1 + (3 * Q ** 2 * deviation ** 2) / Math.PI ** 2);

function currentDeviation({ deviation, lastRatedAt }, now) {
  const idleDays = lastRatedAt ? Math.max(0, now - lastRatedAt) / DAY_MS : 0;
  return Math.min(INITIAL_DEVIATION, Math.sqrt(deviation ** 2 + DRIFT * idleDays));
}

/** score is 1 for a win, 0.5 for a draw and 0 for a loss, from the player's side. */
export function rate(player, opponent, score, now = Date.now()) {
  const deviation = currentDeviation(player, now);
  const weight = g(currentDeviation(opponent, now));
  const expected = 1 / (1 + 10 ** ((-weight * (player.rating - opponent.rating)) / 400));
  const information = Q ** 2 * weight ** 2 * expected * (1 - expected);
  const precision = 1 / deviation ** 2 + information;
  return {
    rating: Math.max(MIN_RATING, player.rating + (Q / precision) * weight * (score - expected)),
    deviation: Math.max(MIN_DEVIATION, Math.sqrt(1 / precision)),
  };
}
