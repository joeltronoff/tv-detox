'use strict';
const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');
const { Poller } = require('../src/poller');

const dir = path.join(__dirname, '../../core/src/test/resources/api');
const load = (n) => JSON.parse(fs.readFileSync(path.join(dir, n), 'utf8'));

test('poller merges ticker, ball feed and scorecard into one state', async () => {
  const realNow = Date.now;
  Date.now = () => Date.parse('2026-12-18T05:50:00Z');
  try {
    const p = new Poller(async (url) => {
      if (url.includes('matchticker')) return load('ticker.json');
      if (url.includes('comments')) return load('comments.json');
      if (url.includes('scorecard')) return load('scorecard.json');
      throw new Error('unexpected ' + url);
    });
    await p.tickTicker();
    await p.tickComments();
    await p.tickScorecard();
    const s = p.snapshot();
    assert.strictEqual(s.status, 'live');
    assert.strictEqual(s.batters.length, 2);
    assert.ok(s.bowler && s.bowler.name);
    assert.ok(s.over && (s.over.previous || s.over.current.length));
    fs.writeFileSync(path.join(__dirname, 'sample-state.json'), JSON.stringify(s, null, 1));
  } finally { Date.now = realNow; }
});
