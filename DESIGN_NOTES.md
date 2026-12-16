# ykwim — Design notes

Running list of design decisions. Source of truth until the paper sketches arrive.

## Shapes

| Element | Shape | Compose |
|---|---|---|
| Song cover art | Circle — **spins like a vinyl record while playing** | `CircleShape` |
| Album cover | Sharp square, like a vinyl sleeve | `RoundedCornerShape(1.dp)` |
| Playlist cover | Rounded square | `RoundedCornerShape(12.dp)` |
| Artist profile picture | Circle with the **top-left corner square** | `RoundedCornerShape(topStart = 0, topEnd = 50%, bottomEnd = 50%, bottomStart = 50%)` |
| Video thumbnail | Slightly rounded rectangle | `RoundedCornerShape(8.dp)` |

Spinning cover: rotation via `graphicsLayer` (no recomposition), slow (~8 s per turn), eases to a stop on pause and spins back up on play, keeps its angle, only animates while visible.

## Navigation & mini player

Sketch: `docs/sketches/miniplayer-nav-v1.jpg` (crossed-out parts ignored, incl. the floating pill nav at the bottom).

- Bottom nav, 3 tabs: **Home** (house) · **Library** (folder) · **Search** (magnifier).
- Mini player card sits right above the nav. **Hidden when nothing is playing.**
- Two sizes:
  - **Expanded**: album cover (square) on the left + blurred cover on the right with **live synced lyrics** inside it, then title/artist below.
  - **Small**: title + artist only.
- A `=` drag handle on top. Drag down → small, drag up → expanded, drag all the way to the top → full-screen player.

## Home layout

Sketch: `docs/sketches/home-search-v1.jpg` (left).

- Header greeting with the account name: "Good morning / afternoon / evening, <name>".
- "Just like you": a row of smaller cards (the paper is look only; content follows the section table).
- "One more time": Listen again.
- **Songs are shown as banners** everywhere: wide rounded card, blurred cover behind, round cover on the left, title + artist, play on the right.
- Remaining sections continue below on scroll.

## Search layout

Sketch: `docs/sketches/home-search-v1.jpg` (middle).

- Search bar on top with the magnifier button inside, on the right.
- Before typing: search history.
- Results: **Artists** (artist shape), **Songs** (banners), **Albums** (1dp squares), **Playlists** (12dp), **Videos** (8dp thumbnails).

## Home sections

Shown in this order:

| # | Title | Content | Data source |
|---|---|---|---|
| 1 | Just like you | User's recommendations | YTM home feed recommendation shelves ("Mixed for you", recommended albums/playlists) |
| 2 | One more time | Listen again | YTM home "Listen again" shelf |
| 3 | Stylish like you | Artists with a similar style to Quick Picks | Quick Picks artists → their "Fans might also like" → dedupe, drop artists already in library |
| 4 | Refine your taste | Genres the user has never heard, close to their taste | Genre tags (MusicBrainz, cached per artist) of artists in history → adjacent unseen genres → YTM "Moods & genres" playlists |
| 5 | Get cultured | Songs & artists from the user's region | YTM charts + new releases for the Android system region (no location permission) |

## Player

Sketch: `docs/sketches/player-v1.jpg` (rotated; the first player on `home-search-v1.jpg` is crossed out).

### Layout (top to bottom, exactly as the sketch)
- Big round spinning cover, **left-aligned** (not centered).
- Title and artist, left-aligned, under the cover.
- Bottom panel (square-ish top corners, rounded bottom) holding:
  - The braided wave seek bar across the full width, at the top of the panel.
  - Thumb = **I-beam pin** (vertical bar with short caps top and bottom) standing on the waves, its foot touching the control pill. Time bubble above it only while dragging.
  - Control pill at the bottom: a `^` button on the left end that pops up a small menu with **like** and **lyrics** (chevron flips, springy pop), an inner raised capsule with previous · **big round play/pause** · next in the middle, `⋮` on the right end.
- No "playing from" label and no handle on the full player; swipe down to minimize.
- Cover size: keep the current mockup size (260 px on a 390 px wide screen).
- **Queue opens from `⋮`.**

