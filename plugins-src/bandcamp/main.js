// Bandcamp: the site's public search API, and the album/track pages, which carry the
// player's data (data-tralbum) with the free mp3-128 stream of each streamable track.
var http = require("http");
var SEARCH = "https://bandcamp.com/api/bcsearch_public_api/1/autocomplete_elastic";
var FILTER = { songs: "t", albums: "a", artists: "b", "": "" };

function unescape(s) {
  return String(s || "").replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&lt;/g, "<").replace(/&gt;/g, ">")
    .replace(/&#(\d+);/g, function (m, n) { return String.fromCharCode(parseInt(n, 10)); })
    .replace(/&#x([0-9a-f]+);/gi, function (m, n) { return String.fromCharCode(parseInt(n, 16)); })
    .replace(/&amp;/g, "&");
}

function albumArt(id, size) { return id ? "https://f4.bcbits.com/img/a" + id + "_" + (size || 5) + ".jpg" : ""; }
function image(id, size) { return id ? "https://f4.bcbits.com/img/" + id + "_" + (size || 10) + ".jpg" : ""; }

function isBandcamp(url) { return /^https:\/\/([a-z0-9-]+\.)*bandcamp\.com(\/|$)/i.test(url); }

exports.search = function (query, params) {
  var filter = FILTER[(params && params.filter) || ""];
  if (filter === undefined) return { tracks: [] };
  var r = http.post(SEARCH, { search_text: query, search_filter: filter, full_page: false, fan_id: null });
  if (!r.ok || !r.json) throw new Error("Bandcamp: HTTP " + r.status);
  var out = { tracks: [], collections: [], artists: [] };
  var list = (r.json.auto && r.json.auto.results) || [];
  for (var i = 0; i < list.length; i++) {
    var x = list[i];
    if (x.type === "t") out.tracks.push({ id: x.item_url_path, title: x.name, artist: x.band_name || "", album: x.album_name || "", cover: albumArt(x.art_id), kind: "song", extra: { url: x.item_url_path } });
    else if (x.type === "a") out.collections.push({ id: x.item_url_path, kind: "album", title: x.name, subtitle: x.band_name || "", cover: albumArt(x.art_id) });
    else if (x.type === "b") out.artists.push({ id: x.item_url_root, name: x.name, cover: image(x.img_id) });
  }
  return out;
};

/** The player data of an album or track page. */
function tralbum(url) {
  if (!isBandcamp(url)) throw new Error("Not a bandcamp.com page (custom artist domains can't be opened)");
  var r = http.get(url, { headers: { "Accept": "text/html" } });
  if (r.status === 404) throw new Error("Bandcamp: not found");
  if (!r.ok) throw new Error("Bandcamp: HTTP " + r.status);
  var m = /data-tralbum="([^"]+)"/.exec(r.body);
  if (!m) throw new Error("Bandcamp: no player on this page");
  var d = JSON.parse(unescape(m[1]));
  var root = /^(https:\/\/[^\/]+)/.exec(r.url || url)[1];
  var emb = /data-embed="([^"]+)"/.exec(r.body);
  var e = emb ? JSON.parse(unescape(emb[1])) : {};
  return { d: d, root: root, band: e.artist || d.artist || "", albumTitle: e.album_title || "" };
}

function tracksOf(t) {
  var d = t.d, cur = d.current || {}, out = [];
  var album = d.item_type === "album" ? cur.title : t.albumTitle;
  var info = d.trackinfo || [];
  for (var i = 0; i < info.length; i++) {
    var x = info[i];
    var url = x.title_link ? t.root + x.title_link : (d.url || "");
    out.push({
      id: url, title: x.title, artist: x.artist || d.artist || t.band, album: album || "",
      durationMs: Math.round((x.duration || 0) * 1000), cover: albumArt(d.art_id), kind: "song",
      extra: { url: url, streamable: x.file && x.file["mp3-128"] ? "true" : "" }
    });
  }
  return out.filter(function (x) { return x.extra.streamable; });
}

