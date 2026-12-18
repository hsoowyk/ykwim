# ykwim plugins

ykwim's default plugin repository. The app reads **only** the `default/` folder of this branch:

```
https://raw.githubusercontent.com/hsoowyk/ykwim/plugins/default/index.json
```

(or `github.com/hsoowyk/ykwim/tree/plugins/default` in **Settings → Plugins → Add a repository**).

Publishing a new version of a plugin here is how it reaches the phones: ykwim checks this index
twice a day and offers (or installs, if auto-update is on) every plugin whose `version` went up.
So bump `version` in the plugin's `plugin.json` before packing, or nobody gets the update.

The `index.json` at the root is the old address, kept for app versions from before the move. Its
entries point into `default/`, so those versions update from the same files; the app moves itself
to the new address on its next start.

| Package | What it does |
|---|---|
| `youtube_music.yk.src` ★ | YouTube Music: search, home, explore, radio, artists, albums, streams, sign-in |
| `ykwim_lyrics.yk.fnt` ★ | Word-synced lyrics (Better Lyrics, Unison, lrc.red, Kugou, NetEase), LRCLIB, Genius |
| `spotify_links.yk.src` | Opens Spotify playlist, album and track links (played through YouTube Music) |
| `lastfm.yk.evt` | Scrobbles to Last.fm (your own API key) |
| `deezer.yk.src` | Deezer search and charts (played through YouTube Music) |
| `radio_browser.yk.src` | Thousands of internet radios |
| `listenbrainz.yk.evt` | Scrobbles to ListenBrainz |
| `subsonic.yk.src` | Your own Navidrome / Subsonic server |

★ = pre-selected in the first-run setup.

## Updating

From the main branch: build the native plugins, then `python3 tools/pack_plugins.py <meofishes>/assets/plugins`
and copy `dist/plugins/` over this branch.

## The .yk format

`NAME_SEPARATED_BY_UNDERSCORES.yk.TYPE`: a zip with `plugin.json` at the root (meofishes'
plugin API, plus ykwim's extensions). TYPE is one of the plugin's types: `src`, `fnt`, `evt`,
`ani`, `xtm`, `dep`. Native plugins use `"runtime": "dex"` with an `.apk`/`.dex` entry and a
`class` with `Main(Map host)` and `String call(String method, String paramsJson)`.

The sources of the native plugins are in the main branch (`plugin-youtube/`, `plugin-lyrics/`).
