# ykwim — SETTINGS (maximum set)

Read-only research. Nothing in the app was changed.
Five categories, as ruled: **Sound · Look · Plugins · Library · You**. Order inside a category = order on screen.

**Legend**
- Card: `toggle` · `slider` · `chips` (pick one or many) · `picker` (sheet/list) · `link` (opens a page).
- Status: `EXISTS` (in code today, with file or pref) · `ROADMAP` (listed in docs/ROADMAP.md, not built) · `NEW` (my idea).
- Pri: `MUST` (build in v1) · `NICE` · `LATER`.
- Also: `QC` = a quick control elsewhere. The logic lives **once** (one pref), the quick control only reads and writes it. Places: **SP** Sound panel · **PA** player actions sheet · **SM** song menu · **LH** Library header.
- Prefs that exist today use `Prefs.pref("playback.xxx")` (PlaybackPrefs.kt) or `Prefs.xxx` (Prefs.kt).
- Note: many `EXISTS` rows are in `Settings.kt` / `PlaybackUi.kt` / `MoreSheet.kt` as `SwitchRow`/`SliderRow`. I give the pref where I saw it. Where I only saw the label, I write the file.

---

## 1. SOUND

### 1.1 Playback
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Autoplay radio | toggle | on | Keep going with similar songs when the queue ends | EXISTS Settings.kt | MUST | PA |
| Smart shuffle | toggle | on | Same artist not twice in a row | EXISTS Settings.kt | MUST | PA |
| Shuffle style | chips | Normal | Normal / Fewer repeats / Shuffle albums / Favor favorites | EXISTS `playback.shuffleMode` | MUST | PA |
| Repeat | chips | Off | Off / All / One / Repeat xN | EXISTS (player) | MUST | PA |
| Remember the queue | toggle | on | Resume after closing the app | EXISTS Settings.kt | MUST | |
| Several queues | toggle | on | A new album starts a new queue | EXISTS `playback.multiQueue` | NICE | |
| Insert in order | toggle | on | Several "Play next" keep order | EXISTS `playback.insertInOrder` | NICE | |
| Max queues kept | slider | 20 | 3–50 | ROADMAP | LATER | |
| Gapless | toggle | on | Album-aware: no fade inside live albums | ROADMAP | MUST | |
| Fade between songs | slider | 0 s | 0–12 s | EXISTS Settings.kt | MUST | SP |
| Smart fade | toggle | off | Fade starts where the song really ends | ROADMAP | NICE | |
| Fade on play and pause | toggle | on | | EXISTS Settings.kt | MUST | |
| Fade length (play/pause) | slider | 200 ms | 0–1000 ms | NEW | LATER | |
| DJ transitions | toggle | off | Match BPM and beat | ROADMAP | LATER | |
| Custom transition per pair | link | – | Inside a playlist | ROADMAP | LATER | |
| Skip silence | toggle | off | | EXISTS Settings.kt | MUST | SP |
| Skip silence threshold | slider | Medium | Low / Medium / High | NEW | LATER | |
| SponsorBlock | toggle | off | | EXISTS Settings.kt | NICE | SP |
| SponsorBlock per category | link | skip | Skip / Ask / Mark only for each category | EXISTS `playback.sbActions` | NICE | |
| Skip-aware radio | toggle | on | Skip hidden, blocked, always-skipped | EXISTS Settings.kt | MUST | |
| Hidden songs & blocked artists | link | – | Manage list | EXISTS Settings.kt | MUST | SM |
| Snoozed songs | link | – | 30-day snooze list | EXISTS route `snoozed` | NICE | SM |
| Mood (Comfort ↔ Adventure) | slider | middle | 5 steps | EXISTS (MoreSheet) | MUST | SP, PA |
| Co-DJ | chips | Off | Off / One extra / Same artist twice / Deep cuts / Wander | EXISTS `playback.coDj` | NICE | PA |
| Host voice between songs | toggle | off | Needs AI plugin | ROADMAP | LATER | |
| Host: every N songs | slider | 5 | 2–20 | ROADMAP | LATER | |
| Content filters: no covers | toggle | off | | EXISTS `playback.noCovers` | NICE | |
| Content filters: no remixes | toggle | off | | EXISTS `playback.noRemixes` | NICE | |
| Content filters: no live versions | toggle | off | | EXISTS `playback.noLive` | NICE | |
| Explicit content | chips | Any | Any / Clean only / Explicit only | EXISTS `playback.explicitMode` | NICE | |
| Hide AI-made music | toggle | off | | ROADMAP | NICE | |
| Preferred languages for radio | picker | all | multi-select | ROADMAP | LATER | |
| Prefer songs over videos | toggle | on | Radio removes re-uploads | EXISTS (behaviour, no switch) | NICE | |
| Default speed | slider | 1.0x | 0.25–3x | EXISTS (player speed) | NICE | SP |
| Pitch follows speed | toggle | off | Vinil-like | EXISTS Settings.kt | NICE | SP |
| Remember speed & pitch per song | toggle | song menu | | EXISTS (song menu) | NICE | SM |
| Skip intro seconds | slider | 0 | per song / global | ROADMAP | LATER | SM |
| Resume podcasts position | toggle | on | | ROADMAP | LATER | |
| Smart speed (podcasts) | toggle | off | Cut pauses | ROADMAP | LATER | |
| Voice boost (podcasts) | toggle | off | | ROADMAP | LATER | |

