# ykwim plugins

ykwim's default plugin repository. The app ships with no music source: on first run it asks
for a repository, and this is the one it offers. Add it by hand in **Settings → Plugins → Add a
repository** with:

```
https://raw.githubusercontent.com/hsoowyk/ykwim/plugins/index.json
```

| Package | What it does |
|---|---|
| `youtube_music.yk.src` ★ | YouTube Music: search, home, radio, artists, albums, streams (NewPipe Extractor + YouTube clients), sign-in |
| `ykwim_lyrics.yk.fnt` ★ | Word-synced lyrics (Better Lyrics, Kugou, NetEase) and LRCLIB |
| `spotify_links.yk.src` | Opens Spotify playlist, album and track links (played through YouTube Music) |
| `lastfm.yk.evt` | Scrobbles to Last.fm (your own API key) |
| `deezer.yk.src` | Deezer search and charts (played through YouTube Music) |
| `radio_browser.yk.src` | Thousands of internet radios |
| `listenbrainz.yk.evt` | Scrobbles to ListenBrainz |
| `subsonic.yk.src` | Your own Navidrome / Subsonic server |

★ = pre-selected in the first-run setup.

## The .yk format

`NAME_SEPARATED_BY_UNDERSCORES.yk.TYPE` — a zip with `plugin.json` at the root (meofishes'
plugin API, plus ykwim's extensions). TYPE is one of the plugin's types: `src`, `fnt`, `evt`,
`ani`, `xtm`, `dep`. Native plugins use `"runtime": "dex"` with an `.apk`/`.dex` entry and a
`class` with `Main(Map host)` and `String call(String method, String paramsJson)`.

The sources of the native plugins are in the main branch (`plugin-youtube/`, `plugin-lyrics/`);
`tools/pack_plugins.py` rebuilds this branch.
