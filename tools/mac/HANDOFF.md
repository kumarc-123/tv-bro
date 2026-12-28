# Where the work stands (28 December 2026)

Branch `redesign/home`. The user tries the app on a Sony Bravia X80K (Google TV, the WebView app) with its remote only.

Open, reported on the TV with the build of commit 08ce599:
1. After Down from the tab strip into a page, the cursor shows in the middle and the arrows do not move it.
2. Navigation inside pages is broken more generally.

Found so far: `page_targets.js` answered `none` where the remote was on no target and nothing was that way, and on
pages that are mostly a frame of another site (players); the cursor then only showed. Commit 3639b74 makes the arrows
move the cursor there, and makes buttons inside a big target (a card, a player) reachable again. That build compiles
and passes the unit tests, but nobody has seen it run. Not known: whether it covers all of 2.

Suspects for the rest of 2, all new in d756123:
- `VideoModeController.inPage`: a video as big as the screen takes Left and Right and hides the cursor
- the page zoom of 80% on TVs (`PageZoom.TV_DEFAULT`)
- looking ahead after a jump (`TargetNavigator.lookAround`, `Surroundings`)

Next: `tools/mac/run.sh emulator`, `tools/mac/check.sh`, look at the pictures, fix, then `tools/mac/run.sh tv`.
