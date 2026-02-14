#!/usr/bin/env node

/**
 * Living Settlements Relationship Simulator
 *
 * Generates random settlers and simulates relationship evolution
 * across various settlement sizes and durations.
 *
 * Usage: node tools/simulate.js [hours=24] [encounterChance=0.3] [runs=5]
 */

// --- Constants (mirroring Java) ---
const TICK_INTERVAL = 10;
const DECAY_PER_TICK = 0.08;
const PROXIMITY_SCALE = 2.5;
const PROXIMITY_COOLDOWN = 60;
const SCORE_MIN = -100;
const SCORE_MAX = 100;
const MODIFIER_CLAMP = 1.5;
const BUDGET = 2.0;
const MIN_INTENSITY = 0.3;

const TRAITS = ['SHY', 'LOUD', 'ROMANTIC', 'GRUMPY', 'KIND', 'STOIC', 'PERFECTIONIST', 'LAZY', 'CHEERFUL'];

const MATRIX = [
  [+0.4, -0.7, +0.0, -0.3, +0.3, +0.6, +0.1, +0.1, -0.4],
  [-0.5, +0.5, +0.3, -0.3, +0.1, -0.6, -0.1, +0.2, +0.6],
  [+0.0, +0.2, +0.5, -0.4, +0.3, -0.3, -0.2, +0.0, +0.2],
  [-0.1, -0.5, -0.4, +0.3, -0.5, +0.2, -0.2, -0.3, -0.7],
  [+0.3, -0.2, +0.3, -0.3, +0.5, +0.1, +0.2, -0.3, +0.3],
  [+0.5, -0.6, -0.4, +0.1, +0.1, +0.4, +0.3, -0.2, -0.4],
  [+0.1, -0.2, -0.2, -0.2, +0.2, +0.3, +0.5, -0.7, -0.3],
  [+0.1, +0.3, +0.1, -0.2, +0.1, -0.3, -0.6, +0.4, +0.4],
  [-0.2, +0.5, +0.3, -0.7, +0.4, -0.4, -0.2, +0.3, +0.5],
];

const CONFLICT_MAP = {
  SHY: ['LOUD'], LOUD: ['SHY'], GRUMPY: ['KIND', 'CHEERFUL'],
  KIND: ['GRUMPY'], CHEERFUL: ['GRUMPY'], PERFECTIONIST: ['LAZY'],
  LAZY: ['PERFECTIONIST'], ROMANTIC: [], STOIC: []
};

const NAMES = [
  'Ada', 'Ben', 'Clara', 'Dean', 'Eva', 'Finn', 'Grace', 'Hank',
  'Iris', 'Jack', 'Kate', 'Leo', 'Mia', 'Nate', 'Olive', 'Pete',
  'Quinn', 'Rose', 'Sam', 'Tess', 'Uma', 'Vince', 'Wren', 'Xena',
  'Yuri', 'Zara', 'Axel', 'Beth', 'Cole', 'Dawn'
];

// --- Helpers ---

function clamp(v) { return Math.max(SCORE_MIN, Math.min(SCORE_MAX, v)); }

function randomTraits() {
  const traitCount = Math.random() < 0.5 ? 2 : 3;
  const available = [...TRAITS];
  const chosen = [];
  for (let i = 0; i < traitCount && available.length > 0; i++) {
    const idx = Math.floor(Math.random() * available.length);
    const pick = available[idx];
    chosen.push(pick);
    const conflicts = CONFLICT_MAP[pick] || [];
    const next = available.filter(t => t !== pick && !conflicts.includes(t));
    available.length = 0;
    available.push(...next);
  }
  let remaining = BUDGET;
  const traits = [];
  for (let i = 0; i < chosen.length; i++) {
    let intensity;
    if (i === chosen.length - 1) {
      intensity = remaining;
    } else {
      const traitsLeft = chosen.length - i - 1;
      const maxForThis = remaining - MIN_INTENSITY * traitsLeft;
      intensity = MIN_INTENSITY + Math.random() * (maxForThis - MIN_INTENSITY);
    }
    intensity = Math.max(MIN_INTENSITY, Math.min(1.0, intensity));
    remaining -= intensity;
    traits.push({ trait: chosen[i], intensity });
  }
  return traits;
}

