'use strict';
const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');
const feed = require('../src/feed');

const dir = path.join(__dirname, '../../core/src/test/resources/api');
const load = (n) => JSON.parse(fs.readFileSync(path.join(dir, n), 'utf8'));

test('picks the live Australia match from the ticker', () => {
  const t = load('ticker.json');
  const now = Date.parse('2026-12-18T05:50:00Z');
  const f = feed.pick(t.Fixtures, now);
  assert.ok(f, 'a match is picked');
  const m = feed.matchOf(f, now);
  assert.strictEqual(m.id, 40186);
  assert.strictEqual(m.phase, 'LIVE');
  assert.strictEqual(m.format, 'TEST');
  assert.match(m.sides[0].score + m.sides[1].score, /\d/);
});

test('scorecard gives batters, strike and bowlers', () => {
  const sc = feed.scorecardOf(load('scorecard.json'));
  assert.strictEqual(sc.batters.length, 2);
  assert.ok(sc.batters.some((b) => b.onStrike));
  assert.ok(Object.keys(sc.bowlers).length > 0);
  assert.ok(sc.batters.every((b) => b.name && b.name !== '?'));
});

test('ball feed gives over chips, bowler and shot data when present', () => {
  const c = feed.commentaryOf(load('comments.json'));
  assert.ok(c.previous || c.current.length);
  assert.ok(c.bowlerId > 0);
  const chips = [...(c.previous || []), ...c.current];
  assert.ok(chips.every((b) => ['W', 'X', '6', '4', '0', '1'].includes(b.kind)));
});

test('chase line matches the Android app maths', () => {
  const inns = [{ n: 1, runs: 150, overs: '20' }, { n: 2, runs: 55, overs: '6.0' }];
  assert.strictEqual(feed.matchOf({
    Id: 1, GameType: 'T20', IsLive: true, TotalOvers: 20, HomeTeam: { Id: 1, Name: 'A', ShortName: 'AAA' }, AwayTeam: { Id: 2, Name: 'B', ShortName: 'BBB' },
    Innings: inns.map((i) => ({ InningNumber: i.n, BattingTeamId: i.n, RunsScored: i.runs, NumberOfWicketsFallen: 1, OversBowled: i.overs, CurrentRunRate: 7 })),
  }).chase, 'Need 96 off 84 \u00B7 RRR 6.86');
});

test('BBL beats nothing and Australia beats BBL when both live', () => {
  const mk = (id, comp, home, live) => ({ Id: id, GameType: 'T20', IsLive: live, StartDateTime: '2026-12-19T00:00:00Z', Competition: { Name: comp }, HomeTeam: { Id: home, Name: 'x' }, AwayTeam: { Id: 99, Name: 'y' } });
  const both = [mk(1, 'KFC BBL|16', 105, true), mk(2, 'Series', 23, true)];
  assert.strictEqual(feed.pick(both, Date.now()).Id, 2);
  assert.strictEqual(feed.pick([mk(1, 'KFC BBL|16', 105, true), mk(3, 'x', 5, true)], Date.now()).Id, 1);
  assert.strictEqual(feed.pick([mk(3, 'x', 5, true)], Date.now()), null);
});

test('scoreView emphasises the batting side in a live Test', () => {
  const { scoreView } = require('../src/feed');
  const inns = [{ n: 1, team: 1, runs: 363, wkts: 10 }, { n: 2, team: 2, runs: 384, wkts: 10 }, { n: 3, team: 2, runs: 44, wkts: 1 }];
  const nz = scoreView('TEST', 'LIVE', inns, 2, 2);
  assert.deepStrictEqual(nz, { prior: '1st inns 384', main: '44-1', demoted: false });
  assert.strictEqual(scoreView('TEST', 'LIVE', inns, 1, 2).demoted, true);
  assert.strictEqual(scoreView('T20', 'LIVE', inns, 2, 2).prior, '');
});
