'use strict';
const fieldEl = document.getElementById('field');
const statsEl = document.getElementById('stats');
let last = null;
function render(state) {
  last = state;
  fieldEl.innerHTML = Draw.fieldSvg(state);
  statsEl.innerHTML = Draw.statsHtml(state) + (state.stale ? '<div class="msg t"><small>Connection lost \u2014 showing the last update</small></div>' : '');
}
window.api.onState(render);
window.api.onSettings((s) => {
  document.body.classList.toggle('unlocked', !s.locked);
  document.body.classList.toggle('black', s.ink === 'black');
});
render({ status: 'starting', match: null, next: null, batters: [], bowler: null });
window.api.ready();
