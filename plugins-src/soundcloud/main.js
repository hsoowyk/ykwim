// SoundCloud through api-v2, the API its own web player uses, with the web player's public
// client id. Only what SoundCloud streams for free: no Go+ full tracks, no encrypted streams.
var http = require("http");
var storage = require("storage");
var API = "https://api-v2.soundcloud.com";
var UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0 Safari/537.36";

function limit() { return Math.max(5, Math.min(100, parseInt(settings.limit, 10) || 30)); }
function previews() { return String(settings.previews) === "true"; }

/** The client id from soundcloud.com's scripts (the last bundles hold it), cached for a day. */
function scrapeId() {
  var page = http.get("https://soundcloud.com/", { headers: { "User-Agent": UA }, timeout: 6000 });
  var re = /<script crossorigin src="(https:\/\/a-v2\.sndcdn\.com\/assets\/[^"]+\.js)"/g, m, urls = [];
  while ((m = re.exec(page.body))) urls.push(m[1]);
  for (var i = urls.length - 1; i >= 0 && i >= urls.length - 6; i--) {
    var js = http.get(urls[i], { headers: { "User-Agent": UA }, timeout: 5000 }).body;
    var id = /client_id\s*[:=]\s*"([A-Za-z0-9]{32})"/.exec(js) || /[?&]client_id=([A-Za-z0-9]{32})/.exec(js);
    if (id) { storage.set("cid", { id: id[1], at: Date.now() }); return id[1]; }
  }
  throw new Error("SoundCloud: could not find a client id (the site changed?)");
}

function clientId(fresh) {
  if (settings.clientId) return settings.clientId;
  var c = storage.get("cid");
  if (!fresh && c && c.id && Date.now() - c.at < 86400000) return c.id;
  return scrapeId();
}

function api(path, query, retried) {
  var q = query || {};
  q.client_id = clientId(retried);
  var url = path.indexOf("http") === 0 ? path : API + path;
  var r = http.get(url, { query: q, headers: { "User-Agent": UA, "Accept": "application/json" } });
  if ((r.status === 401 || r.status === 403) && !retried && !settings.clientId) return api(path, query, true);
  if (r.status === 404) throw new Error("SoundCloud: not found");
  if (!r.ok || !r.json) throw new Error("SoundCloud: HTTP " + r.status);
  return r.json;
}

function art(u, fallback) {
  u = u || fallback || "";
  return u.replace(/-(large|t\d+x\d+|small|badge|tiny|mini|crop)\.(jpg|png)/, "-t500x500.$2");
}

function playable(t) {
  if (!t || t.kind !== "track" || !t.title) return false;
  if (t.policy === "BLOCK") return false;
  return previews() || t.policy !== "SNIP";
}

function track(t) {
  var user = t.user || {};
  var pm = t.publisher_metadata || {};
  return {
    id: String(t.id), title: t.title, artist: pm.artist || user.username || "",
    album: pm.album_title || "", durationMs: t.policy === "SNIP" ? 30000 : (t.full_duration || t.duration || 0),
    cover: art(t.artwork_url, user.avatar_url), isrc: pm.isrc || "", kind: "song",
    extra: { url: t.permalink_url || "", userId: String(user.id || ""), preview: t.policy === "SNIP" ? "true" : "" }
  };
}

function tracks(list) {
  var out = [];
  for (var i = 0; i < (list || []).length; i++) if (playable(list[i])) out.push(track(list[i]));
  return out;
}

function collection(p) {
  var album = p.is_album || p.set_type === "album" || p.set_type === "ep" || p.set_type === "single";
  var cover = p.artwork_url || (p.tracks && p.tracks[0] && p.tracks[0].artwork_url) || (p.user && p.user.avatar_url);
  return { id: "pl:" + p.id, kind: album ? "album" : "playlist", title: p.title,
           subtitle: (p.user && p.user.username) || "", cover: art(cover), count: p.track_count };
}

function artist(u) {
  return { id: "u:" + u.id, name: u.username, cover: art(u.avatar_url) };
}

function offsetOf(next) {
  var m = /[?&]offset=([^&]+)/.exec(next || "");
  return m ? decodeURIComponent(m[1]) : "";
}

function split(items) {
  var out = { tracks: [], collections: [], artists: [] };
  for (var i = 0; i < items.length; i++) {
    var x = items[i];
    if (x.kind === "track") { if (playable(x)) out.tracks.push(track(x)); }
    else if (x.kind === "playlist" || x.kind === "system-playlist") out.collections.push(collection(x));
    else if (x.kind === "user") out.artists.push(artist(x));
  }
  return out;
}

var SEARCH = { songs: "/search/tracks", albums: "/search/albums", playlists: "/search/playlists_without_albums", artists: "/search/users" };

