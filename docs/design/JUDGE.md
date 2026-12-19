# ykwim — JUDGE report (design + product)

Read-only review. Sources: app code (`ui/`), `docs/ROADMAP.md`, the owner's render, the old `.dc.html` screens (as a feature list only).
Simple English on purpose. Verdicts: MUST / NICE / SKIP.

## 0. Big picture (read this first)

- The owner's design is strong because it is **bold and flat**: deep red, black cards, white bars, orange-red pill. Do not make it "glassy" or "soft". Monochrome-style minimalism here means: few elements, big type, no clutter, one accent.
- The app has **far more features than the design shows**. The trick is not to add screens. The trick is to put features in **three places**: the 3-dot menu, the Sound panel, and the Settings categories. Home, Library and Player stay clean.
- Rule of thumb: if a feature is used while listening → Player (Sound panel / 3-dot / swipe). If it is used to find music → Explore / Search. If it is set once → Settings.
- Facts about the code today: tabs are Home, Library, Search, Explore (4). The design has 3 (Home, Explore, Library) and Search in the top pill. `AppRoot.kt` and `Tab` enum must change. `ExploreScreen` already exists (charts, trends). `MiniPlayer` already has a spinning disc, lyric line, drag. Settings is one long page (`Settings.kt`, 447 lines) plus `PluginsScreen`.

---

## 1. Features the design does not show yet, and where they go

### 1.1 Player (full screen)
| Feature (exists) | Where |
|---|---|
| Like / heart | Next to the quality chip row, right side (heart icon, 44px). Double-tap on disc also likes. MUST |
| Lyrics button | Caret-up pill stays for Queue. Lyrics = tap the disc title ring OR swipe disc left. Also a small "Aa" icon beside the heart. MUST |
| Shuffle / Repeat (incl. Repeat xN) | Inside the 3-dot of the controls pill (a small sheet, not the song menu). Show a tiny dot on the 3-dots when shuffle/repeat is on. MUST |
| Sleep timer, Alarm | Same 3-dot sheet ("Timer"). Also in the Sound panel footer. MUST |
| Loop a part (A-B) | 3-dot sheet. When on, the waveform shows two orange handles. NICE |
| Output (speaker/BT/cast) | Chip at the right of the quality chip row, only when not the phone speaker. Tap = Output sheet. MUST |
| Sound path (tap quality chip) | Tap the "FLAC - 24 bits" chip → black card sheet with source → file → effects → output. This is the best use of that chip. MUST |
| Speed / pitch / modes (Nightcore, Slowed+Reverb) | Already in Sound panel. Add: 8D, Karaoke, Rain/ambient volume. MUST |
| EQ, Bass boost, Crossfeed, Reverb, Balance | Sound panel → "Configuration" link opens the full audio page (Settings → Sound). MUST |
| Normalize, Skip silence, Crossfade, SponsorBlock | Sound panel (top 3 only) + Settings → Sound (all). MUST |
| Mood (Comfort ↔ Adventure) | Sound panel → "Recommendation" section at the bottom (the design already has that title). Slider card. MUST |
| Smart shuffle / skip-aware radio / "why this song" | "Recommendation" section too. "why" = long-press a queue row. NICE |
| Share / download / copy link / set ringtone | Song menu (3-dot). Downloaded state shows a small arrow badge on cover. MUST |
| Private session | Toggle in 3-dot sheet; when on, the top handle bar turns orange. NICE |
| Video toggle (Song / Video) | Small segmented pill "Song | Video" above the disc, only if the song has a clip. NICE |
| Bookmarks | Long-press the waveform = bookmark. List in Library → "more". NICE |
| Credits, BPM, key, "about this song" | Song menu → "Song info" (black card sheet). NICE |
| Listen Together live state | Small avatars stack at top-left of player when in a room. MUST |
| Visualizer / player styles | Settings → Look. Waveform deck stays default. SKIP in v1 |

