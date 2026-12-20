'use strict';
// Pure drawing helpers (no Electron), so they can be tested in a normal browser.
(function (root) {
  const W = 360, CX = 180, CY = 160, R = 148, HALF = 22;

  // Fixed view: the striker is always at the NORTH end and the bowler runs in from the SOUTH, so the field
  // never flips between overs. Angles follow the feed (0 = straight behind the batter, 180 = straight at the
  // bowler, clockwise as seen from above with the bowler at the top). Rotating that view 180 degrees gives:
  const toXY = (a, r) => [CX + Math.sin(rad(a)) * R * r, CY - Math.cos(rad(a)) * R * r];
  const rad = (d) => d * Math.PI / 180;

  // Standard fields for a right-hander as [angle, radius fraction]. Left-handers are mirrored.
  const FIELDS = {
    pace: [[335, .13], [325, .16], [305, .22], [265, .42], [232, .58], [200, .52], [160, .52], [125, .58], [40, .9]],
    spin: [[75, .12], [335, .13], [265, .45], [230, .6], [195, .93], [165, .93], [125, .93], [90, .62], [245, .93]],
    powerplay: [[335, .13], [270, .4], [235, .5], [200, .5], [160, .5], [125, .5], [95, .55], [315, .9], [40, .9]],
    deep: [[270, .9], [235, .9], [195, .93], [165, .93], [125, .9], [95, .9], [40, .9], [315, .9], [200, .38]],
  };

  function fieldKind(state) {
    const m = state.match, f = state.field || {};
    const spin = /spin|orthodox|chinaman|googly|wrist|legbreak|offbreak/i.test(f.bowlerType || '');
    if (m && m.format === 'TEST') return spin ? 'spin' : 'pace';
    if (m && m.format === 'T20' && f.powerplay) return 'powerplay';
    if (m && m.format === 'ODI' && f.powerplay) return 'powerplay';
    return 'deep';
  }

  function esc(s) { return String(s).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c])); }

  function fieldSvg(state) {
    const live = state.match && state.match.phase === 'LIVE';
    let s = `<svg width="${W}" height="${CY + R + 8}" viewBox="0 0 ${W} ${CY + R + 8}">`;
    s += `<circle class="ln" cx="${CX}" cy="${CY}" r="${R}"/>`;
    s += `<rect class="ln thin" x="${CX - 5}" y="${CY - HALF}" width="10" height="${HALF * 2}" rx="1"/>`;
    s += `<line class="ln thin" x1="${CX - 9}" x2="${CX + 9}" y1="${CY - HALF}" y2="${CY - HALF}"/><line class="ln thin" x1="${CX - 9}" x2="${CX + 9}" y1="${CY + HALF}" y2="${CY + HALF}"/>`;
    if (!live) return s + '</svg>';

    const left = state.field && /left/i.test(state.field.hand || '');
    const mirror = (a) => (left ? (360 - a) % 360 : a);
    // fielders (template) and keeper (north of the striker)
    FIELDS[fieldKind(state)].forEach(([a, r]) => { const [x, y] = toXY(mirror(a), r); s += `<circle class="fd" cx="${x.toFixed(1)}" cy="${y.toFixed(1)}" r="4.2"/>`; });
    s += `<circle class="wk" cx="${CX}" cy="${CY - HALF - 14}" r="4.4"/>`;

    // last shot, from the striker
    const sy = CY - HALF;
    if (state.shot && state.shot.magnitude > 0) {
      // The feed gives angle and distance (percent of the way to the rope) measured from the batter.
      const mag = Math.min(1.02, state.shot.magnitude / 100);
      const sx0 = CX, sy0 = sy;
      const ex = sx0 + Math.sin(rad(state.shot.angle)) * R * mag;
      const ey = sy0 - Math.cos(rad(state.shot.angle)) * R * mag;
      const word = state.shot.wicket ? 'Out' : state.shot.runs === 0 ? 'no run' : state.shot.runs === 1 ? '1 run' : `${state.shot.runs} runs`;
      s += `<path class="trace" key="${state.ballKey}" d="M${sx0} ${sy0} L${ex.toFixed(1)} ${ey.toFixed(1)}"/><circle cx="${ex.toFixed(1)}" cy="${ey.toFixed(1)}" r="3" fill="#3fc45a"/>`;
      const lx = Math.max(70, Math.min(W - 70, ex)), ly = ey < 24 ? ey + 18 : ey - 9;
      s += `<text class="lab" x="${lx.toFixed(1)}" y="${ly.toFixed(1)}" text-anchor="middle">${esc(state.shot.type ? state.shot.type + ' \u00B7 ' : '')}${word}</text>`;
    }

    // batters: striker at the north end, non-striker at the south end; bowler runs in from the south
    const striker = state.batters.find((b) => b.onStrike) || state.batters[0];
    const non = state.batters.find((b) => b !== striker);
    if (striker) s += `<circle class="bat" cx="${CX}" cy="${CY - HALF}" r="6.2"/><text class="lab" x="${CX + 12}" y="${CY - HALF + 4}">${esc(striker.name)} *</text>`;
    if (non) s += `<circle class="bat" cx="${CX}" cy="${CY + HALF}" r="4.8" opacity=".9"/><text class="lab" x="${CX + 12}" y="${CY + HALF + 4}">${esc(non.name)}</text>`;
    if (state.bowler) s += `<circle class="bowl" cx="${CX + 9}" cy="${CY + HALF + 24}" r="6"/><text class="lab" x="${CX + 20}" y="${CY + HALF + 28}">${esc(state.bowler.name)}</text>`;
    return s + '</svg>';
  }

  const chip = (b) => `<div class="c k${b.kind}">${b.kind === '0' ? '\u2022' : esc(b.label)}</div>`;

  function chips(over) {
    if (!over) return '';
    const prev = over.previous || [], cur = over.current || [];
    const remaining = Math.max(0, 6 - cur.filter((b) => b.legal).length);
    let h = prev.map(chip).join('');
    if (prev.length) h += '<div class="c gap"></div>';
    h += cur.map(chip).join('');
    h += '<div class="c empty"></div>'.repeat(remaining);
    return `<div class="chips">${h}</div>`;
  }

  function statsHtml(state) {
    const m = state.match;
    if (!m) {
      const n = state.next;
      const when = n && n.startMillis ? new Date(n.startMillis).toLocaleString([], { weekday: 'short', day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' }) : '';
      return `<div class="msg t">No match in play${n ? `<small>Next: ${esc(n.title)}${when ? '<br>' + esc(when) : ''}</small>` : '<small>Waiting for the next Australia or BBL match</small>'}</div>`;
    }
    const sides = m.sides.map((x) => `<div class="sc t ${x.score === '\u2013' || x.demoted ? 'dim' : ''} ${x.demoted ? 'demoted' : ''}">${esc(x.code)} ${x.prior ? `<small class="pr">${esc(x.prior)}</small>` : ''}${esc(x.score)}<span>${x.overs ? esc(x.overs) + ' ov' : ''}${x.rr ? ' \u00B7 RR ' + esc(x.rr) : ''}${x.batting ? ' \u00B7 batting' : ''}</span></div>`).join('');
    let h = `<div class="hd t"><div>${esc(m.title)}</div><small>${esc(m.status)}</small></div>${sides}`;
    if (m.phase === 'LIVE') {
      const bt = state.batters.map((b) => `<b>${esc(b.name)}</b> ${b.runs} (${b.balls})${b.onStrike ? '*' : ''}`).join(' \u00B7 ');
      h += `<div class="line t"><span>${bt || '&nbsp;'}</span><span>${state.bowler ? `<b>${esc(state.bowler.name)}</b> ${state.bowler.wkts}/${state.bowler.runs}` : ''}</span></div>`;
      if (m.chase) h += `<div class="line t"><span>${esc(m.chase)}</span></div>`;
      else if (m.result) h += `<div class="line t"><span>${esc(m.result)}</span></div>`;
      h += chips(state.over);
    } else if (m.result) {
      h += `<div class="line t"><span>${esc(m.result)}</span></div>`;
    }
    return h;
  }

  const api = { fieldSvg, statsHtml, FIELDS, fieldKind };
  if (typeof module !== 'undefined') module.exports = api; else root.Draw = api;
})(typeof window !== 'undefined' ? window : globalThis);