### 1.2 Timers and rules
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Sleep timer defaults | chips | 30 min | 15/30/45/60/End of song/After N songs/End of album | EXISTS (SleepTimer.kt) | MUST | PA |
| Fade out at the end | slider | 30 s | 0–120 s | EXISTS (behaviour) | NICE | |
| Shake to add 5 min | toggle | off | | EXISTS `playback.shake` | NICE | |
| Bedtime reminder | picker | off | Time of day; auto-starts sleep timer | EXISTS `playback.bedtimeAt` / `bedtimeTimer` | NICE | |
| Alarm | link | off | Queue or mix, volume rises 1 min | EXISTS (MoreSheet) | NICE | PA |
| Pause when headphones come out | toggle | on | | EXISTS `playback.pauseOnUnplug` | MUST | |
| Pause on calls, lower for notifications | toggle | on | | EXISTS `playback.audioFocus` | MUST | |
| Pause at zero volume | toggle | off | | EXISTS `playback.pauseAtZero` | NICE | |
| Resume when headphones connect | toggle | off | | EXISTS `playback.resumeOnConnect` | NICE | |
| Per-device rules | link | – | Rules for each BT device (autoplay, EQ preset) | ROADMAP | NICE | |
| Start when car Bluetooth connects | picker | off | Choose devices | ROADMAP | NICE | |
| Stop after current song when screen locks | toggle | off | | NEW | LATER | |
| Keep playing when app is swiped away | toggle | on | | NEW | LATER | |
| Pause when another app plays | toggle | on | | NEW | LATER | |

### 1.3 Volume
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Same volume for every song (Normalize) | toggle | on | | EXISTS Settings.kt (Normalizer.kt) | MUST | SP |
| Normalize target | chips | -14 | -14 / -16 / -18 LUFS | ROADMAP | NICE | |
| ReplayGain | chips | Off | Off / Track / Album | ROADMAP | NICE | |
| ReplayGain pre-amp | slider | 0 dB | -12…+12 | NEW | LATER | |
| Limiter | toggle | on | Stops clipping | ROADMAP | NICE | |
| Compressor | slider | off | Off / Light / Medium / Heavy | ROADMAP | LATER | |
| Protect my ears | toggle | off | Warn and limit loud headphones | ROADMAP | NICE | |
| Max volume cap | slider | 100% | 30–100% | NEW | LATER | |
| Volume steps | chips | System | System / Fine (more steps) | NEW | LATER | |
| Volume | slider | system | 0–100% | EXISTS Settings.kt | – (already on player) | |

### 1.4 Effects
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Mono | toggle | off | "Sideless" | EXISTS Settings.kt | MUST | SP |
| Modifier chips: Nightcore / Slowed + Reverb / 8D / Karaoke | chips | Normal | one at a time | EXISTS (Effects.kt) | MUST | SP |
| Rain / ambient sound | chips | Off | Rain / Wind / Waves / White / Brown noise | EXISTS (MoreSheet) | NICE | SP |
| Ambient volume | slider | 30% | 0–100% | EXISTS MoreSheet.kt | NICE | SP |
| Tone (pitch) | slider | 0 | ±12 semitones | EXISTS Settings.kt | MUST | SP |
| Speed | slider | 1.0x | 0.25–3x | EXISTS Settings.kt | MUST | SP |
| Pre-amp | slider | 0 dB | ±12 | EXISTS Settings.kt | NICE | |
| Reverb | slider | 0 | 0–100% | EXISTS Settings.kt | NICE | SP |
| Headphone crossfeed | toggle | off | | EXISTS Settings.kt | NICE | |
| Balance | slider | center | L100–R100 | EXISTS Settings.kt | NICE | |
| Delay (echo) | slider | 0 | 0–100% | ROADMAP | LATER | |
| Stereo widen | slider | 0 | 0–100% | ROADMAP | LATER | |
| Virtualizer (headphone spatial) | slider | 0 | 0–100% | ROADMAP | LATER | |
| Loudness (low-volume boost) | toggle | off | | ROADMAP | LATER | |
| Spatial audio (binaural) | toggle | off | When source sends it | ROADMAP | LATER | |
| Stems (voice, drums, bass, other) | link | off | Experimental; 4 sliders | ROADMAP | LATER | SP |
| Reset all effects | link | – | | NEW | MUST | SP |

### 1.5 Equalizer
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Equalizer on/off | toggle | off | | EXISTS Settings.kt (Eq.kt) | MUST | SP |
| Preset | picker | Flat | Device presets + own + imported | EXISTS (Eq.kt) | MUST | SP |
| Bands | slider x5 | 0 dB | ±12 dB | EXISTS (Eq.kt) | MUST | |
| Bass boost | slider | 0 | 0–100% | EXISTS Settings.kt | MUST | SP |
| Treble | slider | 0 | ±12 dB | ROADMAP | NICE | |
| Band count | chips | 5 | 5 / 10 / 15 / 31 | ROADMAP | LATER | |
| Parametric EQ | link | off | Freq / gain / Q per band | ROADMAP | LATER | |
| AutoEq headphone profile | picker | off | Search by model | ROADMAP | NICE | |
| Preset per output | toggle | off | Headphones / speaker / car switch alone | ROADMAP | NICE | |
| Import / export presets | link | – | file | ROADMAP | LATER | |
| Save as preset | link | – | | NEW | NICE | |

