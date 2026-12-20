'use strict';
// Reads cricket.com.au's public feed (the same one the Android app uses) and shapes it for the widget.

const BASE = 'https://apiv2.cricket.com.au';
const AUS_MEN = 23;

// ---------- selection ----------
function isWomen(f) {
  return !!(f.IsWomensMatch || (f.Competition && f.Competition.IsWomensCompetition) || (f.HomeTeam && f.HomeTeam.IsWomensTeam));
}
function isBbl(f) {
  const n = (f.Competition && f.Competition.Name) || '';
  return /BBL/i.test(n) && !/WBBL/i.test(n);
}
function isAus(f) {
  return (f.HomeTeam && f.HomeTeam.Id === AUS_MEN_ID()) || (f.AwayTeam && f.AwayTeam.Id === AUS_MEN_ID());
}
function AUS_MEN_ID() { return AUS_MEN; }
function relevant(f) { return !isWomen(f) && (isAus(f) || isBbl(f)); }

function phaseOf(f, now) {
  if (f.IsCompleted) return 'COMPLETE';
  if (f.IsLive || String(f.GameStatusId || '').toLowerCase() === 'inplay') return 'LIVE';
  const start = Date.parse(f.StartDateTime || '');
  if (start && start <= now) return 'BREAK';
  return 'UPCOMING';
}

/** Live first, then a match that has started but is paused (stumps, rain). Australia before BBL on ties. */
function pick(fixtures, now = Date.now()) {
  const c = fixtures.filter(relevant);
  const rank = (f) => (isAus(f) ? 0 : 1);
  const by = (p) => c.filter((f) => phaseOf(f, now) === p).sort((a, b) => rank(a) - rank(b) || Date.parse(a.StartDateTime) - Date.parse(b.StartDateTime));
  return by('LIVE')[0] || by('BREAK')[0] || null;
}

/** For the "nothing on" state. */
function nextUp(fixtures, now = Date.now()) {
  return fixtures.filter(relevant).filter((f) => phaseOf(f, now) === 'UPCOMING')
    .sort((a, b) => Date.parse(a.StartDateTime) - Date.parse(b.StartDateTime))[0] || null;
}

// ---------- shaping ----------
function formatOf(f) {
  const g = String(f.GameType || '');
  if (/test/i.test(g)) return 'TEST';
  if (/t20/i.test(g)) return 'T20';
  return 'ODI';
}

function oversToBalls(s) {
  if (!s) return 0;
  const [w, p] = String(s).split('.');
  return (parseInt(w, 10) || 0) * 6 + (parseInt(p, 10) || 0);
}

function teamOf(t) {
  return { id: t.Id, code: t.ShortName || String(t.Name || '').slice(0, 3).toUpperCase(), name: String(t.Name || '').replace(/ Men$/, '') };
}

function inningsList(f) {
  return (f.Innings || []).map((i) => ({
    n: i.InningNumber, team: i.BattingTeamId, runs: i.RunsScored || 0, wkts: i.NumberOfWicketsFallen || 0,
    overs: i.OversBowled || '', rr: i.CurrentRunRate || 0, declared: !!i.IsDeclared,
  })).sort((a, b) => a.n - b.n);
}

function scoreText(fmt, inns, teamId) {
  let list = inns.filter((i) => i.team === teamId);
  if (fmt !== 'TEST') list = list.slice(-1);
  if (!list.length) return '\u2013';
  return list.map((i, k) => {
    const last = k === list.length - 1;
    if (i.wkts >= 10 && fmt === 'TEST') return String(i.runs);
    if (i.declared && !last) return `${i.runs}d`;
    return `${i.runs}-${i.wkts}${i.declared ? 'd' : ''}`;
  }).join(' & ');
}

function oneInnings(fmt, i, last) {
  if (i.wkts >= 10 && fmt === 'TEST') return String(i.runs);
  if (i.declared && !last) return `${i.runs}d`;
  return `${i.runs}-${i.wkts}${i.declared ? 'd' : ''}`;
}

/** In an in-play Test with 2+ innings: the batting side's current innings is the main score, earlier ones a small
 *  prior line, and the other side is demoted. Otherwise unchanged ({prior:'', main: full text, demoted:false}). */
function scoreView(fmt, phase, inns, teamId, battingTeamId) {
  const plain = { prior: '', main: scoreText(fmt, inns, teamId), demoted: false };
  if (fmt !== 'TEST' || phase !== 'LIVE' || battingTeamId == null || inns.length < 2) return plain;
  const mine = inns.filter((i) => i.team === teamId);
  if (!mine.length) return plain;
  if (teamId !== battingTeamId) return { prior: '', main: plain.main, demoted: true };
  const before = mine.slice(0, -1);
  const prior = before.length === 0 ? '' : before.length === 1 ? `1st inns ${oneInnings(fmt, before[0], false)}` : before.map((i) => oneInnings(fmt, i, false)).join(' & ');
  return { prior, main: oneInnings(fmt, mine[mine.length - 1], true), demoted: false };
}

function chaseLine(fmt, totalOvers, inns, live) {
  if (fmt === 'TEST' || !live || inns.length !== 2) return null;
  const target = inns[0].runs + 1;
  const need = target - inns[1].runs;
  const left = totalOvers * 6 - oversToBalls(inns[1].overs);
  if (need <= 0 || left <= 0) return null;
  return `Need ${need} off ${left} \u00B7 RRR ${(need * 6 / left).toFixed(2)}`;
}

