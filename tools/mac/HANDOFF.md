# Where the work stands (28 December 2026)

Branch `redesign/home`. The user tries the app on a Sony Bravia X80K (Google TV, the WebView app) with its remote only.

Reported on the TV with the build of commit 08ce599:
1. After Down from the tab strip into a page, the cursor shows in the middle and the arrows do not move it.
2. Navigation inside pages is broken more generally.

Found and fixed:
- Where a page gives no target, a tap went to the moving cursor, which starts so slowly that a tap of 100 ms moved it by
  a few pixels. Each press is a step now (`CursorDrawerDelegate.stepBy`).
- In a player in a frame of another site as big as the screen, the cursor stuck at the edge of the screen and what is
  after the frame could not be reached. A press at the edge goes on to the page or scrolls.
- A fixed column with a scroll of its own (the videos next to the player of YouTube) was taken for a pinned header: its
  rows did not come into view (`pinned` in `page_targets.js`).
- A label inside a link was a stop of its own, so Up took three presses for a video.

Checked with `page_targets.js` in a desktop Chromium at the page size of the TV (1200x675), not in the app: YouTube
(search, watch), Wikipedia, BBC, NDTV, DuckDuckGo, GitHub and `tools/tv-check/pages`.

Not checked: the app itself. The emulator image needs about 9 GB unpacked and the Mac had less free, so
`tools/mac/check.sh` did not run. Suspects nobody has looked at in the running app: `VideoModeController.inPage` (a video
as big as the screen takes Left and Right and hides the cursor).

Next: `tools/mac/run.sh tv`, try 1 and 2 with the remote; with 20 GB free `tools/mac/setup.sh`, `run.sh emulator`, `check.sh`.

The app on the TV is signed with the key of the GitHub builds, so an APK built on the Mac does not install over it (and
uninstalling erases its data). Push the branch and install the `tv-apk` of the "Build the redesign" run with `adb install -r`.