### Audio-reactive background
- Blurred two-color gradient that reacts to the music, oscilloscope-like.
- Colors extracted per track from the cover art (primary, secondary, tertiary):
  - Color 1 = primary blended with tertiary
  - Color 2 = primary blended with secondary
  - Crossfades smoothly to the new colors on track change.
- **Color 1 (primary) = bass**: pushes down from the top in heavy, very blurred waves ("BEEEEM").
- **Color 2 (secondary) = treble**: pushes up from the bottom, fighting against color 1.
- Audio data: custom Media3 `AudioProcessor` taps the decoded PCM → small FFT (1024) → smoothed bass/treble energy. No `RECORD_AUDIO` permission (Android `Visualizer` would need it).
- Rendering: AGSL `RuntimeShader` on API 33+; fallback on API 26–32 with large soft radial gradients on Canvas.
- Only runs while the full player is visible; eases to calm when paused.

### Seek bar
- Sketch: `docs/sketches/player-seekbar-v1.png` (rough; detailed Ibis version coming).
- Wave = 2–3 intertwined sine strands crossing each other, like a braid. The strand ends are **slightly blurred** where they meet the time labels.
- Elapsed time on the left, total duration on the right (e.g. 1:22 … 3:51), same size. The stray dash under the left label in the sketch is a mistake.
- On pause the wave slows down gradually until still; on resume it speeds back up gradually.
- The wave only flows; it does not react to the audio.
- **Snake motion**: the strands undulate in place like a snake (each point moves, the shape travels along the line); the line itself never slides sideways. Amplitude tapers to the ends. Speed eases with play state (gradual stop / gradual start); the cover spin uses the same easing.
- **Auto-hide**: both time labels and the little bubble above the thumb fade out after **3 s** without dragging the thumb or touching the playback controls; they fade back in on interaction.
- Time labels font: **condensed**, with tabular (fixed-width) digits so the numbers do not jitter.
- Thumb shape: from sketch.

## Other screens (sketch `docs/sketches/screens-v2.jpg`)

- **Library**: "YouTube" group (Liked songs, Your playlists), a "Cached" card (recently played, kept offline), "ykwim" group (Favorites = app-only list, Downloads = offline).
- **Album / Playlist**: back + `⋮` on top, cover, type/year, title, artist · count · length, big play button; a chevron opens the description; tracks as banners.
- **Artist**: wide banner image on top, artist picture (artist shape) overlapping its bottom-left, back + `⋮`; name and listeners; `⌄⌄` opens the bio; "Trending" row (round covers); "Singles" row (album shape).
- **Queue** (from `⋮`): sheet over the player with the cover peeking at the top and a `⌄` to close; "Now playing" then "Up next"; rows = round cover, title/artist, 6-dot handle to drag and reorder.
- **Lyrics (full)**: small spinning cover (back to player) + font button on top; lyrics where the cover was, title/artist under them, the same seek bar and controls.
  - **The sung syllable stretches**: variable font (Roboto Flex `wdth`/`wght` axes, animated with a spring). Android supports this from API 26 (`fontVariationSettings`).
  - **Lyrics font is user-selectable** (Stretch / Rounded / Handwritten / any Google Font, fetched on demand through Android downloadable fonts so the APK stays small).
- **Settings — super customizable**: a row of category icons on top (Look, Player, Lyrics, Audio, Storage, Account), setting cards with switches or values. Look has a live preview and accent color swatches.

## Palette

- Pastel red as the accent color
- Near-black with very soft whites
- Gradients
- Light and dark themes

## Feel

- Cute, satisfying, addictive
- UI sounds + haptics, both on by default, toggleable in Settings
- Spring animations, squish on press

## Product decisions

- English only, min Android 8.0 (API 26), personal use only
- Google account login (WebView cookie, encrypted storage)
- Offline downloads, crossfade, optional local files
- Streams: NewPipe Extractor. Browse/library: own InnerTube client
- Lyrics (queried in parallel, first word-synced result wins, cached locally):
  1. Word-synced: Better Lyrics → QQ Music (QRC) → Kugou (KRC) → Musixmatch Richsync → NetEase (YRC)
  2. Line-synced: lrc.red (to verify) → LRCLIB
  3. Plain: YouTube Music → Genius
  - Sources can be toggled/reordered; manual lyric pick + offset adjust in the player
