// Reads the public embed page of a Spotify link (no account needed). Tracks carry only
// metadata; ykwim finds them on YouTube with a "match" plugin when they play.
var http = require("http");
var UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0 Safari/537.36";

function parse(url) {
  var m = /open\.spotify\.com\/(?:intl-[a-z-]+\/)?(playlist|album|track)\/([A-Za-z0-9]+)/.exec(url) || /spotify:(playlist|album|track):([A-Za-z0-9]+)/.exec(url);
  return m ? { type: m[1], id: m[2] } : null;
}

function entity(type, id) {
  var r = http.get("https://open.spotify.com/embed/" + type + "/" + id, { headers: { "User-Agent": UA }, timeout: 8000 });
  if (r.status !== 200) throw new Error("Spotify said " + r.status);
  var m = /<script id="__NEXT_DATA__" type="application\/json">([\s\S]*?)<\/script>/.exec(r.body);
  if (!m) throw new Error("Spotify changed its page");
  return JSON.parse(m[1]).props.pageProps.state.data.entity;
}

function clean(s) { return String(s || "").replace(/\u00a0/g, " "); }
function cover(e) {
  var src = (e.coverArt && e.coverArt.sources) || (e.visualIdentity && e.visualIdentity.image) || [];
  var best = "";
  for (var i = 0; i < src.length; i++) best = src[i].url || best;
  return best;
}
function artists(e) {
  if (e.artists && e.artists.length) return e.artists.map(function (a) { return a.name; }).join(", ");
  return clean(e.subtitle);
}

exports.link = function (url) {
  var k = parse(url);
  if (!k) return null;
  var e = entity(k.type, k.id);
  if (k.type === "track") {
    return { track: { id: e.uri || ("spotify:track:" + k.id), title: e.name || e.title, artist: artists(e), durationMs: e.duration || 0, cover: cover(e) } };
  }
  return { collection: { id: k.type + ":" + k.id, kind: k.type === "album" ? "album" : "playlist", title: e.name || e.title, subtitle: clean(e.subtitle), cover: cover(e) } };
};

exports.open = function (c) {
  var parts = String(c.id).split(":");
  var type = parts[0], id = parts[1];
  if (!id) throw new Error("not a Spotify collection");
  var e = entity(type, id);
  var art = cover(e);
  var album = type === "album";
  return {
    title: e.name || e.title,
    subtitle: clean(e.subtitle),
    cover: art,
    tracks: (e.trackList || []).map(function (t) {
      return { id: t.uri, title: t.title, artist: clean(t.subtitle), durationMs: t.duration || 0, album: album ? (e.name || e.title) : "", cover: album ? art : "" };
    })
  };
};