### 1.6 Quality
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Streaming quality on Wi-Fi | chips | High | Low / Normal / High / Lossless | EXISTS `playback.wifiQuality` | MUST | |
| Streaming quality on mobile data | chips | Normal | same | EXISTS `playback.mobileQuality` | MUST | |
| Data saver | toggle | off | | EXISTS `playback.dataSaver` | MUST | |
| Preferred codec | chips | Auto | Auto / Opus / AAC | EXISTS `playback.codec` | NICE | |
| Lossless when available | toggle | off | | EXISTS `playback.lossless` | NICE | |
| Quality chip: show real format | toggle | on | Hide chip if unknown | NEW | MUST | |
| Show Sound path on chip tap | toggle | on | | ROADMAP | NICE | |
| Hi-res output / bit-perfect USB DAC | toggle | off | Resample, dither | ROADMAP | LATER | |
| Resampler / dither | chips | Auto | Auto / Off / Low / High | ROADMAP | LATER | |
| Pre-cache next songs | slider | 0 | 0–10 | EXISTS `playback.precacheNext` | NICE | |
| Pre-cache on mobile data | toggle | off | | EXISTS `playback.precacheMobile` | NICE | |
| Stream buffer | chips | Normal | Small / Normal / Large | NEW | LATER | |
| Prefer local file over stream | toggle | on | "One library" | ROADMAP | NICE | |

### 1.7 Output and devices
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Output device | picker | System | Speaker / wired / Bluetooth / cast | ROADMAP | NICE | PA |
| Cast (Chromecast, DLNA, Sonos, AirPlay) | link | – | Via plugins `out` | ROADMAP | LATER | PA |
| Multi-room | link | – | | ROADMAP | LATER | |
| Bluetooth codec info | link | – | LDAC / aptX / AAC / SBC read-only | ROADMAP | LATER | |
| Headset button actions | picker | default | Single / double / triple / long press | NEW | NICE | |
| Volume buttons skip songs (screen off) | toggle | off | Long press | NEW | LATER | |
| Show on Wear / car | link | – | | ROADMAP | LATER | |

### 1.8 Video and SponsorBlock extras
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Video quality | chips | Auto | 360 / 720 / 1080 / Auto | ROADMAP | LATER | |
| Prefer songs over music videos | toggle | on | | NEW | NICE | |
| Picture-in-picture | toggle | on | | ROADMAP | LATER | |
| DeArrow clean titles | toggle | off | Plugin | ROADMAP | LATER | |
| Show dislike count | toggle | off | Plugin | ROADMAP | LATER | |

---

## 2. LOOK

### 2.1 Theme and colour
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Theme | chips | Red (ykwim) | Red / System / Dark / Light / Time of day | EXISTS `Prefs.theme` (extend) | MUST | |
| Palette | picker | ykwim | ykwim, Fishalike, Abyss, Sakura Paper, Ink, Moss, Daylight | EXISTS `Prefs.palette` | NICE | |
| Accent colour | chips | orange-red | 6 now + custom picker | EXISTS `Prefs.accent` | MUST | |
| Background gradient | picker | #970003→#310001 | 6 presets + custom 2 colours | NEW | MUST | |
| Player background | chips | Solid #310001 | Solid / Cover blur / Cover colour | EXISTS (Background.kt) partly | NICE | |
| Cover colours (rows use cover palette) | toggle | on | | EXISTS (Palette in Background.kt) | MUST | |
| Gradient strength on song rows | slider | 60% | 0–100% | NEW | NICE | |
| AMOLED black | toggle | off | | EXISTS `Prefs.pureBlack` | NICE | |
| Material You | toggle | off | Android 12+ | EXISTS `Prefs.materialYou` | NICE | |
| Wallpaper behind screens | picker | none | own photo | ROADMAP | LATER | |
| Frosted glass | toggle | off | | ROADMAP | LATER | |
| Theme editor / import `thm` plugin | link | – | | ROADMAP | LATER | |
| Dark/light by time | picker | off | From–to | ROADMAP | LATER | |
| High contrast | toggle | off | | ROADMAP | NICE | |

### 2.2 Fonts and size
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Interface size | slider | 100% | 75–120% | EXISTS `Prefs.uiScale` | MUST | |
| Font set | chips | ykwim | ykwim / Simple (system) / Custom .ttf | ROADMAP | LATER | |
| Bold text | toggle | off | | NEW | LATER | |
| Text in lists | chips | Normal | Compact / Normal / Large | NEW | NICE | |

### 2.3 Home
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Start on | chips | Home | Home / Explore / Library | EXISTS `Prefs.startTab` | MUST | |
| Your name (greeting) | picker | – | text | EXISTS Settings.kt | MUST | |
| Greeting style | chips | Random | Random / By time of day / Name only / Off | NEW | NICE | |
| Banner picture | picker | none | Photo / Song colours / Off | NEW (design) | MUST | |
| Banner height | slider | Medium | Small / Medium / Large | NEW | LATER | |
| Home shelves | link | all | Show / hide / drag to reorder | EXISTS (hide) / ROADMAP (reorder) | MUST | |
| Custom shelf | link | – | Rule-based shelf | ROADMAP | LATER | |
| Mood chips row | toggle | on | Relax / Focus / Workout… | ROADMAP | NICE | |
| Speed dial 3x3 | toggle | off | | ROADMAP | LATER | |
| Pinned items | link | – | up to 8 | ROADMAP | NICE | |
| Section title bar | chips | Thick | Thick / Thin / Off | NEW | LATER | |
| Pull to refresh | toggle | on | | NEW | LATER | |

