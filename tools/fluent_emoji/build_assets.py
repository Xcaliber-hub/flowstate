#!/usr/bin/env python3
"""Build the Fluent 3D emoji assets shipped in app/src/main/assets/fluent3d/.

Source: Microsoft Fluent Emoji, https://github.com/microsoft/fluentui-emoji (MIT licence,
Copyright (c) Microsoft Corporation). Only `assets/*/metadata.json` and the `3D/*.png` files are
used.

Every emoji becomes one WebP (with alpha) named after its codepoints: lowercase hex joined by '_',
with U+FE0F removed, e.g. `1f44d_1f3fd.webp`, `31_20e3.webp`, `2764.webp`. Skin-tone variants come
from the Default/Light/Medium-Light/Medium/Medium-Dark/Dark sub-folders, matched to the
`unicodeSkintones` list in metadata.json. The app maps a text cluster to the same key
(see FluentEmojiParser.kt), so the two must agree.

Usage:
  python3 tools/fluent_emoji/build_assets.py                      # streams the repo tarball
  python3 tools/fluent_emoji/build_assets.py --src /path/to/fluentui-emoji
  python3 tools/fluent_emoji/build_assets.py --size 72            # smaller output

Needs Pillow (pip install pillow).
"""
import argparse
import io
import json
import os
import shutil
import sys
import tarfile
import tempfile
import urllib.request
from concurrent.futures import ProcessPoolExecutor

from PIL import Image

TARBALL = "https://codeload.github.com/microsoft/fluentui-emoji/tar.gz/refs/heads/main"
TONE_DIRS = ["Default", "Light", "Medium-Light", "Medium", "Medium-Dark", "Dark"]
TONE_MOD = {"Light": "1f3fb", "Medium-Light": "1f3fc", "Medium": "1f3fd", "Medium-Dark": "1f3fe", "Dark": "1f3ff"}
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
DEFAULT_OUT = os.path.join(ROOT, "app", "src", "main", "assets", "fluent3d")
# The emoji pings (domain/groups/EmojiPings.kt) pop up at about 88 sp in EmojiInbox and would look soft
# scaled up from 96 px, so they also get a 256 px copy in fluent3d_large/. Keep in step with EmojiPings.ALL.
LARGE_KEYS = ["1f525", "1f4aa", "1f44f", "1f4da", "1f3af", "2615", "1f440", "1f634"]
LARGE_SIZE = 256


def key_for(codepoints: str) -> str:
    cps = [c.lower().lstrip("0") or "0" for c in codepoints.replace("-", " ").split()]
    return "_".join(c for c in cps if c != "fe0f")


def fetch_repo(dest: str) -> str:
    """Stream the GitHub tarball and keep only metadata.json and 3D PNGs."""
    print("Downloading", TARBALL, file=sys.stderr)
    with urllib.request.urlopen(TARBALL) as resp:
        with tarfile.open(fileobj=resp, mode="r|gz") as tar:
            for m in tar:
                name = m.name
                if not m.isfile():
                    continue
                if name.endswith("/metadata.json") or ("/3D/" in name and name.endswith(".png")):
                    target = os.path.join(dest, name)
                    os.makedirs(os.path.dirname(target), exist_ok=True)
                    with tar.extractfile(m) as f, open(target, "wb") as out:
                        shutil.copyfileobj(f, out)
    tops = [d for d in os.listdir(dest) if os.path.isdir(os.path.join(dest, d))]
    return os.path.join(dest, tops[0])


def first_png(folder: str):
    d = os.path.join(folder, "3D")
    if not os.path.isdir(d):
        return None
    pngs = sorted(p for p in os.listdir(d) if p.endswith(".png"))
    return os.path.join(d, pngs[0]) if pngs else None


def collect(repo: str):
    jobs = {}  # key -> png path
    assets = os.path.join(repo, "assets")
    for name in sorted(os.listdir(assets)):
        folder = os.path.join(assets, name)
        meta_path = os.path.join(folder, "metadata.json")
        if not os.path.isfile(meta_path):
            continue
        with open(meta_path, encoding="utf-8") as f:
            meta = json.load(f)
        tones = meta.get("unicodeSkintones")
        if tones and os.path.isdir(os.path.join(folder, "Default")):
            for tone_dir, cps in zip(TONE_DIRS, tones):
                png = first_png(os.path.join(folder, tone_dir))
                if not png:
                    continue
                mod = TONE_MOD.get(tone_dir)
                if mod and mod not in cps.lower():
                    print(f"warn: {name}/{tone_dir} codepoints {cps} lack {mod}", file=sys.stderr)
                jobs.setdefault(key_for(cps), png)
            base = key_for(meta["unicode"])
            if base not in jobs:
                png = first_png(os.path.join(folder, "Default"))
                if png:
                    jobs[base] = png
        else:
            png = first_png(folder)
            if png:
                jobs.setdefault(key_for(meta["unicode"]), png)
            else:
                print(f"warn: no 3D png for {name}", file=sys.stderr)
    return jobs


def convert(args):
    key, png, out_dir, size, quality = args
    with Image.open(png) as im:
        im = im.convert("RGBA")
        im.thumbnail((size, size), Image.LANCZOS)
        if im.size != (size, size):  # keep a square canvas
            canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
            canvas.paste(im, ((size - im.width) // 2, (size - im.height) // 2))
            im = canvas
        path = os.path.join(out_dir, key + ".webp")
        im.save(path, "WEBP", quality=quality, method=6, alpha_quality=90)
    return os.path.getsize(path)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", help="local checkout of microsoft/fluentui-emoji (default: download)")
    ap.add_argument("--out", default=DEFAULT_OUT)
    ap.add_argument("--size", type=int, default=96)
    ap.add_argument("--quality", type=int, default=85)
    a = ap.parse_args()

    tmp = None
    repo = a.src
    if not repo:
        tmp = tempfile.mkdtemp(prefix="fluentui-emoji-")
        repo = fetch_repo(tmp)
    try:
        jobs = collect(repo)
        if os.path.isdir(a.out):
            shutil.rmtree(a.out)
        os.makedirs(a.out)
        with ProcessPoolExecutor() as pool:
            sizes = list(pool.map(convert, [(k, p, a.out, a.size, a.quality) for k, p in sorted(jobs.items())], chunksize=32))
        total = sum(sizes)
        print(f"{len(sizes)} emoji, {total / 1024 / 1024:.2f} MB at {a.size}px -> {a.out}")
        large_out = a.out.rstrip("/") + "_large"
        if os.path.isdir(large_out):
            shutil.rmtree(large_out)
        os.makedirs(large_out)
        large = [convert((k, jobs[k], large_out, LARGE_SIZE, a.quality)) for k in LARGE_KEYS if k in jobs]
        missing = [k for k in LARGE_KEYS if k not in jobs]
        if missing:
            print("warn: no source for large keys", missing, file=sys.stderr)
        print(f"{len(large)} large emoji, {sum(large) / 1024:.0f} KB at {LARGE_SIZE}px -> {large_out}")
    finally:
        if tmp:
            shutil.rmtree(tmp, ignore_errors=True)


if __name__ == "__main__":
    main()