exports.search = function (query, params) {
  params = params || {};
  var path = SEARCH[params.filter] || "/search";
  if (params.filter === "videos") return { tracks: [] };
  var q = { q: query, limit: limit(), linked_partitioning: 1 };
  if (params.page) q.offset = params.page;
  var r = api(path, q);
  var out = split(r.collection || []);
  out.next = offsetOf(r.next_href);
  return out;
};

exports.suggest = function (query) {
  var r = api("/search/queries", { q: query, limit: 6 });
  return (r.collection || []).map(function (x) { return x.output; });
};

exports.recommend = function (t) {
  if (t.source !== app.plugin) return { tracks: [] };
  return { tracks: tracks(api("/tracks/" + t.id + "/related", { limit: 25 }).collection) };
};

/** Playlists list the first few tracks in full and the rest as bare ids. */
function fill(list) {
  var missing = [], byId = {};
  for (var i = 0; i < list.length; i++) if (!list[i].title) missing.push(list[i].id);
  for (var j = 0; j < missing.length; j += 50) {
    var got = api("/tracks", { ids: missing.slice(j, j + 50).join(",") });
    for (var k = 0; k < got.length; k++) byId[got[k].id] = got[k];
  }
  return list.map(function (t) { return t.title ? t : (byId[t.id] || t); });
}

exports.open = function (c, params) {
  var id = String(c.id), page = (params && params.page) || "";
  if (id.indexOf("u:") === 0) {
    var q = { limit: 50, linked_partitioning: 1 };
    if (page) q.offset = page;
    var r = api("/users/" + id.slice(2) + "/tracks", q);
    return { title: c.title, tracks: tracks(r.collection), next: offsetOf(r.next_href) };
  }
  var p = api("/playlists/" + id.replace(/^pl:/, ""), { representation: "full" });
  var col = collection(p);
  return { title: p.title, subtitle: col.subtitle, cover: col.cover, description: p.description || "", tracks: tracks(fill(p.tracks || [])) };
};

exports.artist = function (a) {
  var id = String(a.id).replace(/^u:/, "");
  var u = api("/users/" + id);
  var top = api("/users/" + id + "/toptracks", { limit: 20 });
  var albums = api("/users/" + id + "/albums", { limit: 20 });
  var lists = api("/users/" + id + "/playlists_without_albums", { limit: 20 });
  return {
    name: u.username, cover: art(u.avatar_url), banner: (u.visuals && u.visuals.visuals && u.visuals.visuals[0] && u.visuals.visuals[0].visual_url) || "",
    description: u.description || "", subscribers: u.followers_count || 0,
    tracks: tracks(top.collection),
    sections: [
      { title: "Albums", collections: (albums.collection || []).map(collection) },
      { title: "Playlists", collections: (lists.collection || []).map(collection) },
      { title: "All tracks", collections: [{ id: "u:" + id, kind: "playlist", title: u.username + " · all tracks", cover: art(u.avatar_url) }] }
    ]
  };
};

exports.link = function (url) {
  if (!/(^|\/\/|\.)soundcloud\.com\//.test(url)) return null;
  var r = api("/resolve", { url: url.replace("m.soundcloud.com", "soundcloud.com") });
  if (r.kind === "track") return playable(r) ? { track: track(r) } : null;
  if (r.kind === "playlist") return { collection: collection(r) };
  if (r.kind === "user") return { artist: artist(r) };
  return null;
};

/** Best free stream: progressive MP3 first, then HLS (MP3, then AAC). Never encrypted ones. */
function rank(tc) {
  var f = tc.format || {};
  if (tc.snipped && !previews()) return -1;
  if (f.protocol === "progressive") return 3;
  if (f.protocol === "hls" && /mpeg$/.test(f.mime_type || "")) return 2;
  if (f.protocol === "hls") return 1;
  return -1; // ctr-/cbc-encrypted-hls: DRM, not for us
}

exports.resolve = function (t) {
  if (t.source && t.source !== app.plugin) return null;
  var full = api("/tracks/" + t.id);
  if (!playable(full)) throw new Error("SoundCloud only plays this for Go+ subscribers");
  var list = ((full.media && full.media.transcodings) || []).filter(function (x) { return rank(x) >= 0; });
  list.sort(function (a, b) { return rank(b) - rank(a); });
  for (var i = 0; i < list.length; i++) {
    var q = {};
    if (full.track_authorization) q.track_authorization = full.track_authorization;
    try {
      var r = api(list[i].url, q);
      if (r && r.url) return { url: r.url, page: false, expiresAt: Date.now() + 20 * 60000 };
    } catch (e) { /* this format is gone: try the next */ }
  }
  throw new Error("SoundCloud has no free stream for this track");
};