function getModifier(fromTraits, toTraits) {
  let mod = 0;
  for (const obs of fromTraits) {
    for (const target of toTraits) {
      mod += MATRIX[TRAITS.indexOf(obs.trait)][TRAITS.indexOf(target.trait)] * obs.intensity * target.intensity;
    }
  }
  return Math.max(-MODIFIER_CLAMP, Math.min(MODIFIER_CLAMP, mod));
}

function generateSettlers(count) {
  const settlers = [];
  const shuffled = [...NAMES].sort(() => Math.random() - 0.5);
  for (let i = 0; i < count; i++) {
    settlers.push({
      id: i,
      name: shuffled[i % shuffled.length] + (i >= NAMES.length ? ` ${Math.floor(i / NAMES.length) + 1}` : ''),
      traits: randomTraits(),
    });
  }
  return settlers;
}

// --- Simulation ---

function simulate(settlers, hours, encounterChance, verbose) {
  const totalTicks = hours * 3600;
  const pairCount = settlers.length * (settlers.length - 1);

  // Pre-compute modifiers
  const modMap = {};
  for (const a of settlers) {
    for (const b of settlers) {
      if (a.id === b.id) continue;
      modMap[`${a.id}:${b.id}`] = getModifier(a.traits, b.traits);
    }
  }

  // Init scores and cooldowns
  const scores = {};
  const cooldowns = {};
  for (const key of Object.keys(modMap)) {
    scores[key] = 0;
    cooldowns[key] = 0;
  }

  // Run
  for (let tick = 1; tick <= totalTicks; tick++) {
    if (tick % TICK_INTERVAL !== 0) continue;

    // Decay
    for (const key of Object.keys(scores)) {
      const s = scores[key];
      if (s > 0) scores[key] = clamp(s - DECAY_PER_TICK);
      else if (s < 0) scores[key] = clamp(s + DECAY_PER_TICK);
    }

    // Encounters
    for (let i = 0; i < settlers.length; i++) {
      for (let j = i + 1; j < settlers.length; j++) {
        if (Math.random() > encounterChance) continue;
        const a = settlers[i], b = settlers[j];

        const keyAB = `${a.id}:${b.id}`;
        if (tick >= cooldowns[keyAB]) {
          const variance = (Math.random() - 0.5) * 1.0;
          const damping = 1.0 - Math.abs(scores[keyAB]) / 120.0;
          scores[keyAB] = clamp(scores[keyAB] + (modMap[keyAB] * PROXIMITY_SCALE + variance) * damping);
          cooldowns[keyAB] = tick + PROXIMITY_COOLDOWN;
        }

        const keyBA = `${b.id}:${a.id}`;
        if (tick >= cooldowns[keyBA]) {
          const variance = (Math.random() - 0.5) * 1.0;
          const damping = 1.0 - Math.abs(scores[keyBA]) / 120.0;
          scores[keyBA] = clamp(scores[keyBA] + (modMap[keyBA] * PROXIMITY_SCALE + variance) * damping);
          cooldowns[keyBA] = tick + PROXIMITY_COOLDOWN;
        }
      }
    }
  }

  // Collect results
  const entries = [];
  for (const a of settlers) {
    for (const b of settlers) {
      if (a.id === b.id) continue;
      const key = `${a.id}:${b.id}`;
      entries.push({ from: a.name, to: b.name, score: scores[key], mod: modMap[key] });
    }
  }
  entries.sort((a, b) => a.score - b.score);

  const allScores = entries.map(e => e.score);
  const avg = allScores.reduce((s, v) => s + v, 0) / allScores.length;
  const negCount = allScores.filter(s => s < 0).length;
  const strongNeg = allScores.filter(s => s <= -50).length;
  const strongPos = allScores.filter(s => s >= 50).length;
  const neutral = allScores.filter(s => s > -20 && s < 20).length;

  const tiers = {
    enemy: allScores.filter(s => s <= -60).length,
    dislike: allScores.filter(s => s > -60 && s <= -20).length,
    neutral: allScores.filter(s => s > -20 && s < 20).length,
    friend: allScores.filter(s => s >= 20 && s < 60).length,
    bestFriend: allScores.filter(s => s >= 60).length,
  };

  return {
    entries,
    stats: {
      total: pairCount,
      avg: avg,
      min: Math.min(...allScores),
      max: Math.max(...allScores),
      negative: negCount,
      negativePct: (negCount / pairCount * 100),
      strongNeg,
      strongPos,
      neutral,
      tiers,
    },
    settlers,
    modMap,
  };
}