function matchOf(f, now = Date.now()) {
  const fmt = formatOf(f);
  const inns = inningsList(f);
  const home = teamOf(f.HomeTeam), away = teamOf(f.AwayTeam);
  const phase = phaseOf(f, now);
  const totalOvers = f.TotalOvers || (fmt === 'T20' ? 20 : fmt === 'ODI' ? 50 : 0);
  const cur = inns.length ? inns[inns.length - 1] : null;
  const title = `${home.name} v ${away.name}` + (fmt === 'TEST' && f.MatchDay ? ` \u00B7 Day ${f.MatchDay}` : '') + (f.Name ? ` \u00B7 ${f.Name}` : '');
  return {
    id: f.Id, title, format: fmt, phase, startMillis: Date.parse(f.StartDateTime || '') || 0,
    status: phase === 'LIVE' ? 'IN PLAY' : String(f.GameStatusId || 'BREAK').replace(/([a-z])([A-Z])/g, '$1 $2').toUpperCase(),
    result: f.ResultText || '', totalOvers, home, away, innings: inns,
    battingTeamId: cur ? cur.team : null,
    sides: [home, away].map((t) => {
      const mine = inns.filter((i) => i.team === t.id);
      const last = mine[mine.length - 1];
      const v = scoreView(fmt, phase, inns, t.id, cur ? cur.team : null);
      return { code: t.code, score: v.main, prior: v.prior, demoted: v.demoted, overs: last ? last.overs : '', rr: last && oversToBalls(last.overs) ? last.rr.toFixed(1) : '', batting: !!cur && cur.team === t.id && phase === 'LIVE' };
    }),
    chase: chaseLine(fmt, totalOvers, inns, phase === 'LIVE'),
  };
}

function shortName(p) {
  const f = String(p.FirstName || '').trim(), l = String(p.LastName || '').trim();
  if (l && f) return `${f[0]} ${l}`;
  return l || String(p.DisplayName || '').trim();
}

/** Batters at the crease and the bowler's figures, from the scorecard (refreshes slower than the ball feed). */
function scorecardOf(json) {
  const names = {};
  (json.Players || []).forEach((p) => { names[p.Id] = shortName(p); });
  const inns = (json.Fixture && json.Fixture.Innings) || [];
  const latest = inns.reduce((a, b) => (!a || b.InningNumber > a.InningNumber ? b : a), null);
  if (!latest) return null;
  const batters = (latest.Batsmen || []).filter((b) => b.IsBatting).map((b) => ({
    id: b.PlayerId, name: names[b.PlayerId] || '?', runs: b.RunsScored || 0, balls: b.BallsFaced || 0, onStrike: !!b.IsOnStrike,
  })).sort((a, b) => Number(b.onStrike) - Number(a.onStrike));
  const bowlers = {};
  let flagged = null;
  (latest.Bowlers || []).forEach((b) => {
    bowlers[b.PlayerId] = { id: b.PlayerId, name: names[b.PlayerId] || '?', wkts: b.WicketsTaken || 0, runs: b.RunsConceded || 0 };
    if (b.IsOnStrike) flagged = b.PlayerId;
  });
  return { inningsNumber: latest.InningNumber, batters, bowlers, flaggedBowler: flagged, names };
}

function ballOf(b) {
  const wide = !!b.IsWide, nb = !!b.IsNoBall;
  const teamRuns = b.TeamRuns !== undefined ? b.TeamRuns : (b.Runs || 0);
  const bat = b.RunsScored || 0;
  let label, kind;
  if (b.IsWicket) { label = 'W'; kind = 'W'; }
  else if (wide) { label = 'wd'; kind = 'X'; }
  else if (nb) { label = 'nb'; kind = 'X'; }
  else if (bat === 6) { label = '6'; kind = '6'; }
  else if (bat === 4) { label = '4'; kind = '4'; }
  else if (teamRuns <= 0) { label = ''; kind = '0'; }
  else { label = String(teamRuns); kind = '1'; }
  return { label, kind, legal: !wide && !nb };
}

/** Overs arrive newest first; balls inside an over too. */
function commentaryOf(json) {
  const overs = (json.Inning && json.Inning.Overs) || [];
  const out = [];
  let newest = null;
  for (const o of overs) {
    const raw = o.Balls || [];
    if (!raw.length) continue;
    if (!newest) newest = raw[0];
    out.push({ number: o.OverNumber, balls: raw.slice().reverse().map(ballOf) });
  }
  out.sort((a, b) => a.number - b.number);
  const last = out[out.length - 1];
  const legal = last ? last.balls.filter((b) => b.legal).length : 0;
  let previous = null, current = [];
  if (last) {
    if (legal >= 6) previous = last.balls;
    else { previous = out.length > 1 ? out[out.length - 2].balls : null; current = last.balls; }
  }
  let shot = null;
  if (newest && newest.ShotAngle !== undefined && !newest.IsWide) {
    const runs = newest.TeamRuns !== undefined ? newest.TeamRuns : (newest.Runs || 0);
    shot = {
      angle: newest.ShotAngle, magnitude: newest.ShotMagnitude || 0, runs, runsOffBat: newest.RunsScored || 0,
      type: String(newest.BattingShotTypeId || '').replace(/([a-z])([A-Z])/g, '$1 $2'), position: newest.FieldingPosition || '',
      wicket: !!newest.IsWicket,
    };
  }
  return {
    previous, current, shot,
    bowlerId: newest ? newest.BowlerPlayerId || null : null,
    bowlerType: newest ? String(newest.BowlingTypeId || '') : '',
    hand: newest ? String(newest.BattingHandId || 'Right') : 'Right',
    powerplay: newest ? !!newest.IsPowerPlay : false,
    ballKey: newest ? newest.Id : null,
  };
}

module.exports = { scoreView, BASE, AUS_MEN, phaseOf, pick, nextUp, relevant, matchOf, scorecardOf, commentaryOf, ballOf, oversToBalls };
