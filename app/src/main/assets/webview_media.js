// WebView: starts the scripts of the frame (media_controls.js, page_videos.js, run before this one) with the
// tvBroMedia object the app adds to every frame (WebViewMediaControls). Without that object (old WebViews) it
// runs in the main frame only, and the app calls tvBroMediaCommand itself.
(function() {
    if (window.tvBroMediaCommand) return;
    var channel = window.tvBroMedia;
    var send = channel ? function(message) { channel.postMessage(message); } : null;
    // WebView runs no scripts in frames of about:blank and about:srcdoc: these take the media of such frames inside
    window.tvBroMediaCommand = tvBroWatchMedia(send, !!channel);
    if (!channel) return;
    channel.onmessage = function(e) {
        window.tvBroMediaCommand(e.data);
    };
    tvBroWatchPageVideos(send, true);
    if (window.parent !== window) tvBroAnswerTargets(send);
})();

// The arrows of the remote in a frame of another site (page_targets.js asks from the frame above with a message, this
// frame answers to the app over its channel): {targets: the id of the question, answer: that of page_targets.js}
function tvBroAnswerTargets(send) {
    var MARK = 'tvbro-targets:';
    window.addEventListener('message', function(e) {
        if (typeof e.data != 'string' || e.data.indexOf(MARK) != 0) return;
        // for the scripts of the app, not for the page
        e.stopImmediatePropagation();
        if (e.source !== window.parent) return;
        var q;
        try { q = JSON.parse(e.data.substring(MARK.length)); } catch (error) { return; }
        function look() {
            try {
                return tvBroPageTargets(q.dir, q.x, q.y, q.w, q.h, q.repeat, q.bounds,
                    {id: q.id, inner: true, shown: q.shown, ox: q.ox, oy: q.oy});
            } catch (error) {
                return {k: 'free'};
            }
        }
        function answer(a) {
            if (a.k == 'frame') return; // a frame inside this one answers
            if (a.k == 'to') {
                a.x += q.ox; a.l += q.ox; a.r += q.ox;
                a.y += q.oy; a.t += q.oy; a.b += q.oy;
            }
            send(JSON.stringify({targets: q.id, answer: a}));
        }
        var first = look();
        // a player whose buttons only come now that the mouse moved
        if (first.k == 'free' && document.querySelector('video')) setTimeout(function() { answer(look()); }, 150);
        else answer(first);
    }, true);
}
