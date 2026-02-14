#!/usr/bin/env node

/**
 * Analyzes the relationship math to find why everyone likes everyone,
 * then tests fixes and simulates to verify ~50/50 split.
 */

const TRAITS = ['SHY', 'LOUD', 'ROMANTIC', 'GRUMPY', 'KIND', 'STOIC', 'PERFECTIONIST', 'LAZY', 'CHEERFUL'];

const CURRENT_MATRIX = [
  //       SHY   LOUD   ROM   GRUMP  KIND  STOIC  PERF   LAZY  CHEER
  /*SHY*/  [+0.3, -0.5, +0.2, -0.3, +0.4, +0.5, +0.1, +0.2, +0.2],
  /*LOUD*/ [-0.1, +0.4, +0.3, -0.4, +0.3, -0.3, -0.2, +0.1, +0.5],
  /*ROM*/  [+0.1, +0.2, +0.6, -0.2, +0.3, -0.1, +0.0, +0.1, +0.2],
  /*GRUMP*/[-0.1, -0.5, -0.3, -0.7, -0.5, +0.1, -0.3, -0.4, -0.6],
  /*KIND*/ [+0.3, +0.2, +0.3, -0.2, +0.6, +0.2, +0.1, +0.3, +0.4],
  /*STOIC*/[+0.2, -0.2, -0.2, +0.0, +0.2, +0.3, +0.2, +0.1, +0.0],
  /*PERF*/ [+0.1, -0.1, +0.0, -0.2, +0.2, +0.2, +0.4, -0.6, +0.1],
  /*LAZY*/ [+0.1, +0.2, +0.1, -0.2, +0.2, +0.1, -0.3, +0.3, +0.3],
  /*CHEER*/[+0.2, +0.4, +0.3, -0.5, +0.5, +0.1, +0.0, +0.2, +0.5],
];

// ============================================================
// PROBLEM 1: The matrix is overwhelmingly positive
// ============================================================
console.log('=== PROBLEM 1: Trait Matrix Bias ===\n');

let total = 0, pos = 0, neg = 0, zero = 0;
for (let i = 0; i < 9; i++) {
  let rowSum = 0;
  for (let j = 0; j < 9; j++) {
    const v = CURRENT_MATRIX[i][j];
    total += v;
    if (v > 0) pos++;
    else if (v < 0) neg++;
    else zero++;
    rowSum += v;
  }
  console.log(`  ${TRAITS[i].padEnd(15)} row sum: ${rowSum >= 0 ? '+' : ''}${rowSum.toFixed(1)}`);
}
console.log(`\n  Matrix mean: ${(total / 81).toFixed(3)}`);
console.log(`  Positive cells: ${pos}/81, Negative: ${neg}/81, Zero: ${zero}/81`);
console.log(`  -> Only GRUMPY has a negative row sum. Every other trait is net-positive.`);
console.log(`  -> GRUMPY conflicts with KIND and CHEERFUL, so it can't coexist with the`);
console.log(`     two most positive traits. In practice, most settlers are positive-biased.\n`);

// ============================================================
// PROBLEM 2: The delta formula has a massive positive bias
// ============================================================
console.log('=== PROBLEM 2: Delta Formula Bias ===\n');
console.log('  Current formula: delta = 1.5 * (1.0 + personalityMod)');
console.log('  personalityMod is clamped to [-1.5, +1.5]\n');
console.log('  mod = -1.5  ->  delta = 1.5 * (1 + -1.5) = 1.5 * -0.5 = -0.75');
console.log('  mod =  0.0  ->  delta = 1.5 * (1 +  0.0) = 1.5 *  1.0 = +1.50');
console.log('  mod = +1.5  ->  delta = 1.5 * (1 +  1.5) = 1.5 *  2.5 = +3.75');
console.log('\n  Range: [-0.75, +3.75]  -- centered at +1.50, not zero!');
console.log('  Even two settlers with ZERO compatibility still gain +1.5 per interaction.');
console.log('  You need mod < -1.0 for the delta to even go negative, but the matrix');
console.log('  almost never produces values that extreme.\n');