### 2.4 Lists and covers
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Song rows | chips | Cards on Home, compact elsewhere | Cards / Compact everywhere / Cards everywhere | NEW | NICE | |
| Square covers | toggle | on | Rounded squares vs discs in lists | EXISTS `Prefs.squareCovers` | NICE | |
| Cover corner radius | slider | 16 | 0–32 | NEW | LATER | |
| Show album in rows | toggle | on | | NEW | NICE | |
| Show duration in rows | toggle | off | | NEW | LATER | |
| Show quality badge in rows | toggle | off | Lossless / Hi-Res | NEW | NICE | |
| Grid columns (portrait / landscape) | chips | 2 / 4 | 2–5 | ROADMAP | NICE | |
| List density | chips | Normal | Compact / Normal / Roomy | ROADMAP | LATER | |
| Alphabet fast-scroller | toggle | on | Songs list | NEW | NICE | |
| Artist photos as circles | toggle | on | | NEW | LATER | |

### 2.5 Bottom bar and navigation
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Bottom bar style | chips | Pill + label on active | Pill / Icons only / Icons + names | ROADMAP | NICE | |
| Bottom bar tabs | link | Home, Explore, Library | reorder / hide (keep 2 min) | ROADMAP | LATER | |
| Bar transparency | slider | 50% | 20–100% | NEW | NICE | |
| Tab animation | chips | Fade | Fade / Slide / None | ROADMAP (ani plugins) | LATER | |
| Swipe between tabs | toggle | off | | NEW | LATER | |
| Back gesture closes player first | toggle | on | | NEW | LATER | |