function printSettlers(settlers) {
  for (const s of settlers) {
    const traitStr = s.traits.map(t => `${t.trait}(${t.intensity.toFixed(2)})`).join(', ');
    console.log(`    ${s.name.padEnd(12)} ${traitStr}`);
  }
}

function printTiers(tiers, total) {
  const pct = (n) => `${n}/${total} (${(n / total * 100).toFixed(0)}%)`;
  console.log(`    Enemy (≤-60):     ${pct(tiers.enemy)}`);
  console.log(`    Dislike (-60,-20): ${pct(tiers.dislike)}`);
  console.log(`    Neutral (-20,+20): ${pct(tiers.neutral)}`);
  console.log(`    Friend (+20,+60):  ${pct(tiers.friend)}`);
  console.log(`    Best Friend (≥60): ${pct(tiers.bestFriend)}`);
}

function printTopBottom(entries, n) {
  console.log(`    Worst ${n}:`);
  for (const e of entries.slice(0, n)) {
    console.log(`      ${e.from.padEnd(12)} -> ${e.to.padEnd(12)} ${e.score >= 0 ? '+' : ''}${e.score.toFixed(1).padStart(6)}  (mod: ${e.mod >= 0 ? '+' : ''}${e.mod.toFixed(2)})`);
  }
  console.log(`    Best ${n}:`);
  for (const e of entries.slice(-n).reverse()) {
    console.log(`      ${e.from.padEnd(12)} -> ${e.to.padEnd(12)} ${e.score >= 0 ? '+' : ''}${e.score.toFixed(1).padStart(6)}  (mod: ${e.mod >= 0 ? '+' : ''}${e.mod.toFixed(2)})`);
  }
}

// ============================================================
// Main
// ============================================================

const args = process.argv.slice(2);
const simHours = parseFloat(args[0]) || 24;
const encounterChance = parseFloat(args[1]) || 0.3;
const runsPerSize = parseInt(args[2]) || 5;

console.log('=== Living Settlements Relationship Simulator ===');
console.log(`Settings: ${simHours}h, ${(encounterChance * 100).toFixed(0)}% encounter chance, ${runsPerSize} runs per config\n`);

// --- Test 1: Varying settlement sizes ---
const sizes = [4, 6, 8, 12, 16, 20];

console.log('=== TEST 1: Settlement Size Comparison ===\n');
console.log(`Each size runs ${runsPerSize}x with random settlers, results averaged.\n`);

const sizeResults = {};
for (const size of sizes) {
  const runStats = [];
  for (let r = 0; r < runsPerSize; r++) {
    const settlers = generateSettlers(size);
    const result = simulate(settlers, simHours, encounterChance, false);
    runStats.push(result.stats);
  }

  // Average across runs
  const avgOf = (fn) => runStats.reduce((s, r) => s + fn(r), 0) / runsPerSize;

  sizeResults[size] = {
    avgScore: avgOf(r => r.avg),
    avgNegPct: avgOf(r => r.negativePct),
    avgEnemyPct: avgOf(r => r.tiers.enemy / r.total * 100),
    avgNeutralPct: avgOf(r => r.tiers.neutral / r.total * 100),
    avgBestFriendPct: avgOf(r => r.tiers.bestFriend / r.total * 100),
  };

  const sr = sizeResults[size];
  console.log(`  ${String(size).padStart(2)} settlers (${size * (size - 1)} pairs):`);
  console.log(`    Avg score: ${sr.avgScore >= 0 ? '+' : ''}${sr.avgScore.toFixed(1)}  |  Negative: ${sr.avgNegPct.toFixed(0)}%  |  Enemies: ${sr.avgEnemyPct.toFixed(0)}%  |  Neutral: ${sr.avgNeutralPct.toFixed(0)}%  |  Best Friends: ${sr.avgBestFriendPct.toFixed(0)}%`);
}