### 1.2 Home
| Feature | Where |
|---|---|
| Home shelves (Just like you, On repeat, Time capsule, Stylish like you, Get cultured...) | Same section-title-with-bar pattern, lowercase. All shelves use the same look. Keep "one more time" as first. MUST |
| Hide / reorder shelves | Settings → Look → "Home". NICE |
| Mood chips (Relax, Energize, Focus, Workout, Party, Sleep) | A single horizontal chip row under the banner, same chip template as "Nightcore". MUST |
| "Surprise me" | Chip first in the row, or a dice icon at the right of "made for you" bar. NICE |
| Artists shelf ("stylish like you") | Round photo row (circle covers), name under. Not rows. MUST |
| Albums shelves | Square cover row, 140px, horizontal scroll. MUST |
| Crash notice, "No music source yet" | Banner card (black card template) at the top of Home. MUST |
| Podcasts "New episodes" | Shelf only if user subscribed. NICE |

### 1.3 Library tab
| Feature | Where |
|---|---|
| Liked songs, Downloads, Most played, Cached, Favorites | Pinned first in "your playlists" grid (Liked = gradient heart cover). MUST |
| Smart lists (Most played, Best rated, Forgotten favorites, Often skipped, Hidden) | A third grid section "smart lists", cards with a lightning icon. MUST |
| Stats & receipts | Top of Library: a slim black card "your month: 1,284 min" → opens Stats. NICE |
| Downloads manager | Chip "Downloaded" in the filter chips (All / Playlists / Albums / Folders / Downloaded). MUST |
| Artists / Songs / Albums views | Add chips "Artists" and "Songs". Songs uses compact rows (see 3g). MUST |
| Create playlist, Import, Merge, Remove repeats, Export | "+" button at the right of the search bar. Playlist page has the 3-dot menu for the rest. MUST |
| Queues, Bookmarks, Snoozed (routes exist) | Under a "more" row at the bottom of Library. NICE |
| Account / login | Settings → Account. Library shows "sign in to see your YouTube playlists" card if logged out. MUST |

### 1.4 Search (see 3c)
Filters (All/Songs/Videos/Albums/Artists/Playlists), "By a lyric line", paste-a-link, suggestions, history. All go into the Search screen.

### 1.5 Mini player / Queue / Menus
- Mini player: see 3b. Queue: see 3d. Song menu additions: Add to playlist, Go to album, Download, Share, Rate (stars), Hide this song, Block artist, Snooze 30 days, Remember speed & pitch, Suggest to room. Group them with thin dividers, not more rows at the top.

### 1.6 Settings
See 3a for the category split.

---

## 2. UI ideas from other apps

