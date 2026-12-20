// Scrobble: Last.fm and ListenBrainz in one plugin. Each service does nothing until its own
// settings are filled in, so you can use one, the other, or both.
var http = require("http");
var crypto = require("crypto");
var storage = require("storage");
var started = null;

// ── Last.fm ──────────────────────────────────────────────────────────
var LASTFM = "https://ws.audioscrobbler.com/2.0/";

function lfmSigned(params) {
  params.api_key = settings.apiKey;
  var keys = Object.keys(params).sort();
  var raw = "";
  for (var i = 0; i < keys.length; i++) raw += keys[i] + params[keys[i]];
  params.api_sig = crypto.md5(raw + settings.apiSecret);
  params.format = "json";
  return Object.keys(params).map(function (k) { return encodeURIComponent(k) + "=" + encodeURIComponent(params[k]); }).join("&");
}

function lfmCall(params) {
  var r = http.post(LASTFM, lfmSigned(params), { contentType: "application/x-www-form-urlencoded" });
  var j = null;
  try { j = JSON.parse(r.body); } catch (e) {}
  if (j && j.error) {
    if (j.error === 9) storage.remove("sk"); // session expired: log in again next time
    throw new Error("Last.fm " + j.error + ": " + j.message);
  }
  return j;
}

function lfmSession() {
  if (!settings.apiKey || !settings.apiSecret || !settings.username) return null;
  var key = settings.username + "|" + settings.apiKey;
  var saved = storage.get("sk");
  if (saved && saved.key === key) return saved.sk;
  if (!settings.password) return null;
  var j = lfmCall({ method: "auth.getMobileSession", username: settings.username, password: settings.password });
  var sk = j && j.session && j.session.key;
  if (sk) storage.set("sk", { key: key, sk: sk });
  return sk;
}

function lfmBase(t) {
  var p = { artist: t.artist, track: t.title };
  if (t.album) p.album = t.album;
  if (t.durationMs) p.duration = String(Math.round(t.durationMs / 1000));
  return p;
}

function lastfm(kind, t, at) {
  var sk = lfmSession();
  if (!sk) return;
  var p = lfmBase(t); p.sk = sk;
  if (kind === "now") { p.method = "track.updateNowPlaying"; }
  else { p.method = "track.scrobble"; p.timestamp = String(at); }
  lfmCall(p);
}

// ── ListenBrainz ─────────────────────────────────────────────────────
function listenbrainz(kind, t, at) {
  if (!settings.token) return;
  var meta = { artist_name: t.artist, track_name: t.title, additional_info: { media_player: "ykwim", submission_client: "ykwim", submission_client_version: app.version } };
  if (t.album) meta.release_name = t.album;
  if (t.durationMs) meta.additional_info.duration_ms = t.durationMs;
  var payload = { track_metadata: meta };
  if (kind !== "now") payload.listened_at = at;
  var r = http.post("https://api.listenbrainz.org/1/submit-listens",
    { listen_type: kind === "now" ? "playing_now" : "single", payload: [payload] },
    { headers: { Authorization: "Token " + settings.token } });
  if (!r.ok) console.warn("ListenBrainz", r.status, r.body);
}

// ── both ─────────────────────────────────────────────────────────────
function each(kind, t, at) {
  // One service failing must not stop the other.
  try { lastfm(kind, t, at); } catch (e) { console.warn(String(e.message || e)); }
  try { listenbrainz(kind, t, at); } catch (e) { console.warn(String(e.message || e)); }
}

exports.onEvent = function (name, data) {
  var t = data && data.track;
  if (name === "track.start") {
    if (!t || !t.title || !t.artist) { started = null; return; }
    started = { track: t, at: Math.floor(Date.now() / 1000) };
    each("now", t);
  } else if (name === "track.end" && started) {
    // The rule both services use: longer than 30 s, played for half of it or 4 minutes.
    var dur = started.track.durationMs || 0;
    var need = Math.min(240000, dur > 0 ? dur / 2 : 240000);
    if ((dur === 0 || dur > 30000) && data.positionMs >= need) each("scrobble", started.track, started.at);
    started = null;
  }
};
