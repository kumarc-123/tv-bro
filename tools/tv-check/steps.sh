L=DPAD_LEFT R=DPAD_RIGHT U=DPAD_UP D=DPAD_DOWN OK=DPAD_CENTER
adb shell monkey -p $PKG -c android.intent.category.LEANBACK_LAUNCHER 1 > /dev/null; sleep 12; shot home
open http://10.0.2.2:8099/index.html; shot cards
key $D; shot cards-down; key $R; shot cards-right; key $D; shot cards-down2; key $D $D; shot cards-down4
key BACK; sleep 1; shot bar; key $D; shot tabs; key $D; sleep 1; shot from-tabs; key $D; shot from-tabs-down; key $R; shot from-tabs-right
open https://en.wikipedia.org/wiki/Television 12; key $D; shot wiki-down; key $D $D; shot wiki-down3; key $R; shot wiki-right
open https://www.youtube.com/results?search_query=kannada+news 18; shot yt; key $D; shot yt-down; key $D; shot yt-down2; key $R; shot yt-right; key $OK; sleep 12; shot yt-open; key $D; shot yt-open-down; key $R; shot yt-open-right
open http://10.0.2.2:8099/player.html; key $R; shot player-right; key $D $D; shot player-down
open http://10.0.2.2:8099/side.html; key $R; shot side-right; key $D $D $D $D $D; shot side-down5; key $U $U $U; shot side-up3