| # | Idea | Source | Where | Verdict | Why |
|---|---|---|---|---|---|
| 1 | Hairline progress line at the very bottom of the mini player | Spotify / Apple | Mini player | MUST | Shows progress with zero clutter. 2px, orange-red. |
| 2 | Swipe mini player left/right = next/prev | Spotify / Namida | Mini player | MUST | Already in roadmap. Feels natural. |
| 3 | Big heading + gradient from cover colours at top of album/artist/playlist | Spotify | Album, Artist, Playlist | MUST | Matches your song-row gradient idea. |
| 4 | Quality badge "Lossless / Hi-Res" on rows and album page | Apple Music / Tidal / Monochrome | Row subtitle, album header | NICE | Fits your "FLAC 24 bits" chip. Only show when real. |
| 5 | Lyrics line preview in the mini player | Apple Music / Metrolist | Mini player subtitle | MUST | App has it already. Show current lyric instead of artist while it plays. |
| 6 | Time-synced lyrics with word fill + blur for non-active lines | Apple Music | Lyrics | MUST (already decided) | Keep. Add "tap a line to seek". |
| 7 | Pinned items at top of Library (liked, downloads) | Spotify | Library grid | MUST | Fast access. |
| 8 | Recently played shelf as a 2-column compact grid of cards at top of Home | Spotify | Home, under banner | NICE | "Speed dial" from the roadmap. Gives instant play. Keep it 6 items max. |
| 9 | "Made for you" daily mixes with a big colour per mix | Spotify | Home shelf | NICE | Uses the gradient language you already have. |
| 10 | Long-press a row = quick preview menu (cover big + actions) | Spotify / Namida | Any song row | SKIP | You already have the 3-dot menu. Two ways is enough. |
| 11 | Search "Browse all" colour tiles for moods/genres | Spotify | Search empty state | MUST | Also the Explore tab. See 3c/3e. |
| 12 | Monochrome-style big plain text lists: no borders, few icons, lots of spacing | Monochrome | Everywhere | MUST | Remove extra outlines. The black cards already do the contrast. |
| 13 | Monochrome "now playing" keeps the controls fixed in one place; only one primary action colour | Monochrome | Player | MUST | Orange pill is already that. Do not add a second accent. |
| 14 | Queue as a sheet with drag handles, "playing from X" header, and Up next / Autoplay split | Apple Music / Spotify | Queue | MUST | Clear and expected. |
| 15 | Sleep timer as chips (15, 30, 45, 60, End of song) | Metrolist / Poweramp | 3-dot sheet | MUST | Chip card template already exists. |
| 16 | Equalizer as a vertical-slider card with preset chips | Poweramp | Settings → Sound | MUST | Fits the "slider card". Use 5 bands first. |
| 17 | Cover-colour theming of the whole screen | Apple Music / Namida | Player | NICE | See 3h. Keep the red base for UI chrome. |
| 18 | Alphabet fast-scroller in long song lists | Namida / Poweramp | Library → Songs | NICE | Great for 5000 local files. Simple thin rail. |
| 19 | Share as a card with cover + lyric | Apple Music / Spotify | Song menu, lyrics | NICE | App has "share as a card". Use the song gradient. |
| 20 | "Pull to refresh" with a tiny spinning disc | Own | Home | NICE | Nice tie to the disc. |
| 21 | Full-width artist photo header with name overlay | Spotify / YT Music | Artist | MUST | See 3f. |
| 22 | Top tabs inside Explore (For you / Charts / New / Moods) | YT Music | Explore | MUST | See 3e. |

---

## 3. Rulings on the open questions

### 3a. Settings categories (bottom bar, 6 icons max)
Decision: **5 categories**. The active one shows icon + label (grey pill), the others show icons. Names are one word.

1. **Sound** (music-note icon) — the default one.
   - Mono, Modifiers (speed, tone, chips), Same volume (normalize), Crossfade, Streaming quality, Skip silence, Equalizer, Bass boost, Crossfeed, Reverb, Balance, Ambient sound, SponsorBlock, ReplayGain, Pause rules, Output device, Downloads quality.
2. **Look** (palette icon).
   - Theme (system/dark/light), Palette, Accent, Cover colours, AMOLED, Banner picture, Greeting name, Square covers, Interface size, Disc spin on/off + speed, Player style, Reduce motion, Haptics, UI sounds, Home shelves (show/hide/order), Start on tab, Bottom bar, Lyrics look (size, align, stretch), App icon.
3. **Plugins** (puzzle icon).
   - List, search, repos, priority per role, health check, updates (auto, Wi-Fi only), install from file/link. Plugin detail page opens inside (back = this category).
4. **Library** (folder-down icon). Not "Downloads": it holds more.
   - Downloads (quality, Wi-Fi only, auto-download likes), Cache size / clear, Local files (folders), Backup / Restore, Import (Metrolist etc.), Smart lists rules, Clear history, Stats on/off.
5. **You** (user/shield icon) — account, privacy, social, about.
   - YouTube login, Discord rich presence, Last.fm / scrobble, Listen Together name, Private session, App lock, Proxy, Languages (lyrics translation, romanization), Logs, Crash reports, Version, "Check for updates".

Why not 6+: the bar gets crowded and icons get unclear. "Lyrics" is small: put it in Look (visual) and Sound/You (sources) — plus a "Lyrics sources" row inside Plugins priority. Add a search pill at the top (exists in design): it jumps across all categories. MUST.

