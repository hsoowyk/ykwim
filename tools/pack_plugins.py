#!/usr/bin/env python3
"""Builds ykwim's default plugin repository into dist/plugins: .yk packages + index.json.

Run from the repo root after `./gradlew :plugin-youtube:assembleRelease :plugin-lyrics:assembleRelease`.
A .yk package is a zip with plugin.json at the root, named NAME_SEPARATED.yk.TYPE.
"""
import json, os, shutil, sys, zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "dist", "plugins")
MEO = sys.argv[1] if len(sys.argv) > 1 else None  # optional: meofishes/assets/plugins

# (package name, type, folder with plugin.json, extra files {zip name: path}, recommended)
NATIVE = [
    ("youtube_music", "src", "plugin-youtube", {"plugin.apk": "plugin-youtube/build/outputs/apk/release/plugin-youtube-release.apk"}, True),
    ("ykwim_lyrics", "fnt", "plugin-lyrics", {"plugin.apk": "plugin-lyrics/build/outputs/apk/release/plugin-lyrics-release.apk"}, True),
]
# ykwim's own script plugins: plugins-src/<package name>/ (type = first type).
OWN = [
    ("spotify_links", "src"), ("lastfm", "evt"),
    # roadmap 1: new plugins, all off by default
    ("soundcloud", "src"), ("bandcamp", "src"),
]
# meofishes plugins that run on Android as they are (declarative / script).
MEOFISHES = [("deezer", "src"), ("radio_browser", "src", "radio-browser"), ("listenbrainz", "evt"), ("subsonic", "src")]


def pack(name, typ, manifest, files):
    fn = f"{name}.yk.{typ}"
    assert typ in manifest["types"], fn
    with zipfile.ZipFile(os.path.join(OUT, fn), "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("plugin.json", json.dumps(manifest, indent=2, ensure_ascii=False))
        for arc, path in files.items():
            z.write(path, arc)
    return fn


def entry(m, fn, rec):
    return {"kind": "plugin", "id": m["id"], "name": m["name"], "version": m["version"], "author": m.get("author", ""),
            "description": m.get("description", ""), "types": m["types"], "runtime": m.get("runtime", ""),
            "url": fn, "recommended": rec}


def main():
    shutil.rmtree(OUT, ignore_errors=True)
    os.makedirs(OUT)
    entries = []
    for name, typ, folder, files, rec in NATIVE:
        m = json.load(open(os.path.join(ROOT, folder, "plugin.json")))
        fn = pack(name, typ, m, {k: os.path.join(ROOT, v) for k, v in files.items()})
        entries.append(entry(m, fn, rec))
    for name, typ in OWN:
        d = os.path.join(ROOT, "plugins-src", name)
        m = json.load(open(os.path.join(d, "plugin.json")))
        fn = pack(name, typ, m, {f: os.path.join(d, f) for f in os.listdir(d) if f != "plugin.json"})
        entries.append(entry(m, fn, False))
    if MEO:
        for t in MEOFISHES:
            name, typ = t[0], t[1]
            d = os.path.join(MEO, t[2] if len(t) > 2 else name)
            m = json.load(open(os.path.join(d, "plugin.json")))
            m["author"] = m.get("author", "") + " (via meofishes)"
            extra = {f: os.path.join(d, f) for f in os.listdir(d) if f != "plugin.json"}
            fn = pack(name, typ, m, extra)
            entries.append(entry(m, fn, False))
    index = {"name": "ykwim plugins", "description": "ykwim's default plugin repository.", "api": 1, "entries": entries}
    json.dump(index, open(os.path.join(OUT, "index.json"), "w"), indent=2, ensure_ascii=False)
    for e in entries:
        print(f"{e['url']:32} {os.path.getsize(os.path.join(OUT, e['url'])):>9}  {'★' if e['recommended'] else ''}")


main()
