/*
 * Also the script of the frames of other sites (webview_media.js, tvBroPageTargets), which the top one can not see into:
 * players mostly.
 * Finds what the remote goes to next when its arrows jump between the buttons, links and fields of the page
 * (PageTargets.kt). An expression, evaluated in the top frame at each press: a function of the direction (0 left,
 * 1 up, 2 right, 3 down), the cursor (pixels of the view), the size of the view, whether the key is held and the
 * edges of the target the remote is on ([l, t, r, b], pixels of the view, [] when it jumps but is on none, null when the
 * user went inside what is under the cursor with OK), which gives
 *  {k: "to", x, y, l, t, r, b}: the point to click and the edges of the target, pixels of the view;
 *  {k: "scroll"}: nothing near that way, the page was scrolled instead;
 *  {k: "frame"}: the remote is on a frame of another site: the script of that frame was asked (a message with way.id) and
 *   answers itself, over its own channel to the app, in pixels of the view of the top frame; with way.leave (nothing there
 *   that way, or no answer) the search goes on after the frame;
 *  {k: "again"}: (in a frame) the target is out of the screen and scrolls into view: ask again soon;
 *  {k: "free"}: nothing to go to, the cursor moves by itself;
 *  {k: "none"}: nothing that way from the target the remote is on;
 *  {k: "top"}: nothing above it and the page is at its top (a press, not a held key): the bar is there.
 * way: {id, leave} from the app; in a frame also {inner: true, shown: [l, t, r, b]}, the part of it on the screen, and {ox, oy},
 * where it is in the view. Players hide their buttons while the mouse stands still: a press moves it for the page first.
 * With the direction -1 it only looks, before a key is pressed, and scrolls nothing: {near: [the answer of each
 * direction, null where a press has to ask], here: the target the remote is on as it is now, or null}.
 */