### 3b. Mini player look
Decision: a **rounded 24px pill, same radius as song cards, floating above the nav bar**, background = the song's gradient (same as song rows) darkened to ~85%, with a 1px orange-red border at 40% (the same border as the player deck).
- Left: small spinning cover disc 40px (same speed as the full disc but half).
- Middle: title (Cal Sans, auto-scroll) over **live lyric line or artist** in Inter 12px.
- Right: play/pause in an orange-red circle, then next icon.
- Bottom: a 2px progress line inside the pill.
- Gestures: tap = open player, swipe up = open, swipe left/right = next/prev, swipe down = nothing (do not hide).
- Keep "pull down player → this pill" animation: the disc shrinks into the left cover. MUST.
- Hide on the player and lyrics screens. On Settings, keep it (above the category bar).
Do NOT use the waveform in the mini player: too busy.

### 3c. Where search lives
Decision: **top pill is the entry, but it opens a full Search screen** (it is not just a text box). Remove the Search tab.
- Tap the pill → full screen: input stays at top (same pill, now focused), below: **Recent searches** (chips with x; "Clear all"), then **Browse** colour tiles (moods, genres, decades) like Spotify. While typing: suggestions, then results with filter chips (All, Songs, Videos, Albums, Artists, Playlists, "In my library", "By lyric line").
- Pasting a link opens it directly with a small toast "Opened YouTube link".
- In **Library** the same pill searches only the library (already in the design). In **Settings** it searches settings.
- Voice search icon inside the pill: SKIP for now (not in the app yet).

### 3d. Queue
Decision: **caret-up on the controls pill opens the Queue as a sheet from the bottom** (same height as the Sound panel, black cards, red scrim). Swipe down or tap the caret again closes it.
- Header: "playing from <album/playlist>" (lowercase Bricolage), total time left.
- Now playing row (highlighted, small spinning cover), then "up next" rows (compact rows, drag handle on the right, swipe left = remove).
- Footer chips: Shuffle, Repeat, Save as playlist, Clear (with Undo toast), Autoplay radio toggle.
- Decision: **Sound panel = a small "tune" icon in the title row (next to the heart)**. The **3-dots** of the controls pill = player actions sheet (shuffle, repeat, timer, output). Do not overload one button.
- Lyrics = swipe the disc left, or tap on the lyric icon.

### 3e. Explore tab
Decision: scrollable page, with **sticky pill tabs at the top** (Home pill search stays): "for you · charts · new · moods".
- **for you**: "new releases from artists you follow", "fresh drops", "weekly dig" (with genre chips), "rabbit hole" card.
- **charts**: country picker chip + ranked list (1, 2, 3 big numbers, up/down arrow) — the app already has trend arrows.
- **new**: new albums/singles grid, "coming soon" with countdown, music videos row.
- **moods**: big colour tiles grid (Chill, Focus, Workout, Sertanejo, Forró, Funk, Lo-fi...). Tile colours use the gradient language.
Do not show everything at once. Four tabs = less scroll.

### 3f. Artist page and album page
**Artist** (full screen, red background):
- Top: big photo (4:3) fading into #310001 at the bottom; name in Bricolage 40px bold lowercase over it. Back arrow left, 3-dot right.
- Under: "3.1M listeners" in Inter light, then a row: big orange-red Play, Shuffle (outline), Follow (chip), Radio (chip).
- Sections with the white-bar titles: "popular" (5 compact rows, "show more"), "albums" (cover row), "singles & eps", "appears on", "similar artists" (round row), "about" (black card with bio).
**Album**:
- Top: big square cover (centered, 70% width, soft shadow), tinted gradient behind from cover colour into red. Title Bricolage, artist underlined (tap → artist), year + track count + total time + quality badge in light Inter.
- Row of actions: Play (orange-red), Shuffle, Download, Heart, 3-dot.
- Tracks: **compact rows** (track number, title, artist if different, duration, 3-dot). No gradient card per track.
- Footer: "released 2019 · 12 songs · 42 min", label, "more from <artist>" row.

