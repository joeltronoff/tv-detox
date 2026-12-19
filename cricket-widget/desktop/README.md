# Cricket Field Widget (Windows)

A transparent, always-on-top desktop widget: birds-eye field, the two batters, the bowler, the last shot, and the score stats.
Men's Australia matches and the BBL only. Data: the same free cricket.com.au feed as the Android app.

- **Show on top of other apps, or on the desktop only** (tray menu > Show).
- **Click-through when locked, draggable when unlocked.** Toggle with `Ctrl+Alt+L` or by clicking the tray icon. Hide/show with `Ctrl+Alt+H`.
- Tray menu: size, line colour (white for dark backgrounds, black for light), start with Windows, reset position.
- Polling: score every 4 s, ball-by-ball every 5 s, batter/bowler figures every 15 s (only while a match is in play).
- Fielder positions are **not** in the feed: fielders are a standard field for the situation (pace/spin/powerplay), mirrored for left-handers.
- Fixed orientation: striker at the north end, bowler runs in from the south. It never flips between overs.

Run from source: `npm install && npm start`. Tests: `npm test`. Windows build: `npm run dist` (CI does this).
