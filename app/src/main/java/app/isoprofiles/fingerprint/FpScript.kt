package app.isoprofiles.fingerprint

import app.isoprofiles.model.FingerprintConfig

/**
 * سكربت يُحقن عند بداية كل مستند. لا نخفي أن الدوال معدّلة (لا toString spoofing).
 * غير مغطى: Workers، toBlob/getImageData/OffscreenCanvas، WebGL، المنطقة الزمنية.
 */
object FpScript {
    fun build(fp: FingerprintConfig): String {
        require(fp.languages.all { l -> l.all { c -> c.isLetter() || c == '-' } })   // منع حقن نص
        val langs = fp.languages.joinToString(",", "[", "]") { "'" + it + "'" }
        val blockRtc = fp.webrtcBlocked
        return """
(function () {
  'use strict';
  var CS = ${fp.canvasSeed.toInt()}, AS = ${fp.audioSeed.toInt()};
  var LANGS = $langs;
  function h(i, s) {
    var x = (i ^ s) | 0;
    x = Math.imul(x ^ (x >>> 16), 2246822507);
    x = Math.imul(x ^ (x >>> 13), 3266489909);
    return (x ^ (x >>> 16)) >>> 0;
  }
  function def(o, k, g) { Object.defineProperty(o, k, { get: g, configurable: true }); }

  def(Navigator.prototype, 'languages', function () { return LANGS.slice(); });
  def(Navigator.prototype, 'language', function () { return LANGS[0]; });

  // Canvas: تشويش ثابت داخل الجلسة (دالة من الموضع والبذرة)
  function noisy(src) {
    try {
      if (!src.width || !src.height) return src;
      var c = document.createElement('canvas'); c.width = src.width; c.height = src.height;
      var x = c.getContext('2d'); x.drawImage(src, 0, 0);
      var d = x.getImageData(0, 0, c.width, c.height), p = d.data;
      for (var i = 0; i < p.length; i += 4) { if (h(i, CS) % 1024 === 0) { p[i] = p[i] ^ 1; } }
      x.putImageData(d, 0, 0);
      return c;
    } catch (e) { return src; }
  }
  var toData = HTMLCanvasElement.prototype.toDataURL;
  HTMLCanvasElement.prototype.toDataURL = function () { return toData.apply(noisy(this), arguments); };

  // Audio: ضوضاء صغيرة جدًا ثابتة داخل الجلسة
  if (window.AnalyserNode) {
    var gf = AnalyserNode.prototype.getFloatFrequencyData;
    AnalyserNode.prototype.getFloatFrequencyData = function (a) {
      gf.call(this, a);
      for (var i = 0; i < a.length; i++) { a[i] += (h(i, AS) % 1000) / 1.0e7; }
    };
  }

  // WebRTC: حجب لمنع تسريب IP عبر STUN
  if ($blockRtc) {
    ['RTCPeerConnection', 'webkitRTCPeerConnection'].forEach(function (n) {
      try { Object.defineProperty(window, n, { value: undefined, configurable: true }); } catch (e) {}
    });
  }
})();
""".trimIndent()
    }
}
