// Discover: Deezer's public charts, search and artist radios, plus thousands of internet radios
// from radio-browser.info. Deezer gives metadata only: ykwim plays those songs through YouTube
// (matched by artist and title). Radios play straight from the station.
var http = require("http");

function num(v, d) { var n = parseInt(v, 10); return isNaN(n) || n <= 0 ? d : n; }
function on(v) { return v !== false && v !== "false"; }

// ── Deezer ───────────────────────────────────────────────────────────
function deezer(path) {
  var r = http.get("https://api.deezer.com" + path, { timeout: 10000 });
  if (!r.ok || !r.json) throw new Error("Deezer: HTTP " + r.status);
  if (r.json.error) throw new Error("Deezer: " + (r.json.error.message || "error"));
  return r.json.data || [];
}

function dzTrack(t) {
  var al = t.album || {}, ar = t.artist || {};
  return {
    id: "d-" + t.id, title: t.title, artist: ar.name || "", album: al.title || "",
    cover: al.cover_xl || al.cover_big || "", durationSec: t.duration || 0, isrc: t.isrc || "",
    explicit: !!t.explicit_lyrics, extra: { artistId: String(ar.id || "") }
  };
}

// ── Radio Browser ────────────────────────────────────────────────────
function server() {
  var s = String(settings.server || "https://de1.api.radio-browser.info").trim().replace(/\/+$/, "");
  return /^https?:\/\//.test(s) ? s : "https://" + s;
}

function radios(params) {
  params.hidebroken = "true"; params.order = "clickcount"; params.reverse = "true";
  var r = http.get(server() + "/json/stations/search?" + http.encode(params), { timeout: 10000 });
  if (!r.ok || !r.json) throw new Error("Radio Browser: HTTP " + r.status);
  return r.json.map(function (s) {
    return {
      id: "r-" + s.stationuuid, title: String(s.name || "").trim(), artist: s.country || s.countrycode || "",
      album: s.tags || "", cover: s.favicon || "", streamUrl: s.url_resolved || s.url, kind: "radio",
      extra: { codec: s.codec || "", bitrate: String(s.bitrate || "") }
    };
  });
}

// ── both ─────────────────────────────────────────────────────────────
function section(title, f) {
  try { var t = f(); return t.length ? { title: title, tracks: t } : null; }
  catch (e) { console.warn(String(e.message || e)); return null; }
}

function sections(list) { return { sections: list.filter(function (s) { return s; }) }; }

exports.search = function (query) {
  var limit = num(settings.limit, 40);
  return sections([
    on(settings.deezer) ? section("Deezer", function () { return deezer("/search?q=" + encodeURIComponent(query) + "&limit=" + limit).map(dzTrack); }) : null,
    on(settings.radio) ? section("Radios", function () { return radios({ name: query, limit: num(settings.radioLimit, 30) }); }) : null
  ]);
};

exports.home = function () {
  var limit = num(settings.limit, 40);
  var cc = String(settings.country || "BR").trim().toUpperCase();
  return sections([
    on(settings.deezer) ? section("Deezer charts", function () { return deezer("/chart/" + num(settings.chart, 0) + "/tracks?limit=" + limit).map(dzTrack); }) : null,
    on(settings.radio) ? section("Radios in " + cc, function () { return radios({ countrycode: cc, limit: 40 }); }) : null
  ]);
};

exports.recommend = function (t) {
  var id = t && t.extra && t.extra.artistId;
  if (!id) return { tracks: [] };
  return { title: "Artist radio", tracks: deezer("/artist/" + encodeURIComponent(id) + "/radio?limit=25").map(dzTrack) };
};
