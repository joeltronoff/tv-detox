# Golf shot-trail feasibility (checked 2026-12-19)

Result: shot-by-shot coordinates ARE available for PGA Tour events from PGA Tour's own website backend
(unofficial, GraphQL, `orchestrator.pgatour.com/graphql`, public key that the website's own JavaScript ships to every browser).

Verified on THE PLAYERS Championship 2026 (R2026011), player 57366, round 1:
- `schedule(tourCode, year)` lists tournaments.
- `leaderboardV2(id)` gives players with position, total, thru, currentRound, tee time.
- `shotDetailsV4Compressed(tournamentId, playerId, round) { id payload }` returns base64+gzip JSON: 18 holes, each with
  par, yardage, score, tee/pin/fairway-centre coordinates, and `strokes[]` with from/to coordinates (normalised x,y on the hole image
  plus raw TOURCast x,y,z), distance, distance remaining and a text description ("260 yds to left bunker, 135 yds to hole").
- Each hole also names pre-rendered hole images ("pickle" assets) the coordinates are relative to.

Not verified: whether strokes appear live while a player is on the course (no event was in play); delay behind play;
which events are covered (majors such as the Masters are said not to publish shot tracking); the key can rotate.
ESPN's free feed (site.api.espn.com) gives hole-by-hole scores and the current hole only: no shot positions.