// ============================================================
// PROBLEM 3: Personality clash threshold is rarely hit
// ============================================================
console.log('=== PROBLEM 3: Personality Clash Never Fires ===\n');

// Simulate random settlers and check how often mod < -0.3
const BUDGET = 2.0, MIN_INTENSITY = 0.3, MODIFIER_CLAMP = 1.5;
const CONFLICT_MAP = {
  SHY: ['LOUD'], LOUD: ['SHY'], GRUMPY: ['KIND', 'CHEERFUL'],
  KIND: ['GRUMPY'], CHEERFUL: ['GRUMPY'], PERFECTIONIST: ['LAZY'],
  LAZY: ['PERFECTIONIST'], ROMANTIC: [], STOIC: []
};

function randomTraits(rng) {
  const traitCount = rng() < 0.5 ? 2 : 3;
  const available = [...TRAITS];
  const chosen = [];
  for (let i = 0; i < traitCount && available.length > 0; i++) {
    const idx = Math.floor(rng() * available.length);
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
      intensity = MIN_INTENSITY + rng() * (maxForThis - MIN_INTENSITY);
    }
    intensity = Math.max(MIN_INTENSITY, Math.min(1.0, intensity));
    remaining -= intensity;
    traits.push({ trait: chosen[i], intensity });
  }
  return traits;
}

function getModifier(fromTraits, toTraits, matrix) {
  let mod = 0;
  for (const obs of fromTraits) {
    for (const target of toTraits) {
      const base = matrix[TRAITS.indexOf(obs.trait)][TRAITS.indexOf(target.trait)];
      mod += base * obs.intensity * target.intensity;
    }
  }
  return Math.max(-MODIFIER_CLAMP, Math.min(MODIFIER_CLAMP, mod));
}

// Monte Carlo: generate 10000 random settler pairs
let modSum = 0, modNeg = 0, clashCount = 0;
const modValues = [];
const rng = Math.random;
const N = 10000;

for (let i = 0; i < N; i++) {
  const a = randomTraits(rng);
  const b = randomTraits(rng);
  const mod = getModifier(a, b, CURRENT_MATRIX);
  modValues.push(mod);
  modSum += mod;
  if (mod < 0) modNeg++;
  if (mod < -0.3) clashCount++;
}

modValues.sort((a, b) => a - b);
console.log(`  Monte Carlo: ${N} random settler pairs`);
console.log(`  Mean modifier: ${(modSum / N).toFixed(3)}`);
console.log(`  Negative modifiers: ${modNeg}/${N} (${(modNeg / N * 100).toFixed(1)}%)`);
console.log(`  Clash triggers (mod < -0.3): ${clashCount}/${N} (${(clashCount / N * 100).toFixed(1)}%)`);
console.log(`  5th percentile: ${modValues[Math.floor(N * 0.05)].toFixed(3)}`);
console.log(`  Median: ${modValues[Math.floor(N * 0.5)].toFixed(3)}`);
console.log(`  95th percentile: ${modValues[Math.floor(N * 0.95)].toFixed(3)}`);

// Current formula deltas
const deltaValues = modValues.map(m => 1.5 * (1 + m));
const deltaNeg = deltaValues.filter(d => d < 0).length;
console.log(`\n  With current delta formula (1.5 * (1 + mod)):`);
console.log(`  Negative deltas: ${deltaNeg}/${N} (${(deltaNeg / N * 100).toFixed(1)}%)`);
console.log(`  -> Almost nobody ever loses score from proximity.\n`);

