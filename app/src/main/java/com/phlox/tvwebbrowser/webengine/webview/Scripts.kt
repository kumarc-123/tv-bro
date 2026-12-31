package com.phlox.tvwebbrowser.webengine.webview

object Scripts {
    /**
     * The address of the link or the picture at the point ([x], [y]) of a view [width] pixels wide. Asked of the page at the
     * long press: the element the mouse was over last may be another one (WebView may stop telling pages of the hover
     * after another window was shown over them)
     */
    fun longPress(x: Int, y: Int, width: Int): String = """(function() {
  var vv = window.visualViewport, zoom = $width / (vv ? vv.width : window.innerWidth);
  var px = $x / zoom + (vv ? vv.offsetLeft : 0), py = $y / zoom + (vv ? vv.offsetTop : 0);
  var doc = document, el = null;
  for (;;) {
    var hit = doc.elementFromPoint(px, py);
    while (hit && hit.shadowRoot) {
      var inner = hit.shadowRoot.elementFromPoint(px, py);
      if (!inner || inner === hit) break;
      hit = inner;
    }
    if (!hit) break;
    el = hit;
    var next = null;
    try { next = el.tagName === 'IFRAME' ? el.contentDocument : null; } catch (e) {}
    if (!next) break;
    var r = el.getBoundingClientRect();
    px -= r.left + el.clientLeft; py -= r.top + el.clientTop;
    doc = next;
  }
  if (!el) return null;
  for (var e = el; e; e = e.parentElement || (e.getRootNode && e.getRootNode().host)) {
    if (e.tagName === 'A' && e.href) return String(e.href);
  }
  return el.tagName !== 'IFRAME' && el.src ? String(el.src) : null;
})()"""
}