// --- Test 2: Varying encounter chances ---
console.log('\n=== TEST 2: Encounter Chance Comparison (8 settlers) ===\n');
const chances = [0.1, 0.2, 0.3, 0.5, 0.7, 1.0];

for (const chance of chances) {
  const runStats = [];
  for (let r = 0; r < runsPerSize; r++) {
    const settlers = generateSettlers(8);
    const result = simulate(settlers, simHours, chance, false);
    runStats.push(result.stats);
  }

  const avgOf = (fn) => runStats.reduce((s, r) => s + fn(r), 0) / runsPerSize;
  const negPct = avgOf(r => r.negativePct);
  const enemyPct = avgOf(r => r.tiers.enemy / r.total * 100);
  const neutralPct = avgOf(r => r.tiers.neutral / r.total * 100);
  const bfPct = avgOf(r => r.tiers.bestFriend / r.total * 100);

  console.log(`  ${(chance * 100).toFixed(0).padStart(3)}% encounter: Negative: ${negPct.toFixed(0)}%  |  Enemies: ${enemyPct.toFixed(0)}%  |  Neutral: ${neutralPct.toFixed(0)}%  |  Best Friends: ${bfPct.toFixed(0)}%`);
}

// --- Test 3: Time progression (how fast do opinions form?) ---
console.log('\n=== TEST 3: Time Progression (8 settlers, 30% encounters) ===\n');
const timePoints = [1, 3, 6, 12, 24, 48, 72];

for (const h of timePoints) {
  const runStats = [];
  for (let r = 0; r < runsPerSize; r++) {
    const settlers = generateSettlers(8);
    const result = simulate(settlers, h, 0.3, false);
    runStats.push(result.stats);
  }

  const avgOf = (fn) => runStats.reduce((s, r) => s + fn(r), 0) / runsPerSize;
  const negPct = avgOf(r => r.negativePct);
  const enemyPct = avgOf(r => r.tiers.enemy / r.total * 100);
  const neutralPct = avgOf(r => r.tiers.neutral / r.total * 100);
  const bfPct = avgOf(r => r.tiers.bestFriend / r.total * 100);
  const avgScore = avgOf(r => r.avg);

  console.log(`  ${String(h).padStart(2)}h: avg=${avgScore >= 0 ? '+' : ''}${avgScore.toFixed(1).padStart(5)}  |  Negative: ${negPct.toFixed(0).padStart(2)}%  |  Enemies: ${enemyPct.toFixed(0).padStart(2)}%  |  Neutral: ${neutralPct.toFixed(0).padStart(2)}%  |  Best Friends: ${bfPct.toFixed(0).padStart(2)}%`);
}

// --- Test 4: Detailed example with one random colony ---
console.log('\n=== TEST 4: Detailed Example Colony (8 settlers, 24h) ===\n');
const exampleSettlers = generateSettlers(8);
console.log('  Settlers:');
printSettlers(exampleSettlers);

const exResult = simulate(exampleSettlers, simHours, encounterChance, true);
console.log(`\n  Results after ${simHours}h:`);
printTiers(exResult.stats.tiers, exResult.stats.total);
console.log(`\n  Avg: ${exResult.stats.avg >= 0 ? '+' : ''}${exResult.stats.avg.toFixed(1)}, Negative: ${exResult.stats.negative}/${exResult.stats.total}`);
printTopBottom(exResult.entries, 5);

// Full scoreboard
console.log('\n  Full scoreboard:');
for (const e of exResult.entries) {
  const barW = 25;
  let bar;
  if (e.score >= 0) {
    const w = Math.min(barW, Math.round(e.score / 4));
    bar = ' '.repeat(barW) + '|' + '\x1b[32m' + '#'.repeat(w) + '\x1b[0m';
  } else {
    const w = Math.min(barW, Math.round(-e.score / 4));
    bar = ' '.repeat(barW - w) + '\x1b[31m' + '#'.repeat(w) + '\x1b[0m' + '|';
  }
  console.log(`    ${e.from.padEnd(12)} -> ${e.to.padEnd(12)} ${e.score >= 0 ? '+' : ''}${e.score.toFixed(1).padStart(6)}  ${bar}`);
}
