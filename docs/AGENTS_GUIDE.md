# Working on ykwim in parallel (guide for every agent)

Several agents build features at the same time, each in its own git worktree and branch. One
integrator merges the branches. Follow this so the merges stay easy.

## Ground rules
- Work only inside your worktree folder. Commit on your branch. **Never push**, never touch
  other worktrees, never rewrite history (no rebase/amend of commits that are not yours).
- Before every commit the app must compile. Build ONLY through the shared wrapper, from inside
  your worktree: `/home/user/bin/gw :app:compileReleaseKotlin -q` (plugin modules:
  `/home/user/bin/gw :plugin-youtube:assembleRelease -q`; JVM tests:
  `/home/user/bin/gw :app:testReleaseUnitTest -q`, junit4 is set up). It runs one build at a
  time on the machine and caps memory — parallel builds once ran it out of memory and restarted
  the container. Never call `./gradlew` directly. Commit after every working feature.
- Small commits, one feature each, message in English, ending with:
  ```
  Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
  Claude-Session: https://claude.ai/code/session_01EjqX8sLPEfHrbHcFaFsYYF
  ```
  Never put a model name in code, comments or commits.
- The app has no device here: nothing can be run on Android. Test pure logic with JVM unit tests
  and check network APIs from the shell (curl/node) when you can. Say plainly what is untested.
- The roadmap is `docs/ROADMAP.md` (Portuguese). Items marked 🆕 are what we are building.
- Size budget: the whole APK must stay under 20 MB (it is ~3.3 MB now). Do not add a dependency
  bigger than ~300 KB after R8 without saying why in your report. Heavy things (native codecs,
  ML models, big databases) go to downloadable plugins or are fetched at runtime.

## Where things go (extension points — use them instead of editing shared files)
- **Settings:** put your card composable in your own file and add ONE call inside its category in
  `ui/screens/SettingsExtra.kt`.
- **Screens:** put the screen in your own file; add ONE line to the `when` in `ui/Routes.kt`
  (`"explore" -> ExploreScreen(ctx)`). Open it from anywhere with `Nav.open("explore", arg)`;
  `Nav.back()`, `Nav.player()`, `Nav.lyrics()` also exist.
- **Prefs:** declare your settings in your own file: `object VideoPrefs { val hd = Prefs.pref("video.hd", true) }`.
  Keys are unique app-wide; prefix them with your feature name.
- **Plugin capabilities:** API 3 contracts are in `docs/PLUGIN_API_V3.md`; `Cap` already has
  EXPLORE, CONCERTS, METADATA, RECOGNIZE, TRANSLATE, CHAT, PODCASTS, DEVICES. Call plugins
  through `Plugins.first(cap, method, params)` / `Plugins.call(id, method, params)` /
  `Plugins.providers(cap)`. If you need a new contract, add it to that doc.

## Shared files (edit only when you must, keep the diff small and local)
`AppRoot.kt`, `PlaybackService.kt`, `PlayerConnection.kt`, `Prefs.kt`, `Repo.kt`, `Plugins.kt`,
`Manifest.kt`, `SongMenu.kt`, `MoreSheet.kt`, `PlayerScreen.kt`, `Settings.kt`,
`AndroidManifest.xml`, `build.gradle.kts`. Prefer adding a new file plus a one-line hook.

## UI
- Compose **foundation only** (no Material library). Reuse `ui/components` (`Txt`, `Icon`,
  `SettingCard`, `SwitchRow`, `SliderRow`, `SettingRow`, `Pill`, `EmptyNote`, `press`, `Cover`,
  `SongBanner`…) and `Yk.colors`. A full redesign comes later: keep screens simple and put
  logic outside composables so they are easy to restyle.
- UI text is English. Keep it short and friendly, like the rest of the app.
- Add `contentDescription` to icon-only buttons.

## Your report (final message)
What you built (by roadmap section), what you skipped and why, files you created, every shared
file you edited (and why), new dependencies with size, what is untested, and anything the
integrator must know to merge.