// ============================================================
// FIX: Rebalanced matrix + new formula
// ============================================================
console.log('=== PROPOSED FIX ===\n');
console.log('Two changes needed:\n');
console.log('1. FORMULA: delta = personalityMod * PROXIMITY_SCALE');
console.log('   Remove the "+1" bias. Let personality FULLY determine positive/negative.');
console.log('   Neutral compatibility = zero change (not +1.5!).\n');
console.log('2. MATRIX: Rebalance so mean is ~0 with real dramatic tension.\n');

// New matrix: designed with ~zero mean, thematic sense
// Principles:
//   - Same-trait: mild positive (they "get" each other) EXCEPT competitive ones
//   - Clear friend/foe dynamics beyond just GRUMPY
//   - SHY dislikes LOUD and CHEERFUL (overwhelming), likes STOIC/SHY (quiet)
//   - LOUD dislikes SHY (boring) and STOIC (buzzkill), likes LOUD/CHEERFUL
//   - ROMANTIC is polarizing - some love it, some find it annoying
//   - GRUMPY dislikes almost everyone (stays the same)
//   - KIND is generally liked but finds LAZY and LOUD irritating
//   - STOIC dislikes LOUD, CHEERFUL, ROMANTIC (too much energy)
//   - PERFECTIONIST strongly dislikes LAZY and CHEERFUL (not serious enough)
//   - LAZY dislikes PERFECTIONIST and STOIC (nagging/boring), likes CHEERFUL
//   - CHEERFUL dislikes GRUMPY and STOIC (downers), likes LOUD/CHEERFUL/KIND
const PROPOSED_MATRIX = [
  //       SHY   LOUD   ROM   GRUMP  KIND  STOIC  PERF   LAZY  CHEER
  /*SHY*/  [+0.4, -0.7, +0.0, -0.3, +0.3, +0.6, +0.1, +0.1, -0.4],
  /*LOUD*/ [-0.5, +0.5, +0.3, -0.3, +0.1, -0.6, -0.1, +0.2, +0.6],
  /*ROM*/  [+0.0, +0.2, +0.5, -0.4, +0.3, -0.3, -0.2, +0.0, +0.2],
  /*GRUMP*/[-0.1, -0.5, -0.4, +0.3, -0.5, +0.2, -0.2, -0.3, -0.7],
  /*KIND*/ [+0.3, -0.2, +0.3, -0.3, +0.5, +0.1, +0.2, -0.3, +0.3],
  /*STOIC*/[+0.5, -0.6, -0.4, +0.1, +0.1, +0.4, +0.3, -0.2, -0.4],
  /*PERF*/ [+0.1, -0.2, -0.2, -0.2, +0.2, +0.3, +0.5, -0.7, -0.3],
  /*LAZY*/ [+0.1, +0.3, +0.1, -0.2, +0.1, -0.3, -0.6, +0.4, +0.4],
  /*CHEER*/[-0.2, +0.5, +0.3, -0.7, +0.4, -0.4, -0.2, +0.3, +0.5],
];

console.log('Proposed matrix:');
console.log('        ' + TRAITS.map(t => t.substring(0, 5).padStart(6)).join(''));
let propTotal = 0, propPos = 0, propNeg = 0, propZero = 0;
for (let i = 0; i < 9; i++) {
  let rowStr = TRAITS[i].padEnd(8);
  let rowSum = 0;
  for (let j = 0; j < 9; j++) {
    const v = PROPOSED_MATRIX[i][j];
    propTotal += v;
    if (v > 0) propPos++;
    else if (v < 0) propNeg++;
    else propZero++;
    rowSum += v;
    rowStr += (v >= 0 ? '+' : '') + v.toFixed(1).padStart(5) + ' ';
  }
  rowStr += ` (sum: ${rowSum >= 0 ? '+' : ''}${rowSum.toFixed(1)})`;
  console.log('  ' + rowStr);
}
console.log(`\n  Matrix mean: ${(propTotal / 81).toFixed(3)}`);
console.log(`  Positive cells: ${propPos}/81, Negative: ${propNeg}/81, Zero: ${propZero}/81`);