(function (dir, viewX, viewY, viewWidth, viewHeight, repeat, bounds, way) {
  'use strict';
  way = way || {};
  var TARGETS = 'a[href],area[href],button,input:not([type=hidden]),select,textarea,summary,video,audio[controls],iframe,' +
    '[role=button],[role=link],[role=tab],[role=menuitem],[role=menuitemradio],[role=menuitemcheckbox],[role=option],' +
    '[role=checkbox],[role=radio],[role=switch],[role=slider],[role=textbox],[role=combobox],[contenteditable=""],' +
    '[contenteditable=true],[onclick],[tabindex]:not([tabindex^="-"])';
  /** The search of the screen for elements that only look clickable (cursor: pointer) stops after this */
  var looks = dir < 0, BUDGET_MS = looks ? 12 : 8;
  var horizontal, forward;
  function face(d) { dir = d; horizontal = d === 0 || d === 2; forward = d >= 2; }
  face(dir);
  var width = window.innerWidth, height = window.innerHeight;
  var vv = window.visualViewport;
  var zoom = viewWidth / (vv ? vv.width : width);
  var panX = vv ? vv.offsetLeft : 0, panY = vv ? vv.offsetTop : 0;
  var x = Math.min(Math.max(viewX / zoom + panX, 0), width - 1);
  var y = Math.min(Math.max(viewY / zoom + panY, 0), height - 1);

  function frameDocument(el) {
    try { return el.contentDocument && el.contentDocument.body ? el.contentDocument : null; } catch (e) { return null; }
  }
  function parentOf(el) {
    return el.parentElement || (el.getRootNode && el.getRootNode().host) || null;
  }
  /** Where the document of the element is in the top one */
  function offsetOf(el) {
    var left = 0, top = 0, win = el.ownerDocument.defaultView;
    while (win && win !== window) {
      var frame = win.frameElement;
      if (!frame) break;
      var r = frame.getBoundingClientRect();
      left += r.left + frame.clientLeft; top += r.top + frame.clientTop;
      win = frame.ownerDocument.defaultView;
    }
    return { left: left, top: top };
  }
  function rectOf(el) {
    var r = el.getBoundingClientRect();
    //a link broken over lines: its first line
    if (el.tagName === 'A') {
      var lines = el.getClientRects();
      if (lines.length > 1 && lines[0].width > 4 && lines[0].height > 4) r = lines[0];
    }
    //a link without a box of its own around a picture
    if ((r.width < 4 || r.height < 4) && el.firstElementChild) r = el.firstElementChild.getBoundingClientRect();
    var o = offsetOf(el);
    return { l: r.left + o.left, t: r.top + o.top, r: r.right + o.left, b: r.bottom + o.top };
  }
  function at(px, py) {
    var doc = document, el = null, left = 0, top = 0;
    for (;;) {
      var hit = doc.elementFromPoint(px - left, py - top);
      while (hit && hit.shadowRoot) {
        var inner = hit.shadowRoot.elementFromPoint(px - left, py - top);
        if (!inner || inner === hit) break;
        hit = inner;
      }
      if (!hit) return el;
      el = hit;
      var next = el.tagName === 'IFRAME' ? frameDocument(el) : null;
      if (!next) return el;
      var r = el.getBoundingClientRect();
      left += r.left + el.clientLeft; top += r.top + el.clientTop;
      doc = next;
    }
  }
  /** The buttons of a player come back when the mouse moves over it */
  function wakePlayer() {
    var film = Array.prototype.some.call(document.querySelectorAll('video'), function (v) {
      var r = v.getBoundingClientRect();
      return r.width > 160 && r.height > 100 && x >= r.left && x <= r.right && y >= r.top && y <= r.bottom;
    });
    var el = film && document.elementFromPoint(x, y);
    if (!el || el.tagName === 'IFRAME') return;
    ['pointermove', 'mousemove'].forEach(function (type) {
      var Type = type === 'pointermove' ? window.PointerEvent : window.MouseEvent;
      if (Type) el.dispatchEvent(new Type(type, { bubbles: true, cancelable: true, composed: true, view: window,
        clientX: x, clientY: y, movementX: 1, movementY: 1, pointerType: 'mouse', pointerId: 1, isPrimary: true }));
    });
  }
  if (!looks) wakePlayer();
  function isInside(el, ancestor) {
    for (; el; el = parentOf(el)) if (el === ancestor) return true;
    return false;
  }
  function visible(el) {
    if (el.disabled || el.getAttribute('aria-disabled') === 'true') return false;
    var s = el.ownerDocument.defaultView.getComputedStyle(el);
    return s.visibility === 'visible' && s.display !== 'none' && s.pointerEvents !== 'none' &&
      (s.opacity !== '0' || el.tagName === 'INPUT');
  }
  var pinnedCache = new Map();
  /**
   * In a header or a bar that stays while the page scrolls; not a dialog, which takes the screen, and not a list with a
   * scroll of its own (the videos next to the player of YouTube), whose rows come into view as those of the page do
   */
  function pinned(el) {
    var way = [], result = false, list = -1;
    for (var e = el; e; e = parentOf(e)) {
      if (pinnedCache.has(e)) { result = pinnedCache.get(e); break; }
      way.push(e);
      var s = getComputedStyle(e), p = s.position;
      if (list < 0 && (s.overflowY === 'auto' || s.overflowY === 'scroll') && e.scrollHeight - e.clientHeight > 40 &&
          e !== document.body && e !== document.documentElement) list = way.length;
      if (p === 'fixed' || p === 'sticky') {
        var r = e.getBoundingClientRect();
        result = r.height < height * 0.4 || (r.width < width * 0.4 && p === 'fixed');
        break;
      }
    }
    way.forEach(function (e, i) { pinnedCache.set(e, result && i >= list); });
    return pinnedCache.get(el);
  }
  /** The nearest thing around the element that scrolls that way */
  function scrollerOf(el) {
    var root = document.scrollingElement || document.documentElement;
    //the page is behind what is in fullscreen
    if (document.fullscreenElement) root = null;
    for (var e = el; e; e = parentOf(e)) {
      if (e === root || e === document.body || e === document.documentElement) break;
      if (e === document.fullscreenElement) return null;
      var room = horizontal ? e.scrollWidth - e.clientWidth : e.scrollHeight - e.clientHeight;
      if (room < 8) continue;
      var s = getComputedStyle(e), flow = horizontal ? s.overflowX : s.overflowY;
      if (flow !== 'auto' && flow !== 'scroll') continue;
      var now = Math.abs(horizontal ? e.scrollLeft : e.scrollTop);
      if (forward ? now < room - 2 : now > 2) return e;
    }
    if (horizontal || !root) return null;
    var pageRoom = root.scrollHeight - height;
    if (getComputedStyle(document.documentElement).overflowY === 'hidden' ||
        getComputedStyle(document.body).overflowY === 'hidden') return null;
    return (forward ? root.scrollTop < pageRoom - 2 : root.scrollTop > 2) ? root : null;
  }

  // What the page has near the screen: one screen before and after it, so the next target can be scrolled to
  var found = [], known = new Set();
  function add(el) {
    if (known.has(el)) return;
    var r = rectOf(el);
    if (r.r - r.l < 5 || r.b - r.t < 5) return;
    if (r.b < -height || r.t > 2 * height || r.r < -width || r.l > 2 * width) return;
    known.add(el);
    if (visible(el)) found.push({ el: el, r: r });
  }
  var roots = new Set();
  function collect(root) {
    if (roots.has(root)) return;
    roots.add(root);
    root.querySelectorAll(TARGETS).forEach(function (el) {
      var doc = el.tagName === 'IFRAME' ? frameDocument(el) : null;
      if (doc) collect(doc); else add(el);
    });
  }
  collect(document);
  // Pages also make buttons of plain elements; what tells them is the hand of the mouse over them. They are looked
  // for at the points of a grid over the screen, as are the shadow trees: walking all the elements of a big page
  // takes too long on a TV. From the middle of the way outwards, while there is time
  var deadline = performance.now() + BUDGET_MS, seen = new Set(), points = [];
  for (var gx = 12; gx < width; gx += 40) for (var gy = 12; gy < height; gy += 32) {
    if (looks) { points.push({ x: gx, y: gy, d: Math.abs(gx - x) + Math.abs(gy - y) }); continue; }
    var ahead = horizontal ? (gx - x) * (forward ? 1 : -1) : (gy - y) * (forward ? 1 : -1);
    if (ahead < -40) continue;
    points.push({ x: gx, y: gy, d: Math.max(0, ahead) + 2 * Math.abs(horizontal ? gy - y : gx - x) });
  }
  points.sort(function (a, b) { return a.d - b.d; });
  for (var i = 0; i < points.length && performance.now() < deadline; i++) {
    var p = at(points[i].x, points[i].y);
    if (!p || seen.has(p)) continue;
    var hand = null;
    for (var e = p; e && !seen.has(e); e = parentOf(e)) {
      seen.add(e);
      if (e.getRootNode && e.getRootNode() instanceof ShadowRoot) collect(e.getRootNode());
      if (known.has(e)) { hand = null; break; }
      if (getComputedStyle(e).cursor === 'pointer') hand = e;
    }
    if (hand) add(hand);
  }
  // One of two that are the same to the eye (a button in a link of its size): the outer. A part of a link or a button
  // that does nothing of its own (its label) is no stop either
  var ACTS = 'a[href],button,input,select,textarea,summary,video,audio,iframe,[role=button],[role=menuitem],[role=tab],' +
    '[role=checkbox],[role=radio],[role=switch],[role=slider],[role=textbox],[role=combobox],[onclick]';
  found = found.filter(function (c) {
    var area = (c.r.r - c.r.l) * (c.r.b - c.r.t), acts = c.el.matches(ACTS);
    for (var e = parentOf(c.el); e; e = parentOf(e)) {
      if (!known.has(e)) continue;
      if (!acts && e.matches('a[href],button')) return false;
      var o = rectOf(e);
      if (area > 0.7 * (o.r - o.l) * (o.b - o.t)) return false;
    }
    return true;
  });

  function onScreen(r) { return r.r > 4 && r.l < width - 4 && r.b > 4 && r.t < height - 4; }
  function clip(r) {
    return { l: Math.max(r.l, 0), t: Math.max(r.t, 0), r: Math.min(r.r, width), b: Math.min(r.b, height) };
  }
  /** A point of the target that a click reaches: something may lie over its middle */
  function pointOf(el, r) {
    var spots = [[0.5, 0.5], [0.5, 0.25], [0.25, 0.5], [0.75, 0.5], [0.5, 0.75], [0.1, 0.5]];
    for (var i = 0; i < spots.length; i++) {
      var px = r.l + (r.r - r.l) * spots[i][0], py = r.t + (r.b - r.t) * spots[i][1];
      var hit = at(px, py);
      if (hit && (isInside(hit, el) || el.tagName === 'INPUT' && hit.tagName === 'LABEL')) return { x: px, y: py };
    }
    return null;
  }
  function result(point, r, el) {
    //in a frame: a target outside of the part of it that shows
    var shown = way.shown;
    if (shown && el && (point.x * zoom < shown[0] || point.x * zoom > shown[2] || point.y * zoom < shown[1] || point.y * zoom > shown[3])) {
      el.scrollIntoView({ block: 'center', inline: 'nearest', behavior: 'instant' });
      return { k: 'again' };
    }
    function vx(v) { return Math.round((v - panX) * zoom); }
    function vy(v) { return Math.round((v - panY) * zoom); }
    return { k: 'to', x: vx(point.x), y: vy(point.y), l: vx(r.l), t: vy(r.t), r: vx(r.r), b: vy(r.b) };
  }

  /** The script in the frame looks there from the same place, in its own pixels (see webview_media.js) */
  function askFrame(frame, r) {
    //where the remote is in it stays the same when it scrolls
    var atX = r.l + frame.clientLeft, atY = r.t + frame.clientTop;
    function inX(v) { return Math.round((v - atX) * zoom); }
    function inY(v) { return Math.round((v - atY) * zoom); }
    //a player that is cut by the edge of the screen comes into view whole, with its buttons
    if (!way.inner && (r.t < 0 || r.b > height) && r.b - r.t <= height && !document.fullscreenElement) {
      frame.scrollIntoView({ block: 'center', inline: 'nearest', behavior: 'instant' });
      r = rectOf(frame);
    }
    var shown = clip(r), left = r.l + frame.clientLeft, top = r.t + frame.clientTop;
    function px(v) { return Math.round((v - left) * zoom); }
    function py(v) { return Math.round((v - top) * zoom); }
    var part = way.shown || [0, 0, viewWidth, viewHeight];
    var message = {
      id: way.id, dir: dir, repeat: repeat, w: frame.clientWidth * zoom, h: frame.clientHeight * zoom, x: inX(x), y: inY(y),
      shown: [Math.max(px(shown.l), px(part[0] / zoom + panX)), Math.max(py(shown.t), py(part[1] / zoom + panY)),
        Math.min(px(shown.r), px(part[2] / zoom + panX)), Math.min(py(shown.b), py(part[3] / zoom + panY))],
      ox: (way.ox || 0) + Math.round((left - panX) * zoom), oy: (way.oy || 0) + Math.round((top - panY) * zoom),
      bounds: bounds && bounds.length ? [inX(near[0]), inY(near[1]), inX(near[2]), inY(near[3])] : bounds
    };
    frame.contentWindow.postMessage('tvbro-targets:' + JSON.stringify(message), '*');
  }

  // Where the remote is: the target it jumped to, whatever the page shows over it since then (a preview, a menu);
  // else the smallest one under the cursor
  var under = at(x, y), from = null, fromArea = Infinity;
  var near = null;
  if (bounds && bounds.length) {
    near = [bounds[0] / zoom + panX, bounds[1] / zoom + panY, bounds[2] / zoom + panX, bounds[3] / zoom + panY];
    var off = 9;
    found.forEach(function (c) {
      var r = clip(c.r);
      var d = Math.max(Math.abs(r.l - near[0]), Math.abs(r.t - near[1]), Math.abs(r.r - near[2]), Math.abs(r.b - near[3]));
      if (d < off) { off = d; from = c; }
    });
  }
  var foreign = under && under.tagName === 'IFRAME' && !frameDocument(under);
  if (foreign) {
    var fr = rectOf(under), shown = clip(fr);
    //a small frame is a button (a share or a captcha box), a player is not; one that is most of the screen has nothing
    //around it to go to
    var most = (shown.r - shown.l) * (shown.b - shown.t) > 0.6 * width * height;
    if (most || (fr.r - fr.l > 160 && fr.b - fr.t > 100)) {
      if (looks) return { near: [null, null, null, null], here: null };
      //at the edge of the screen the cursor can not go out of the frame by itself: the page goes on after it
      var edge = 2 / zoom + 1;
      var atEdge = horizontal ? (forward ? x >= width - edge : x <= edge) : (forward ? y >= height - edge : y <= edge);
      if (!way.leave && way.id && !(atEdge && !bounds)) {
        askFrame(under, fr);
        return { k: 'frame' };
      }
      if (!way.leave && !atEdge) return { k: 'free' };
      from = { el: under, r: fr };
    }
  }
  if (!from) found.forEach(function (c) {
    if (x < c.r.l - 1 || x > c.r.r + 1 || y < c.r.t - 1 || y > c.r.b + 1) return;
    var size = (c.r.r - c.r.l) * (c.r.b - c.r.t);
    if (size < fromArea && isInside(under, c.el)) { from = c; fromArea = size; }
  });
  //a big thing with buttons of its own (a card, a player under its controls): they are reached from its middle
  //(players lay theirs over the video, not into it)
  var film = from && from.el.tagName === 'VIDEO' && clip(from.r);
  var holds = from && found.some(function (c) {
    var over = film && c.r.l >= film.l - 4 && c.r.t >= film.t - 4 && c.r.r <= film.r + 4 && c.r.b <= film.b + 4 && onScreen(c.r);
    return c !== from && (over || isInside(c.el, from.el)) && !(x >= c.r.l && x <= c.r.r && y >= c.r.t && y <= c.r.b);
  });
  var fromPinned = !!under && pinned(from ? from.el : under);

  function go() {
    var f = from && !holds ? from.r : { l: x, t: y, r: x, b: y };
    //the picture and the title of one thing (links to the same page, next to each other) are one stop on the way up and down
    if (!horizontal && from && from.el.href) found.forEach(function (c) {
      var r = c.r;
      if (c === from || c.el.href !== from.el.href || r.r < f.l || r.l > f.r || r.b < f.t - 40 || r.t > f.b + 40) return;
      f = { l: Math.min(f.l, r.l), t: Math.min(f.t, r.t), r: Math.max(f.r, r.r), b: Math.max(f.b, r.b) };
    });
    var scroller = scrollerOf(from ? from.el : under);
    var pageScrolls = !horizontal && !!scroller;

    // How far each one is that way: along it, and three times what it is aside
    var next = [];
    found.forEach(function (c) {
      if (c === from || isInside(from && from.el, c.el)) return;
      var r = c.r, along, aside, size, middle;
      if (horizontal) {
        along = forward ? r.l - f.r : f.l - r.r;
        size = Math.min(r.r - r.l, f.r - f.l);
        aside = Math.max(0, r.t - f.b, f.t - r.b);
        middle = Math.abs((r.t + r.b) - (f.t + f.b)) / 2;
        if (forward ? r.r <= f.r + 1 : r.l >= f.l - 1) return;
      } else {
        along = forward ? r.t - f.b : f.t - r.b;
        size = Math.min(r.b - r.t, f.b - f.t);
        aside = Math.max(0, r.l - f.r, f.l - r.r);
        middle = Math.abs((r.l + r.r) - (f.l + f.r)) / 2;
        if (forward ? r.b <= f.b + 1 : r.t >= f.t - 1) return;
      }
      if (along < -size / 2 - 1) return;
      along = Math.max(0, along);
      //left and right stay in the row
      if (horizontal && (aside > Math.min(along, 60) + 4 || pinned(c.el) !== fromPinned)) return;
      next.push({ el: c.el, r: r, score: along + 3 * aside + middle * 0.5 });
    });
    next.sort(function (a, b) { return a.score - b.score; });

    for (var n = 0, tried = 0; n < next.length && tried < 24; n++) {
      var c = next[n], r = c.r;
      //the header is there at each scroll: the page goes first
      if (pageScrolls && !fromPinned && pinned(c.el)) continue;
      tried++;
      //too far to jump: the user would miss what is between
      if (!horizontal && (forward ? r.t - f.b : f.t - r.b) > height * 0.75 && scroller) {
        if (looks) return null;
        break;
      }
      var margin = horizontal ? 0 : height * 0.12, tall = r.b - r.t > height * 0.6;
      var cut = horizontal ? r.l < 0 || r.r > width : forward ? r.b > height - margin : r.t < margin;
      //a frame that does not scroll by itself: scrolling into view would move the page around it (way.shown does where needed)
      if (way.inner && !scroller) cut = false;
      if (cut && !pinned(c.el) && !(tall && onScreen(r) && Math.min(r.b, height) - Math.max(r.t, 0) > height * 0.4)) {
        if (!onScreen(r) && !scroller && !horizontal) continue;
        if (looks) return null;
        c.el.scrollIntoView({ block: horizontal ? 'nearest' : 'center', inline: horizontal ? 'center' : 'nearest', behavior: 'instant' });
        r = rectOf(c.el);
      }
      if (!onScreen(r)) continue;
      r = clip(r);
      if (r.r - r.l < 4 || r.b - r.t < 4) continue;
      var point = pointOf(c.el, r);
      if (point) return result(point, r, c.el);
    }
    if (scroller) {
      if (looks) return null;
      var by = horizontal ? scroller.clientWidth * 0.6 : Math.min(height, scroller.clientHeight || height) * 0.6;
      if (!forward) by = -by;
      //what comes into view with it: the press goes there and not only nearer
      var lands = !repeat && next.filter(function (c) {
        if (pinned(c.el)) return false;
        var start = horizontal ? c.r.l - by : c.r.t - by, end = horizontal ? c.r.r - by : c.r.b - by;
        return start > 0 && end < (horizontal ? width : height);
      }).slice(0, 12);
      if (lands && lands.length) {
        scroller.scrollBy({ left: horizontal ? by : 0, top: horizontal ? 0 : by, behavior: 'instant' });
        for (var i = 0; i < lands.length; i++) {
          var l = rectOf(lands[i].el), to = onScreen(l) && pointOf(lands[i].el, clip(l));
          if (to) return result(to, clip(l), lands[i].el);
        }
        return { k: 'scroll' };
      }
      scroller.scrollBy({ left: horizontal ? by : 0, top: horizontal ? 0 : by, behavior: repeat ? 'instant' : 'smooth' });
      return { k: 'scroll' };
    }
    if (looks) return null;
    //the remote is on nothing, or on a frame with nothing beyond it: the cursor moves, so it never stands still
    //(in a frame with buttons there is just nothing that way: the page goes on after the frame)
    if (way.inner) return { k: found.some(function (c) {
      return c.el.tagName !== 'VIDEO' && (c.r.r - c.r.l) * (c.r.b - c.r.t) < 0.6 * width * height;
    }) ? 'none' : 'free' };
    if (dir === 1 && !repeat && !document.fullscreenElement && (from || y < 4)) return { k: 'top' };
    return { k: from && (!foreign || way.leave) ? 'none' : 'free' };
  }

  if (!looks) return go();
  var answers = [0, 1, 2, 3].map(function (d) { face(d); return go(); });
  var here = from && onScreen(from.r) && pointOf(from.el, clip(from.r));
  return { near: answers, here: here ? result(here, clip(from.r)) : null };
})
