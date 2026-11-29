#!/usr/bin/env python3
"""Builds app/src/main/assets/logo_index.tsv.gz from the iptv-org database (https://github.com/iptv-org/api).

Usage: python3 tools/build_logo_index.py <dir containing channels.json and logos.json>
       (git clone --depth 1 --branch gh-pages https://github.com/iptv-org/api)

Each line is "key<TAB>logo url". Keys are the lowercased iptv-org channel id and the normalized
channel name / alternative names. normalize() must stay identical to LogoDirectory.normalize() in Kotlin.
"""
import gzip, json, os, re, sys, unicodedata

STRIP = re.compile(r"\[.*?\]|\(.*?\)|\b(hd|fhd|uhd|sd|4k|8k|hevc|h265|h264|1080p|1080i|720p|2160p|backup|alt)\b")
PREFIX = re.compile(r"^[a-z]{2,3}\s*[:|]\s*")

def normalize(name: str) -> str:
    s = unicodedata.normalize("NFKD", name).encode("ascii", "ignore").decode().lower()
    s = PREFIX.sub("", s.strip())
    s = STRIP.sub(" ", s)
    return re.sub(r"[^a-z0-9]", "", s)

FORMAT_RANK = {"PNG": 0, "JPEG": 1, "WebP": 2, "GIF": 3, "SVG": 4, None: 5, "AVIF": 9}

def main(src: str) -> None:
    channels = json.load(open(os.path.join(src, "channels.json")))
    logos = json.load(open(os.path.join(src, "logos.json")))
    best = {}
    for l in logos:
        if not l.get("url"):
            continue
        rank = (l.get("feed") is not None, not l.get("in_use", True), FORMAT_RANK.get(l.get("format"), 5), -(l.get("width") or 0))
        cur = best.get(l["channel"])
        if cur is None or rank < cur[0]:
            best[l["channel"]] = (rank, l["url"])
    index = {}
    for c in channels:
        if c.get("closed") or c["id"] not in best:
            continue
        url = best[c["id"]][1]
        index.setdefault(c["id"].lower(), url)
        for n in [c["name"], *c.get("alt_names", [])]:
            k = normalize(n)
            if k:
                index.setdefault(k, url)
    out = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "logo_index.tsv.gz")
    with gzip.open(out, "wt", encoding="utf-8") as f:
        for k, v in index.items():
            f.write(f"{k}\t{v}\n")
    print(f"{len(index)} keys -> {out} ({os.path.getsize(out)//1024} KB)")

if __name__ == "__main__":
    main(sys.argv[1])