// Monte Carlo with proposed matrix
let propModSum = 0, propModNeg = 0;
const propModValues = [];
for (let i = 0; i < N; i++) {
  const a = randomTraits(rng);
  const b = randomTraits(rng);
  const mod = getModifier(a, b, PROPOSED_MATRIX);
  propModValues.push(mod);
  propModSum += mod;
  if (mod < 0) propModNeg++;
}
propModValues.sort((a, b) => a - b);

console.log(`\n  Monte Carlo with proposed matrix (${N} pairs):`);
console.log(`  Mean modifier: ${(propModSum / N).toFixed(3)}`);
console.log(`  Negative modifiers: ${propModNeg}/${N} (${(propModNeg / N * 100).toFixed(1)}%)`);
console.log(`  5th percentile: ${propModValues[Math.floor(N * 0.05)].toFixed(3)}`);
console.log(`  Median: ${propModValues[Math.floor(N * 0.5)].toFixed(3)}`);
console.log(`  95th percentile: ${propModValues[Math.floor(N * 0.95)].toFixed(3)}`);

// New formula: delta = mod * scale (no +1 bias)
const SCALE = 2.5; // tuning param
const propDeltaValues = propModValues.map(m => m * SCALE);
const propDeltaNeg = propDeltaValues.filter(d => d < 0).length;
console.log(`\n  With new formula (delta = mod * ${SCALE}):`);
console.log(`  Negative deltas: ${propDeltaNeg}/${N} (${(propDeltaNeg / N * 100).toFixed(1)}%)`);
console.log(`  Delta range: [${propDeltaValues[0].toFixed(2)}, ${propDeltaValues[propDeltaValues.length-1].toFixed(2)}]`);

// ============================================================
// Simulate the proposed system with the dump.json colony
// ============================================================
console.log('\n\n=== SIMULATION: Proposed System with Your Colony ===\n');

const fs = require('fs');
const path = require('path');
const dump = JSON.parse(fs.readFileSync(path.join(__dirname, '..', 'dump.json'), 'utf8'));

const settlers = [];
for (const [id, data] of Object.entries(dump.settlers)) {
  settlers.push({ id: parseInt(id), name: data.name, traits: data.personality });
}

// Show modifiers with new matrix
console.log('Directional modifiers (proposed matrix):');
const modMap = {};
for (const a of settlers) {
  for (const b of settlers) {
    if (a.id === b.id) continue;
    const key = `${a.id}:${b.id}`;
    const mod = getModifier(a.traits, b.traits, PROPOSED_MATRIX);
    modMap[key] = mod;
    const delta = mod * SCALE;
    console.log(`  ${a.name.padEnd(28)} -> ${b.name.padEnd(28)} mod: ${mod >= 0 ? '+' : ''}${mod.toFixed(3)}  delta: ${delta >= 0 ? '+' : ''}${delta.toFixed(2)}`);
  }
}

// Run simulation
const TICK_INTERVAL = 10;
const DECAY_PER_TICK = 0.08;
const PROX_COOLDOWN = 60;
const simHours = 24;
const encounterChance = 0.3;
const totalTicks = simHours * 3600;

const scores = {};
const cooldowns = {};
for (const a of settlers) {
  for (const b of settlers) {
    if (a.id === b.id) continue;
    const key = `${a.id}:${b.id}`;
    scores[key] = 0;
    cooldowns[key] = 0;
  }
}

function clamp(v) { return Math.max(-100, Math.min(100, v)); }