### 3g. Big cards vs compact rows
Decision: **big 101px gradient cards only on Home shelves with ≤ 5 items** (one more time, made for you). Everywhere else use **compact rows (56px)**: Library songs, album tracks, playlist, queue, search results, artist popular, history.
- Compact row = 44px cover (rounded 12), title Cal Sans 15, artist Inter 12 light, 3-dot. Current song: title in orange-red + small bars icon. No gradient. Optional faint gradient tint (8% opacity) on the playing row only.
- Reason: 100+ gradient cards in a list is heavy, hurts performance and hides the reds. Big cards are a "treat", not a list.
- Settings option "Song rows: cards / compact" is NICE, default as above.

### 3h. Motion, haptics, colour
- **Disc spin**: 1 turn per 12 s (slow, calm). Start/stop with ease (decelerate over 600ms on pause, don't freeze). Spin speed option in Look. Reduce motion = no spin. Mini disc: same angle as the big one (share state) so the morph is seamless.
- **Transitions**: player opens by growing from the mini pill (shared element on cover), 320ms, ease-out-cubic. Tabs: cross-fade 180ms, no slide. Sheets: spring slide-up (no bounce more than 4%). The arc title is part of the disc, so **the text rotates with the disc**.
- **Haptics**: tick on tab switch, on slider detents (speed 1.0x, tone 0), on toggle; a medium thump on play/pause; heavy tap on like. The code has `press()` with CLOCK_TICK already: reuse it, add `performHaptic(kind)` helper. Respect the Haptics setting.
- **Colour extraction**: `Background.kt` already uses Palette (dominant/vibrant/fallback). Use it for: song-row gradient (from cover; cache by song id), album/artist headers, share cards. Do **not** recolour the main player background — keep #310001 solid as decided. Only a soft glow (radial, 25% opacity) behind the disc in the cover's colour. Never let a very bright or grey cover break the white text: clamp lightness (max L 0.35) for gradients.

---

## 4. What I would change in the current design (honest and short)

1. **Home top bar has three controls plus a search that is not a search.** The pill is fine, but it must open the full Search screen (see 3c), or it feels fake.
2. **Gear (settings) and Users (Listen Together) at the same size.** Settings is used rarely; Listen Together even less. Keep both, but make them 40px circles, white 80% icons, no heavy filled look. Right now the gear is the loudest thing on the screen.
3. **The banner is blurred red and low contrast.** If the user has no banner, show the song-colour mesh gradient of the last played song, not empty red. Keep the "banner" caption off by default.
4. **White bar on section titles is great, but too thick when the title is short ("made for you")**. Make the bar 6px and rounded; alternate side (left/right) is a nice idea you already have, keep it.
5. **Player: three red surfaces** (background, deck, pill) are almost the same colour. Increase contrast: deck = darker red (#240001 at 60%) with orange border, pill = brighter orange (#e55838). Right now the bottom deck feels heavy.
6. **Orange-red (#e55838/#e03e1a) is used for the pill, chips, toggles border...** Choose one: #e55838 for buttons, #e03e1a only for pressed. And the **toggle uses green** in the Sound screen (the render shows green switches). Green breaks the palette; use orange-red when on, black with grey border when off.
7. **Sound panel covers the cover and title.** Good. But "Recommendation" in huge faded text at the bottom is confusing as a title: it looks like a button. Make it the same as other section titles (small white bar).
8. **Quality chip reads "FLAC - 24 bits - 192 kHz" for every song.** It must hide for streaming sources with no data and show "AAC 256 kbps" etc. honestly. If unknown, show only the source name ("YouTube Music").
9. **Nav labels in Cal Sans on grey pill: check contrast** (white on 50% grey over red can be low). Use a pill of #FFFFFF at 18% + white text.
10. **Library: too many covers equal size.** Make "liked songs" and "downloads" full-width banner cards at the top (one row), then the grid. They are the most used.

### Hard things in the current code
- `Theme.kt` has **YkColors with generic dark/light palettes** (bg #121014...). The new design needs a **"Red" palette as the default**, plus tokens for: `scrim`, `card` (black 50%), `cardSolid` (black), `playerBg` (#310001), `brand` (#e55838), `brandPressed` (#e03e1a), `barWhite`. Add these to `YkColors`; do not hard-code.
- **Hard-coded colours**: 24 `Color(0x...)` in screens (PlayerScreen: #141014 disc, #B794FF lossless; ExploreScreen trend colours; Background fallback). Move them to tokens. `Nunito` is an alias for `Body` (old name): fine, but rename in a cleanup.
- **Fonts**: `Theme.kt` only has Inter, Bricolage and Barlow Condensed. **Cal Sans and Special Gothic Expanded One are missing** (need `res/font` files and `FontFamily`s: `Cal`, `Expanded`). Also Barlow can be removed.
- **Light theme / Material You / 7 palettes**: the new design is red-only. Decide: keep palettes but the "ykwim red" becomes the default and everything is built to survive a palette change (use tokens only). Light theme can come later. NICE not MUST.
- **Tabs**: `Tab` enum has Search; `AppRoot.NavBar` shows 4 icons with accent colour. Needs the pill-style (active = icon + label). `Tab` ordinals are saved in prefs (`startTab`): migrate carefully (Search → Home).
- **Settings** is one long scroll with row composables (`SwitchRow`). It needs three templates: `ToggleCard`, `SliderCard`, `ChipCard` as reusable components in `components/`. Create them first; the whole Settings rebuild then is mostly data.
- **Missing components**: auto-scroll fading text (marquee with fade), arc text (title around the disc, use `drawIntoCanvas` + `Path` text or pre-render), waveform seek bar (there is `Waves.kt`; check if it is a real waveform or just decoration), banner picker, chips row, bottom "category bar" variant of NavBar (reuse with a data list), artist picker sheet.
- **`SongBanner`** already is the gradient card idea; add a `compact` variant (see 3g) instead of a new component.
- **Squircle/circle `Shapes.song`** depends on Prefs.squareCovers. The design uses circle disc in the player and rounded cards in lists: make sure covers in rows follow "rounded 12/16" fixed, and only the player disc is a circle.
- **Performance**: gradient per row needs cached Palette results (by cover URL) or scrolling will stutter. Compute once, store in a small LRU map.

---

## 5. Small delights (max 10)

1. **Disc slows down smoothly** when you pause (like a record) and picks up speed on play.
2. **Needle-drop haptic**: a soft double tap when a new song starts.
3. **Greeting changes by time + a rare "easter" line** (1 in 30: "you again? good.").
4. **Title arc text shows the album year** when you long-press the disc (tiny crossfade).
5. **Waveform draws itself** from left to right when a song loads, then breathes with the music.
6. **Heart burst**: liking makes 6 small orange-red dots fly from the heart, and the disc pulses once.
7. **Cover-to-row morph**: when you tap a row, its cover flies to the mini player/disc.
8. **Lyrics "breathing dots"** during instrumental parts, in orange-red.
9. **Pull-down player → mini player**: the white handle bar at the top shrinks as you drag, and clicks softly at the snap point.
10. **"Welcome back" streak line**: after 3+ days in a row, the greeting adds a tiny flame icon next to the username ("kywoosh · 7 days").

---

## 6. Build order I recommend

1. Tokens + fonts (Cal Sans, Special Gothic Expanded One) + red palette.
2. Components: ToggleCard / SliderCard / ChipCard, NavBar pill, section title with bar, compact song row.
3. Home + Library + bottom nav.
4. Player (disc, arc text, waveform deck, Sound panel, queue sheet, mini player).
5. Search screen + Explore tabs.
6. Artist / Album pages.
7. Settings with 5 categories.
8. Delights and polish.