### 2.6 Player look
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Player style | chips | Disc | Disc / Square cover / Full bleed / Minimal / Cassette | EXISTS `Classic / Disc` (extend) | NICE | |
| Spin the cover | toggle | on | | EXISTS Settings.kt | MUST | |
| One turn every | slider | 12 s | 4–30 s | EXISTS Settings.kt | NICE | |
| Title written around disc | toggle | on | | NEW (design) | MUST | |
| Arc text size | slider | Medium | S / M / L | NEW | LATER | |
| Waveform bar | chips | Waveform | Waveform / Plain line / Thin line | EXISTS (Waves.kt) / NEW options | NICE | |
| Hide time labels after | slider | 3 s | Off–10 s | EXISTS Settings.kt | NICE | |
| Controls pill: customise buttons | link | default | Pick which buttons and order | ROADMAP | NICE | |
| Controls colour | chips | Orange-red | Accent / Orange-red / Cover colour | NEW | LATER | |
| Show quality chip | toggle | on | | NEW | MUST | |
| Show album at right | toggle | on | | NEW (design) | NICE | |
| Auto-scroll long titles | toggle | on | | NEW (design) | NICE | |
| Artist tap action | chips | Page | Open page / Menu always | NEW | LATER | |
| Reactive gradient | toggle | off | Pulses with bass (not on solid #310001) | EXISTS Settings.kt | LATER | |
| Visualizer | picker | off | Bars / Wave / Circle / MilkDrop | ROADMAP | LATER | |
| Double-tap disc | chips | Like | Like / Lyrics / Play-pause | ROADMAP | NICE | |
| Long-press disc | chips | Info | Info / Bookmark / Sleep timer | ROADMAP | LATER | |
| Swipe disc | chips | Lyrics (left) | Lyrics / Change song | ROADMAP | NICE | |
| Keep screen on in player | chips | Off | Off / Always / Only on lyrics | NEW | NICE | |
| Landscape layout | chips | Disc + lyrics | | ROADMAP | LATER | |

### 2.7 Mini player
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Show lyric line in mini player | toggle | on | | EXISTS (behaviour) | NICE | |
| Mini progress line | toggle | on | | NEW | NICE | |
| Swipe for next / prev | toggle | on | | ROADMAP | NICE | |
| Mini player position | chips | Above nav | Above nav / Top | NEW | LATER | |
| Party mode (edges breathe) | toggle | off | | ROADMAP | LATER | |

### 2.8 Lyrics look
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Text size | slider | Medium | S–XL | EXISTS Settings.kt | MUST | |
| Word by word highlight | toggle | on | | EXISTS | MUST | |
| Blur past lines | toggle | on | | EXISTS (design) | NICE | |
| Stretch the sung syllable | toggle | on | | EXISTS Settings.kt | NICE | |
| Breathing dots | toggle | on | | EXISTS Settings.kt | NICE | |
| Alignment | chips | Left | Left / Center | ROADMAP | NICE | |
| Show source line | toggle | on | "Fetched from BetterLyrics…" | NEW (design) | NICE | |
| Sync offset | slider | 0 | ±0.5 s step | ROADMAP | NICE | |
| Translate lyrics | toggle | off | | EXISTS Settings.kt | NICE | |
| Translate to | picker | device language | | EXISTS (Translate.kt) | NICE | |
| Translation engine | picker | Google | Google / DeepL / LibreTranslate / On device / AI | ROADMAP | LATER | |
| Romanize | chips | Off | Under line / Replace / Off | EXISTS (Romanize.kt) | NICE | |
| Lyrics tap to seek | toggle | on | | NEW | NICE | |
| Keep lyrics offline | toggle | off | | ROADMAP | LATER | |
| Floating lyrics (over other apps) | toggle | off | Needs overlay permission | ROADMAP | LATER | |
| Lyrics on lock screen | toggle | off | | ROADMAP | LATER | |

### 2.9 Feel and accessibility
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Haptics | toggle | on | | EXISTS `Prefs.haptics` | MUST | |
| Haptic strength | chips | Normal | Light / Normal / Strong | NEW | LATER | |
| UI sounds | toggle | off | | EXISTS Settings.kt (Sounds.kt) | NICE | |
| Reduce motion | toggle | off | No spin, no particles, no slide | ROADMAP | MUST | |
| Animation speed | chips | Normal | Fast / Normal / Slow | NEW | LATER | |
| Simple mode | toggle | off | Big buttons, basics only | ROADMAP | LATER | |
| Screen-reader labels | – | on | | ROADMAP | MUST | |
| App icon | picker | ykwim | 8 icons | ROADMAP | LATER | |
| Language of the app | picker | System | | NEW | NICE | |
| Date and time format | chips | System | | NEW | LATER | |

---

## 3. PLUGINS

### 3.1 Manage
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Installed plugins | link | – | list, on/off, remove | EXISTS PluginsScreen.kt | MUST | |
| Search plugins | picker | – | | ROADMAP | NICE | |
| Filter by "Can do" | chips | All | Search / Lyrics / Stream / Login / Cast… | ROADMAP | NICE | |
| Install from file / link / catalog | link | – | .yk .zip plugin.json .js | EXISTS Installer.kt | MUST | |
| Repositories | link | ykwim default | add / remove | EXISTS PluginsScreen.kt | MUST | |
| Health check | link | – | Green / yellow / red | ROADMAP | NICE | |
| Developer mode | toggle | off | Install over Wi-Fi, live console | ROADMAP | LATER | |
| Verified repos badge | toggle | on | Warn on unsigned | ROADMAP | NICE | |

### 3.2 Priority (who answers first)
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| General order | link | – | drag | EXISTS | MUST | |
| Search priority | link | – | drag | EXISTS | MUST | |
| Lyrics sources order | link | BetterLyrics, Kugou, NetEase, LRCLIB | drag | EXISTS Settings.kt | MUST | |
| Prefer word-synced lyrics | toggle | on | | ROADMAP | NICE | |
| Stream source order | link | – | drag | EXISTS | MUST | |
| Cover / metadata order | link | – | drag | ROADMAP | LATER | |
| Fallback on failure | toggle | on | Try next plugin | NEW | MUST | |
| Search everywhere (all sources) | toggle | off | Slower, merges results | ROADMAP | NICE | |

### 3.3 Updates
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Check for updates | chips | 2x a day | Off / Daily / 2x / Weekly | EXISTS Updates.kt | MUST | |
| Update by themselves | toggle | off | Only when nothing plays | EXISTS | NICE | |
| Only on Wi-Fi | toggle | on | | ROADMAP | NICE | |
| Update all | link | – | | EXISTS | MUST | |
| Roll back | link | – | Per plugin | ROADMAP | LATER | |

### 3.4 Per-plugin (inside the plugin page)
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Plugin on/off | toggle | on | | EXISTS | MUST | |
| Plugin own settings (form) | varies | – | Built from manifest | EXISTS Declarative.kt | MUST | |
| Passwords, cookies, tokens | picker | – | Encrypted | EXISTS | MUST | |
| Log of calls and last error | link | – | | EXISTS | MUST | |
| Permissions | toggle x5 | allow | Internet / library / notifications / mic / location | ROADMAP | NICE | |
| Proxy for this plugin | picker | none | | ROADMAP | LATER | |
| Data and battery used this week | link | – | read-only | ROADMAP | LATER | |
| Clear plugin data | link | – | | ROADMAP | NICE | |
| Changelog | link | – | | ROADMAP | LATER | |

### 3.5 Service plugin cards (each appears when installed)
YouTube Music (client order, login), Lyrics, Last.fm / ListenBrainz / Libre.fm (scrobble), Deezer, Radio, Subsonic, Spotify links, Jellyfin / Plex, SMB / WebDAV, Podcasts, AI brain, Cast, Recognition. All use the same form template. Status ROADMAP, LATER (except YouTube Music, Last.fm, Lyrics: EXISTS).
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| YouTube client order | link | auto | Android VR / NewPipe / iOS / YT Music / TV | EXISTS (YouTube plugin) | NICE | |
| Scrobble threshold | slider | 50% | 30 s–100% | NEW | NICE | |
| Scrobble only when online | toggle | off | Queue offline | NEW | LATER | |
| Now-playing to Last.fm | toggle | on | | NEW | LATER | |
| Show "AI" settings only if a brain plugin is on | – | – | | ROADMAP | LATER | |

---

## 4. LIBRARY

### 4.1 Downloads
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Download quality | chips | High | Low / Normal / High / Best | EXISTS `playback.dlQuality` | MUST | SM ("Download in…") |
| Only on Wi-Fi | toggle | off | | EXISTS `playback.dlWifiOnly` | MUST | |
| Auto-download liked | toggle | off | | EXISTS `playback.dlAutoLiked` | MUST | |
| Smart downloads (GB) | slider | off | 0–50 GB | EXISTS `playback.dlSmartGb` | NICE | |
| Keep playlist in sync | toggle | off | per playlist | ROADMAP | NICE | LH |
| Download folder | picker | app | incl. SD card | ROADMAP | NICE | |
| File name template | picker | `{artist} - {title}` | | ROADMAP | LATER | |
| Put cover, tags, lyrics in file | toggle | on | | ROADMAP | NICE | |
| Cut SponsorBlock parts | toggle | off | | ROADMAP | LATER | |
| Upgrade quality when better exists | toggle | off | | ROADMAP | LATER | |
| Download queue (pause / resume / retry) | link | – | | ROADMAP (Downloads.kt) | MUST | LH |
| Max parallel downloads | slider | 2 | 1–5 | NEW | LATER | |
| Delete download when un-liked | toggle | off | | NEW | LATER | |

### 4.2 Cache
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Max cache size | slider | 1 GB | 0.25–20 GB | EXISTS Settings.kt | MUST | |
| Clear cache | link | – | shows MB | EXISTS | MUST | |
| Clear image cache | link | – | | NEW | NICE | |
| Cache priority (never evict) | link | – | | ROADMAP | LATER | |
| Cache lyrics | toggle | on | | NEW | NICE | |

### 4.3 Local files
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Music folders | link | – | add / exclude | ROADMAP | MUST | |
| Ignore short tracks | slider | 30 s | 0–120 s | ROADMAP | NICE | |
| Ignore small files (WhatsApp audio) | toggle | on | | ROADMAP | NICE | |
| Artist / genre separators | chips | `; / feat.` | custom | ROADMAP | NICE | |
| Use folder.jpg | toggle | on | | ROADMAP | LATER | |
| Fetch missing covers | toggle | off | | ROADMAP | LATER | |
| Rescan now | link | – | | ROADMAP | MUST | |
| Tag editor / Auto-tag | link | – | | ROADMAP | LATER | |
| Read CUE sheets | toggle | on | | ROADMAP | LATER | |

### 4.4 Library view (also in Library header)
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Default view | chips | Playlists | Playlists / Albums / Artists / Songs / Folders | NEW | NICE | LH |
| Default sort | picker | Recent | Name / Date added / Plays / Duration / Rating | ROADMAP | NICE | LH |
| List or grid | chips | Grid | | ROADMAP | NICE | LH |
| Search scope default | chips | All | All / Playlists / Albums / Folders | NEW (design) | NICE | LH |
| Pin liked and downloads on top | toggle | on | | NEW | NICE | |
| Show smart lists | toggle | on | | NEW | NICE | |
| Show stats card | toggle | on | | NEW | LATER | |
| Hide songs under N plays | slider | 0 | | NEW | LATER | |

### 4.5 Playlists
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Add new songs at | chips | Top | Top / Bottom | NEW | NICE | SM |
| Ask before adding duplicates | toggle | on | | NEW | NICE | |
| Find duplicates | link | – | whole library | ROADMAP (Dupes.kt) | NICE | |
| Playlist folders | link | – | | ROADMAP | NICE | LH |
| Recently deleted (30 days) | link | – | | ROADMAP | LATER | |
| Sync with YouTube Music | toggle | off | two ways | ROADMAP | LATER | |
| Export all playlists | link | – | .m3u8 / .mepw | EXISTS | NICE | |
| Import playlist | link | – | file / link / CSV | EXISTS | MUST | LH |
| Smart list rules | link | – | Most played, Best rated, Forgotten, Often skipped, Hidden | EXISTS SmartLists.kt | MUST | LH |
| New smart list | link | – | rule builder | ROADMAP (Rules.kt) | NICE | LH |
| Count a play after | slider | 30 s | 10 s–100% | EXISTS (Smart.kt: 30 s or half) | NICE | |

### 4.6 Backup and import
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Back up | link | – | Settings, likes, history, playlists, stats | EXISTS Backup.kt | MUST | |
| Restore | link | – | | EXISTS | MUST | |
| Auto backup | picker | off | Daily / Weekly to folder / Drive / WebDAV | ROADMAP | NICE | |
| Backup password | picker | – | | ROADMAP | LATER | |
| Import from Metrolist / InnerTune / OuterTune | link | – | | EXISTS Metrolist.kt | NICE | |
| Import from other apps | link | – | Spotify data, Last.fm, Takeout, Namida, CSV | ROADMAP | LATER | |
| Export everything (JSON) | link | – | | ROADMAP | LATER | |
| Export stats (CSV / JSON) | link | – | | ROADMAP | LATER | |
| Sync devices (LAN) | link | – | | ROADMAP | LATER | |

### 4.7 Queue behaviour (library data)
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Save queue as playlist button | toggle | on | | ROADMAP | NICE | PA |
| Queue history | link | – | | ROADMAP | LATER | |
| Undo clear queue (seconds) | slider | 6 s | | NEW | LATER | |
| Remove played songs from queue | toggle | off | | NEW | LATER | |
| Start fresh queue when playing album | toggle | on | = Several queues | EXISTS | – (merge) | |

### 4.8 Stats
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Collect listening stats | toggle | on | Stays on phone | EXISTS (Smart.kt) | MUST | |
| Show listening clock, streak | toggle | on | | ROADMAP | LATER | |
| Monthly / yearly recap | toggle | on | | ROADMAP | LATER | |
| Receipts style | picker | default | | EXISTS | LATER | |
| Reset stats | link | – | Confirm | NEW | NICE | |

---

## 5. YOU

### 5.1 Account
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| YouTube Music login | link | signed out | | EXISTS Login.kt | MUST | LH (sign-in card) |
| Sign out | link | – | | EXISTS | MUST | |
| Several accounts / quick switch | link | – | | ROADMAP | LATER | |
| Profiles (kids profile with PIN) | link | – | | ROADMAP | LATER | |
| Profile name | picker | – | greeting name | EXISTS | MUST | |
| Profile photo | picker | none | | NEW | LATER | |
| Sync likes with account | toggle | on | | EXISTS (behaviour) | NICE | |

### 5.2 Privacy
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Private session | toggle | off | | EXISTS Settings.kt | MUST | PA |
| Private session auto off | chips | Never | 1 h / 6 h / Never | ROADMAP | NICE | |
| App lock (PIN / fingerprint) | toggle | off | | ROADMAP | NICE | |
| Hide title and cover on lock screen | toggle | off | | ROADMAP | NICE | |
| Clear listening history | link | – | Confirm | EXISTS | MUST | |
| Clear search history | link | – | | EXISTS | NICE | |
| Save search history | toggle | on | | NEW | NICE | |
| Don't count for my taste (global rule) | toggle | off | | ROADMAP (per song) | LATER | |
| What plugins can see | link | – | | ROADMAP | LATER | |
| Proxy (HTTP / SOCKS) | picker | off | | ROADMAP | LATER | |
| Secure DNS (DoH) | chips | Off | Off / Cloudflare / Google / Custom | ROADMAP | LATER | |
| Hide from recent apps | toggle | off | | NEW | LATER | |
| Block screenshots | toggle | off | | NEW | LATER | |

### 5.3 Social
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Listen Together: your name | picker | profile name | | EXISTS Together.kt | MUST | |
| Room rules (everyone can add songs / host only) | chips | Host only | | EXISTS | MUST | |
| Ask before people join | toggle | on | | EXISTS | MUST | |
| Chat and reactions | toggle | on | | EXISTS (design) | NICE | |
| Server for rooms | picker | default | custom URL | EXISTS | LATER | |
| Discord rich presence | toggle | off | Own risk | EXISTS Settings.kt (Discord.kt) | NICE | |
| Discord: show cover and time | toggle | on | | ROADMAP | LATER | |
| Scrobbling | link | – | opens plugin | EXISTS | NICE | |
| Show what I'm playing to friends | toggle | off | | ROADMAP | LATER | |

### 5.4 Notifications and outside the app
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Notification buttons | link | like, prev, play, next | pick 4 | ROADMAP | NICE | |
| Show lyric line in notification | toggle | off | | ROADMAP | LATER | |
| Widget style | picker | Cover | Cover / Disc / Lyrics / Stats | EXISTS Widget.kt (extend) | LATER | |
| Android Auto | link | – | | EXISTS AutoLibrary.kt | NICE | |
| New release alerts | toggle | on | followed artists | ROADMAP | NICE | |
| Update alerts (plugins / app) | toggle | on | | NEW | NICE | |
| Open links from other music apps | toggle | on | | ROADMAP | NICE | |
| Quick settings tile | link | – | | ROADMAP | LATER | |

### 5.5 Language and region
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Content country | picker | device | charts, home | ROADMAP | MUST | |
| Content language | picker | device | | ROADMAP | NICE | |
| Lyrics translation language | picker | device | | EXISTS | NICE | |
| App language | picker | System | | NEW | NICE | |

### 5.6 Diagnostics and about
| Setting | Card | Default | Options | Status | Pri | Also |
|---|---|---|---|---|---|---|
| Logs | link | – | filter, share | EXISTS LogsScreen.kt | MUST | |
| Crash reports | link | – | | EXISTS (Log.kt) | MUST | |
| Local brain (counts) | link | – | | EXISTS (Brain.kt) | LATER | |
| Network log | link | – | | ROADMAP | LATER | |
| Database: compact / rebuild | link | – | | ROADMAP | LATER | |
| Diagnostic bundle | link | – | no passwords | ROADMAP | NICE | |
| Debug overlay | toggle | off | | ROADMAP | LATER | |
| Version, licenses | link | – | | NEW | MUST | |
| Check for app update | link | – | | NEW | NICE | |
| Reset all settings | link | – | Confirm | NEW | NICE | |
| Onboarding again | link | – | | NEW | LATER | |

---

## 6. Rejected (do NOT build)

| Idea | Why |
|---|---|
| Download from services with DRM (Spotify, Apple Music, Tidal) | Breaks service terms. Only stream or download what the plugin legally allows. |
| "Unlock premium" or ad-removal for paid services | Paywall bypass. Not our job. |
| Show / hide "explicit" with a lock the app cannot enforce | A kids lock without a PIN is fake safety. Only inside Kids profile with PIN. |
| Always-on visualizer / reactive gradient by default | Battery killer. Keep it off, and off in power-save. |
| Background mic "always listening" for recognition | Privacy and battery. Mic only on button press (already in roadmap). |
| Auto-send stats to a server | Against "everything stays on the phone". Only manual export. |
| Many different bottom-bar layouts | Confusing; the design has one. Keep style option only (pill / icons). |
| Per-screen theme colours | Palette soup. One theme, one accent. |
| Changing the waveform with effects | The owner said no. Waveform stays the same. |
| Extreme crossfade values (>12 s) | Sounds broken. Cap at 12 s. |
| Setting "audio buffer ms" for everyone | Easy to break playback. Hide under Developer mode if ever. |
| Separate "Wi-Fi only" switch for each feature | Too many. Use one "Mobile data" rule in Quality and let downloads/cache read it. |
| Second copies of the same pref (e.g. sleep timer in Settings and in PA with different values) | One pref, one logic. See Also column. |
| Third-party auto-login scraping cookies from other apps | Security and terms. Login only via plugin web form. |

---

## 7. Top 3 cards per category (put first on screen)

| Category | Card 1 | Card 2 | Card 3 |
|---|---|---|---|
| Sound | Same volume for every song | Crossfade | Streaming quality |
| Look | Theme + accent (colour chips) | Banner and greeting | Spin the cover (and speed) |
| Plugins | Installed plugins (with health dots) | Lyrics sources order | Check for updates |
| Library | Download quality + Wi-Fi only | Max cache size | Backup and restore |
| You | YouTube Music account | Private session | Content country / language |

(The existing design already puts Mono and Modifiers first in Sound. Keep Mono first, because it is in the owner's render, then these three.)

---

## 8. How settings search should match

Rules:
1. Search all titles, subtitles, option names and the synonyms below. Case-insensitive, ignore accents (so "equalização" = "equalizacao").
2. Word start match first, then contains, then synonyms, then typo tolerance (1 letter).
3. A result shows: category icon, title, and a one-line path ("Sound › Volume"). Tap = jump and flash the card for 1 s.
4. Show a result per card, not per category. Max 8, then "show more".
5. Recent searches stay for 5 items. Empty state: the 5 most used settings.
6. Portuguese terms must work too (owner reads PT): "volume igual", "graves", "tema escuro", "letra", "baixar".

| Search word | Also finds |
|---|---|
| crossfade, fade | gapless, transitions, mix, fade between songs, smart fade |
| gapless | crossfade, album, live album |
| dark, black, night | AMOLED, theme, pure black, Material You |
| light, white | theme, daylight, palette |
| colour, color | accent, palette, cover colours, gradient |
| red | background gradient, accent |
| volume, loud | normalize, ReplayGain, limiter, protect my ears, same volume |
| quiet, silence | skip silence, fade |
| bass, graves | bass boost, equalizer, loudness |
| eq, equalizer, preset | AutoEq, bands, treble |
| speed, tempo, rate | pitch, tone, nightcore, slowed, speed per song |
| pitch, tone, key | semitones, pitch follows speed |
| nightcore, slowed, reverb, 8D | modifiers, effects |
| rain, noise, ambient | white noise, brown noise, sleep |
| sleep, timer, bedtime | alarm, end of song, shake |
| quality, bitrate, hi-res, FLAC, lossless | codec, Opus, AAC, data saver, sound path |
| data, mobile, cellular | data saver, Wi-Fi only, mobile quality |
| wifi, wi-fi | Wi-Fi only, quality on Wi-Fi |
| offline, download, baixar | download quality, auto-download, smart downloads, cache |
| cache, storage, space | max cache, clear cache, download folder |
| lyrics, letra | sources, translate, romanize, sync offset, text size |
| translate, traduzir | lyrics translation, engine |
| spin, disc, vinyl, rotate | spin the cover, player style |
| cover, art, capa | square covers, cover colours, folder.jpg |
| font, size, text | interface size, text size, bold |
| animation, motion | reduce motion, tab animation, spin |
| haptics, vibration, vibrar | haptic strength |
| sound effects, click | UI sounds |
| home, start, startup | start on, shelves, banner, greeting |
| name, greeting | your name, greeting style |
| banner, header, photo | banner picture |
| shuffle, random | smart shuffle, shuffle style |
| repeat, loop | repeat, loop a part |
| radio, autoplay, similar | autoplay radio, mood, skip-aware radio |
| hide, block, never play | hidden songs, blocked artists, snoozed, content filters |
| explicit, clean | explicit content, kids |
| privacy, incognito, private | private session, app lock, history |
| history | clear history, save search history |
| login, account, sign in | YouTube Music, profiles, sign out |
| scrobble, last.fm | scrobbling, threshold |
| discord, presence | Discord rich presence |
| together, party, room, friends | Listen Together, chat |
| plugin, source, extension | installed plugins, repos, priority |
| update, version | plugin updates, check for update, about |
| backup, restore, export, import, migrate | backup, Metrolist import, export JSON |
| playlist | duplicates, sync, add new songs at, folders |
| local, files, SD, folder | music folders, rescan, separators |
| bluetooth, headphones, car, fone | pause on unplug, resume on connect, per-device rules, output |
| call, notification | pause on calls, audio focus |
| lock screen, notification | hide cover on lock screen, notification buttons |
| widget | widget style |
| language, idioma, region, country | app language, content language, country |
| bug, crash, log, debug | logs, crash reports, diagnostic bundle |
| reset | reset effects, reset all, reset stats |
| accessibility, big, simple | simple mode, high contrast, interface size |
| battery | reduce motion, visualizer, party mode |
