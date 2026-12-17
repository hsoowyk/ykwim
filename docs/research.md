# ykwim — what 22 open-source YouTube Music clients do, and what ykwim does about it

Surveyed (README + feature lists, December 2026): **Metrolist, InnerTune, OuterTune, SimpMusic,
Harmony Music, RiMusic, Kreate, ViMusic, Namida, Gyawun, Echo Music, Flow, ViVi Music, LastWave,
Prism, InterTune, SpMp, th-ch/youtube-music (desktop), Muzza, YumaPlayer, ArchiveTune, Spotube** —
plus **meofishes** (hsoowyk), the model for ykwim's plugin system.

## 1. What (almost) everyone has — the baseline

| Feature | How common | ykwim |
|---|---|---|
| Ad-free, background playback, notification/lock-screen controls | all | ✅ |
| Search songs / videos / albums / artists / playlists | all | ✅ (filters → added) |
| Cache while playing + downloads | all | ✅ |
| Synced lyrics (LRCLIB/KuGou at least) | ~20/22 | ✅ word-synced, 4 sources |
| Sleep timer | ~20/22 | ✅ (time / end of song) |
| Skip silence, normalization, tempo/pitch | ~18/22 | ✅ |
| Google login + library sync, Quick picks | ~17/22 | ✅ |
| Android Auto | ~15/22 | ➕ planned |
| Dynamic theme from artwork / Material You | ~16/22 | ✅ (cover tint + accents) |
| Local playlists, reorder queue / playlist | ~16/22 | ➕ added (local playlists) |
| Persistent queue (survives restart) | many | ➕ added |
| Shuffle / repeat modes | all | ➕ added (+ repeat N times) |
| Discord Rich Presence | ~10/22 | ✅ |
| Listen Together (Metrolist protocol) | Metrolist, SimpMusic, InterTune, Muzza, LastWave, meofishes | ✅ → now on the Metrolist server (compatible) |
| Equalizer | ~10/22 | ➕ added (system EQ bands + presets) |
| Translation / romanization of lyrics | ~10/22 | ➕ planned (plugin) |
| Import playlists (Spotify/Apple/…) | ~9/22 | ➕ via plugins |
| Last.fm / ListenBrainz scrobbling | ~7/22 | ➕ via plugins (evt) |
| Casting (Chromecast/DLNA) | ~6/22 | later (size) |
| Shazam-style recognition | Metrolist, Echo, InterTune, SimpMusic, Prism | later (size) |
| Canvas / animated covers | ~7/22 | later |

## 2. Where they differ — the interesting outliers

- **Recommendation brains on the phone**: Flow (learns watch/skip/like, weekday vs. weekend, boredom
  detection, *transparency dashboard*), InterTune ("see why each song is there", dials and moods,
  a row of never-played songs), Echo Brain (listening momentum).
- **Audio nerds**: Namida/LastWave (bit-perfect USB DAC, parametric EQ, AutoEQ), YumaPlayer
  (dual-deck DJ crossfade with BPM matching), Namida (per-track speed/pitch/EQ, 432 Hz).
- **Library power tools**: Namida ("Lost memories": what you played this week n years ago,
  repeat-N-times, insert-after-last-inserted, feat. artists extraction), SpMp (pin anything to home,
  batch actions, edit titles, per-song colours), meofishes (ratings, hide song, skip tracker,
  smart shuffle, smart lists, Surprise me, dedupe/merge playlists, search by lyrics).
- **Robustness**: Prism (retry from same position on network hiccups, per-network fallback memory,
  "is playback working?" self-check), InterTune (songs whose id changed are re-found).
- **Social/devices**: Echo Connect (6-digit pairing + handoff), SimpMusic (QR sign-in transfer,
  comments in Now Playing).
- **Extensibility**: only **th-ch/youtube-music** (Electron plugins) and **meofishes** (typed
  plugins: declarative JSON, JS scripts, processes, themes, animations, icon packs) are truly
  extensible. *No Android client has a real plugin system.* → ykwim's biggest differentiator.

## 3. What nobody does (ykwim originals)

1. **Plugins on Android, meofishes-compatible.** Same `plugin.json`; the `declarative` runtime
   (HTTP+JSON, no code) and a `script` runtime (JavaScript via the Rhino engine that NewPipe already
   ships — ~0 KB extra). Types are permissions (`fnt`, `src`, `evt`, `dep`, `ani`, `xtm`).
   Install from a link, a file or a catalog `index.json`; priority lists decide who wins.
2. **"Why this song?" chips** on radio/autoplay items (from the local brain: liked artist,
   played at this hour, never heard, similar to X).
3. **Mood dial**: one slider from *Comfort* (familiar, most played) to *Adventure* (never played),
   applied to radio, Surprise me and home.
4. **Time capsule** (à la Namida's Lost memories) on Home: "This week, a year ago".
5. **Skip-aware radio** + **hide song / block artist** everywhere (radio, shuffle, mixes).
6. **Per-song memory**: speed, pitch, lyric offset and start-skip remembered per track.
7. **Session receipts**: share a card of today's listening (top song, minutes, mood).
8. **Live logs for humans**: a Logs screen with plain-language entries (stream resolved, lyrics
   source, retries, crashes) and one-tap share — plus crash capture that survives restarts.
9. **Everything is a setting**: player style, disc speed, label timing, fonts sizes, sources order.

## 4. Size budget (target < 10 MB)

Current APK ≈ 3.4 MB. Kept small by: Compose *foundation only* (no Material), R8 + resource
shrinking, subset fonts, synthesized UI sounds, Rhino reused from NewPipe for plugins, no media
libraries beyond Media3. Big-ticket items (Cast SDK ≈ 2–3 MB, Shazam fingerprinting, ML models)
stay optional/plugin-side.