exports.open = function (c) {
  var t = tralbum(String(c.id));
  var cur = t.d.current || {};
  return { title: cur.title || c.title, subtitle: t.d.artist || t.band, cover: albumArt(t.d.art_id, 10), description: cur.about || "", tracks: tracksOf(t) };
};

exports.resolve = function (track) {
  if (track.source && track.source !== app.plugin) return null;
  var t = tralbum(String(track.id));
  var info = t.d.trackinfo || [];
  var want = String(track.id).split("/track/")[1];
  for (var i = 0; i < info.length; i++) {
    var x = info[i];
    var ok = info.length === 1 || (x.title_link && x.title_link.split("/track/")[1] === want);
    if (ok && x.file && x.file["mp3-128"]) return { url: x.file["mp3-128"], page: false };
  }
  throw new Error("The artist made this track purchase-only");
};

exports.link = function (url) {
  if (!isBandcamp(url) || url === "https://bandcamp.com" || /^https:\/\/bandcamp\.com\//.test(url)) return null;
  var path = url.split(/[?#]/)[0];
  if (/\/track\//.test(path)) {
    var list = tracksOf(tralbum(path));
    return list.length ? { track: list[0] } : null;
  }
  if (/\/album\//.test(path)) {
    var t = tralbum(path);
    return { collection: { id: path, kind: "album", title: (t.d.current || {}).title || "", subtitle: t.d.artist || t.band, cover: albumArt(t.d.art_id) } };
  }
  var root = /^(https:\/\/[^\/]+)/.exec(path)[1];
  return { artist: { id: root, name: root.replace(/^https:\/\//, "").split(".")[0], cover: "" } };
};

/** An artist's /music page: a grid of albums and singles. */
exports.artist = function (a) {
  var root = String(a.id).replace(/\/+$/, "");
  if (!isBandcamp(root)) throw new Error("Not a bandcamp.com artist");
  var r = http.get(root + "/music", { headers: { "Accept": "text/html" } });
  if (!r.ok) throw new Error("Bandcamp: HTTP " + r.status);
  var body = r.body, cols = [], seen = {};
  var name = (/<p id="band-name-location">\s*<span class="title">([^<]+)</.exec(body) || /<meta property="og:title" content="([^"]+)"/.exec(body) || [])[1];
  var grid = /data-client-items="([^"]+)"/.exec(body);
  if (grid) { // long discographies: the grid is JSON
    var items = JSON.parse(unescape(grid[1]));
    for (var i = 0; i < items.length; i++) {
      var it = items[i], url = it.page_url.indexOf("http") === 0 ? it.page_url : root + it.page_url;
      if (!seen[url]) { seen[url] = 1; cols.push({ id: url, kind: "album", title: it.title, subtitle: it.artist || name || "", cover: albumArt(it.art_id) }); }
    }
  }
  var re = /<a href="((?:https:\/\/[^"]+)?\/(?:album|track)\/[^"?]+)[^"]*"[^>]*>([\s\S]*?)<\/a>/g, m;
  while ((m = re.exec(body))) {
    var href = m[1].indexOf("http") === 0 ? m[1] : root + m[1];
    var inner = m[2];
    var title = /<p class="title">\s*([\s\S]*?)\s*(?:<br|<span|<\/p>)/.exec(inner);
    if (!title || seen[href]) continue;
    seen[href] = 1;
    var img = /<img[^>]+(?:data-original|src)="([^"]+)"/.exec(inner);
    cols.push({ id: href, kind: "album", title: unescape(title[1]).trim(), subtitle: name || "", cover: img && img[1].indexOf("/img/0.gif") < 0 ? img[1].replace(/_\d+\.jpg$/, "_5.jpg") : "" });
  }
  return { name: unescape(name || a.name || ""), cover: a.cover || "", sections: [{ title: "Albums", collections: cols }] };
};
