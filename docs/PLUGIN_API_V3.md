# ykwim plugin API 3 — the new capabilities

API 1 is meofishes' plugin API plus ykwim's extensions (suggest, artist, link, track, account).
API 2 added script logins (`login.script`, `ykwim.done(value)`). API 3 adds the types and
capabilities below. A plugin that needs them sets `"api": 3` in plugin.json.

All calls work the same in every runtime:
- **dex** (native): `call(method, paramsJson)` with the params object shown.
- **script**: `exports.<method>(params)` gets the same params object (one argument), unless a
  line below says otherwise.
- **declarative**: not for these.

Results are JSON. Tracks, collections and artists are the usual shapes (see `PTrack`,
`PCollection`, `PArtist` in `plugins/Model.kt`). Unknown fields are ignored, so plugins may send
more.

## New types

| type | what it is | runtime |
|---|---|---|
| `thm` | theme: palette, font, shapes (asset plugin, `theme` block in plugin.json) | asset |
| `vis` | visualizer presets (asset) or a native renderer | asset / dex |
| `dsp` | audio effect on PCM | dex only |
| `out` | other devices: cast, DLNA, Sonos, Kodi… | script / dex |
| `brn` | AI ("the brain"): chat models | script / dex |
| `pod` | podcasts and audiobooks | script / dex |

## New capabilities

### `explore` (src) — Explore tab
`explore {}` → `{ sections: [Section] }` (the top page: moods grid, charts, new releases, videos)
`explore { id }` → `{ title, sections: [Section] }` (a mood/genre/chart page)

```
Section = { title, kind: "moods"|"tracks"|"collections"|"artists"|"videos",
            tracks?: [PTrack], collections?: [PCollection], artists?: [PArtist],
            moods?: [{ id, title, color?: "#RRGGBB" }], more?: id }
```

### `concerts` (src)
`concerts { artist?: string, lat?: number, lon?: number, radiusKm?: number }`
→ `{ events: [{ artist, title?, venue, city, country?, date: ISO-8601, url?, lat?, lon? }] }`

### `metadata` (fnt) — song info, credits, artist bio
`metadata { track }` → `{ bpm?, key?: "A minor", year?, label?, genres?: [], language?,
  credits?: [{ role, name }], about?: text, aboutUrl?, samples?: [PTrack], covers?: [PTrack] }`
`metadata { artist: { name, id? } }` → `{ bio?, bioUrl?, image?, listeners?, tags?: [],
  similar?: [PArtist], links?: [{ title, url }] }`
Several plugins may answer; the app merges fields in priority order.

### `recognize` (fnt) — "What's playing?" and "Hum to search"
`recognize { audio: base64, format: "wav", sampleRate: 16000, channels: 1, hum: boolean }`
→ `{ track?: PTrack, score?: 0..1 }` (no `track` = not found)

### `translate` (fnt)
`translate { lines: [string], to: "pt", from?: "en" }` → `{ lines: [string] }` (same length)

### `chat` (brn)
`chat { messages: [{ role: "system"|"user"|"assistant"|"tool", content, toolCallId? }],
        tools?: [{ name, description, parameters: JSONSchema }], json?: boolean }`
→ `{ content?: string, toolCalls?: [{ id, name, arguments: object }] }`
The app owns the tools (queue, playlists, search…); the plugin only talks to the model.

### `podcasts` (pod)
- `search { query, filter: "podcasts" }` → `{ collections: [PCollection kind:"podcast"] }`
- `open { collection }` → episodes as tracks: `{ title, cover, description?, tracks: [PTrack + {
  kind: "episode", publishedAt: ISO-8601, description?, chapters?: [{ startMs, title, image? }],
  transcriptUrl? }] }`
- `resolve { track }` → stream as usual.

### `devices` (out)
- `devices {}` → `{ devices: [{ id, name, kind: "cast"|"dlna"|"sonos"|"kodi"|"airplay"|"fcast"|"snapcast" }] }`
- `play { device, url, headers, track, positionMs }` → `{ ok }`
- `control { device, op: "play"|"pause"|"seek"|"stop"|"volume", value? }` → `{ ok, positionMs?, playing? }`

## Video (extension of `resolve`)
`resolve { track, attempt, video: true, maxHeight: 1080 }` may return
`{ url, headers, video: true, audioUrl?, subtitles?: [{ lang, url, format }], chapters?: [...],
   heatmap?: [{ startMs, endMs, value: 0..1 }] }`.
