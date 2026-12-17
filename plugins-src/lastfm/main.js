var http = require("http");
var crypto = require("crypto");
var storage = require("storage");
var API = "https://ws.audioscrobbler.com/2.0/";
var started = null;

function signed(params) {
  params.api_key = settings.apiKey;
  var keys = Object.keys(params).sort();
  var raw = "";
  for (var i = 0; i < keys.length; i++) raw += keys[i] + params[keys[i]];
  params.api_sig = crypto.md5(raw + settings.apiSecret);
  params.format = "json";
  return Object.keys(params).map(function (k) { return encodeURIComponent(k) + "=" + encodeURIComponent(params[k]); }).join("&");
}

function call(params) {
  var r = http.post(API, signed(params), { contentType: "application/x-www-form-urlencoded" });
  var j = null;
  try { j = JSON.parse(r.body); } catch (e) {}
  if (j && j.error) {
    if (j.error === 9) storage.remove("sk"); // session expired: log in again next time
    throw new Error("Last.fm " + j.error + ": " + j.message);
  }
  return j;
}

function session() {
  if (!settings.apiKey || !settings.apiSecret || !settings.username) return null;
  var key = settings.username + "|" + settings.apiKey;
  var saved = storage.get("sk");
  if (saved && saved.key === key) return saved.sk;
  if (!settings.password) return null;
  var j = call({ method: "auth.getMobileSession", username: settings.username, password: settings.password });
  var sk = j && j.session && j.session.key;
  if (sk) storage.set("sk", { key: key, sk: sk });
  return sk;
}

function base(t) {
  var p = { artist: t.artist, track: t.title };
  if (t.album) p.album = t.album;
  if (t.durationMs) p.duration = String(Math.round(t.durationMs / 1000));
  return p;
}

exports.onEvent = function (name, data) {
  var t = data && data.track;
  if (!t || !t.title || !t.artist) return;
  var sk = session();
  if (!sk) return;
  if (name === "track.start") {
    started = { track: t, at: Math.floor(Date.now() / 1000) };
    var p = base(t); p.method = "track.updateNowPlaying"; p.sk = sk;
    call(p);
  } else if (name === "track.end" && started) {
    // Last.fm rule: longer than 30 s, and played for half of it or 4 minutes.
    var dur = started.track.durationMs || 0;
    var need = Math.min(240000, dur > 0 ? dur / 2 : 240000);
    if ((dur === 0 || dur > 30000) && data.positionMs >= need) {
      var q = base(started.track); q.method = "track.scrobble"; q.timestamp = String(started.at); q.sk = sk;
      call(q);
    }
    started = null;
  }
};