const snapshotInterval = Math.floor(totalTicks / 4);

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

      // A -> B
      const keyAB = `${a.id}:${b.id}`;
      if (tick >= cooldowns[keyAB]) {
        scores[keyAB] = clamp(scores[keyAB] + modMap[keyAB] * SCALE);
        cooldowns[keyAB] = tick + PROX_COOLDOWN;
      }

      // B -> A
      const keyBA = `${b.id}:${a.id}`;
      if (tick >= cooldowns[keyBA]) {
        scores[keyBA] = clamp(scores[keyBA] + modMap[keyBA] * SCALE);
        cooldowns[keyBA] = tick + PROX_COOLDOWN;
      }
    }
  }

  if (tick % snapshotInterval === 0) {
    const hours = (tick / 3600).toFixed(0);
    const entries = [];
    for (const a of settlers) {
      for (const b of settlers) {
        if (a.id === b.id) continue;
        entries.push({ from: a.name, to: b.name, score: scores[`${a.id}:${b.id}`] });
      }
    }
    entries.sort((a, b) => a.score - b.score);
    const negCount = entries.filter(e => e.score < 0).length;
    const allScores = entries.map(e => e.score);
    const avg = allScores.reduce((s, v) => s + v, 0) / allScores.length;
    console.log(`\n  [${hours}h] avg=${avg.toFixed(1)} negative=${negCount}/${entries.length}`);
    console.log('  Worst 5:');
    for (const e of entries.slice(0, 5)) {
      console.log(`    ${e.from.padEnd(28)} -> ${e.to.padEnd(28)} ${e.score >= 0 ? '+' : ''}${e.score.toFixed(1)}`);
    }
    console.log('  Best 5:');
    for (const e of entries.slice(-5).reverse()) {
      console.log(`    ${e.from.padEnd(28)} -> ${e.to.padEnd(28)} ${e.score >= 0 ? '+' : ''}${e.score.toFixed(1)}`);
    }
  }
}

// Final full scoreboard
console.log('\n--- Final Complete Scoreboard (24h) ---');
const allEntries = [];
for (const a of settlers) {
  for (const b of settlers) {
    if (a.id === b.id) continue;
    allEntries.push({ from: a.name, to: b.name, score: scores[`${a.id}:${b.id}`] });
  }
}
allEntries.sort((a, b) => a.score - b.score);
for (const e of allEntries) {
  const s = e.score;
  const barWidth = 20;
  let bar;
  if (s >= 0) {
    bar = ' '.repeat(barWidth) + '|' + '\x1b[32m' + '#'.repeat(Math.min(barWidth, Math.round(s / 5))) + '\x1b[0m';
  } else {
    const neg = Math.min(barWidth, Math.round(-s / 5));
    bar = ' '.repeat(barWidth - neg) + '\x1b[31m' + '#'.repeat(neg) + '\x1b[0m' + '|';
  }
  console.log(`  ${e.from.padEnd(28)} -> ${e.to.padEnd(28)} ${s >= 0 ? '+' : ''}${s.toFixed(1).padStart(6)}  ${bar}`);
}

const negFinal = allEntries.filter(e => e.score < 0).length;
console.log(`\n  Final split: ${negFinal} negative / ${allEntries.length - negFinal} positive out of ${allEntries.length}`);

// ============================================================
// Also test: can PERSONALITY_CLASH be removed entirely?
// ============================================================
console.log('\n=== VERDICT ===\n');
console.log('With the proposed changes (new matrix + new formula), PERSONALITY_CLASH');
console.log('is no longer needed — negative interactions happen naturally from the');
console.log('modifier itself. The clash mechanic was a band-aid for the +1 bias.');
console.log('\nChanges needed in Java:');
console.log('  1. TraitInteractionMatrix.java — new matrix values');
console.log('  2. RelationshipManager.processDirectionalProximity():');
console.log('     - delta = personalityMod * PROXIMITY_SCALE  (remove the +1)');
console.log('     - Remove PERSONALITY_CLASH logic entirely');
console.log('  3. InteractionType.java — remove PERSONALITY_CLASH enum');
console.log('  4. Tune PROXIMITY_SCALE (suggest 2.0-3.0) and DECAY_PER_TICK');
