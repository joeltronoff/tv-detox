'use strict';
const { EventEmitter } = require('node:events');
const feed = require('./feed');

const INTERVALS = { ticker: 4000, tickerBreak: 30000, tickerIdle: 60000, comments: 5000, scorecard: 15000 };

/**
 * Three independent loops keep the widget as fresh as the feed allows:
 * ticker 4s (score), ball-by-ball 5s (last ball, shot, over), scorecard 15s (batter/bowler figures).
 */
class Poller extends EventEmitter {
  constructor(fetchJson) {
    super();
    this.fetchJson = fetchJson || (async (p) => {
      const r = await fetch(feed.BASE + p, { headers: { 'user-agent': 'CricketFieldWidget/0.1', accept: 'application/json' } });
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      return r.json();
    });
    this.state = { status: 'starting', match: null, next: null };
    this.detail = {};
    this.stopped = false;
    this.lastOk = 0;
  }

  start() {
    this.loop('ticker', () => this.tickTicker(), () => {
      const m = this.state.match;
      return !m ? INTERVALS.tickerIdle : m.phase === 'LIVE' ? INTERVALS.ticker : INTERVALS.tickerBreak;
    });
    this.loop('comments', () => this.tickComments(), () => INTERVALS.comments);
    this.loop('scorecard', () => this.tickScorecard(), () => INTERVALS.scorecard);
  }

  stop() { this.stopped = true; }

  loop(name, fn, delay) {
    const run = async () => {
      if (this.stopped) return;
      try { await fn(); this.lastOk = Date.now(); } catch (e) { this.error = String(e.message || e); this.publish(); }
      setTimeout(run, delay());
    };
    run();
  }

  async tickTicker() {
    const json = await this.fetchJson('/web/matchticker/fixtures');
    const fixtures = json.Fixtures || [];
    const now = Date.now();
    const f = feed.pick(fixtures, now);
    const next = feed.nextUp(fixtures, now);
    const prevId = this.state.match && this.state.match.id;
    if (!f) {
      this.detail = {};
      this.state = { status: 'idle', match: null, next: next ? feed.matchOf(next, now) : null };
    } else {
      const m = feed.matchOf(f, now);
      if (m.id !== prevId) this.detail = {};
      this.state = { status: m.phase === 'LIVE' ? 'live' : 'break', match: m, next: null };
    }
    this.error = null;
    this.publish();
  }

  async tickComments() {
    const m = this.state.match;
    if (!m || m.phase !== 'LIVE' || !m.innings.length) return;
    const inn = m.innings[m.innings.length - 1].n;
    const json = await this.fetchJson(`/web/views/comments?FixtureId=${m.id}&InningNumber=${inn}&OverLimit=2`);
    this.detail.comments = feed.commentaryOf(json);
    this.publish();
  }

  async tickScorecard() {
    const m = this.state.match;
    if (!m || m.phase !== 'LIVE') return;
    const json = await this.fetchJson(`/web/views/scorecard?FixtureId=${m.id}`);
    this.detail.scorecard = feed.scorecardOf(json);
    this.publish();
  }

  /** Merge everything into one object for the renderer. */
  snapshot() {
    const { match } = this.state;
    const sc = this.detail.scorecard, cm = this.detail.comments;
    let batters = [], bowler = null;
    if (sc) {
      batters = sc.batters;
      const id = (cm && cm.bowlerId) || sc.flaggedBowler;
      bowler = id ? sc.bowlers[id] || null : null;
    }
    return {
      ...this.state, batters, bowler,
      over: cm ? { previous: cm.previous, current: cm.current } : null,
      shot: cm ? cm.shot : null,
      field: cm ? { bowlerType: cm.bowlerType, hand: cm.hand, powerplay: cm.powerplay } : null,
      ballKey: cm ? cm.ballKey : null,
      stale: this.lastOk && Date.now() - this.lastOk > 60000,
      error: this.error || null,
      updatedAt: this.lastOk,
    };
  }

  publish() { this.emit('state', this.snapshot()); }
}

module.exports = { Poller, INTERVALS };
