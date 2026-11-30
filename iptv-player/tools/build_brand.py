#!/usr/bin/env python3
"""Builds every brand asset of IPTV Unlocked from the source logo (design/brand/logo_source.jpg).

Outputs: launcher icons (legacy + adaptive), notification icon, Android TV banner, in-app symbol / wordmark,
store icon 512 and feature graphic 1024x500. Run from the iptv-player folder: python3 tools/build_brand.py
"""
import os

import numpy as np
from PIL import Image, ImageDraw

SRC = "design/brand/logo_source.jpg"
RES = "app/src/main/res"
STORE = "design/brand/store"
CARD = np.array([0x12, 0x23, 0x33], float)       # background of the logo card
BG = (0x0B, 0x14, 0x1D)                          # app background
SURFACE = (0x12, 0x23, 0x33)
SYMBOL_BOX = (685, 469, 1363, 1152)              # padlock + play
IPTV_BOX = (565, 1215, 1484, 1437)
UNLOCKED_BOX = (565, 1479, 1484, 1603)


def key_out(img: Image.Image, box) -> Image.Image:
    """Crops [box] and turns the card background into transparency (soft edges, colours un-blended)."""
    c = np.asarray(img.crop(box)).astype(float)
    d = np.sqrt(((c - CARD) ** 2).sum(2))
    alpha = np.clip((d - 18) / (70 - 18), 0, 1)[..., None]
    col = np.where(alpha > 0.01, (c - (1 - alpha) * CARD) / np.maximum(alpha, 0.01), 0)
    out = Image.fromarray(np.dstack([np.clip(col, 0, 255), alpha[..., 0] * 255]).astype(np.uint8), "RGBA")
    return out.crop(out.getbbox())


def fit(img: Image.Image, w: int, h: int) -> Image.Image:
    s = min(w / img.width, h / img.height)
    return img.resize((max(1, round(img.width * s)), max(1, round(img.height * s))), Image.LANCZOS)


def on_canvas(size, color, items):
    canvas = Image.new("RGBA", size, color)
    for img, (x, y) in items:
        canvas.alpha_composite(img, (round(x), round(y)))
    return canvas


def rounded_square(size: int, color, radius_ratio=0.22) -> Image.Image:
    big = size * 4
    m = Image.new("L", (big, big), 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, big - 1, big - 1), radius=int(big * radius_ratio), fill=255)
    m = m.resize((size, size), Image.LANCZOS)
    out = Image.new("RGBA", (size, size), color + (255,))
    out.putalpha(m)
    return out


def main():
    src = Image.open(SRC).convert("RGB")
    symbol = key_out(src, SYMBOL_BOX)
    iptv = key_out(src, IPTV_BOX)
    unlocked = key_out(src, UNLOCKED_BOX)

    # Wordmark: "IPTV" over "UNLOCKED", as in the logo.
    gap = round(iptv.height * 0.22)
    wm = Image.new("RGBA", (max(iptv.width, unlocked.width), iptv.height + gap + unlocked.height), (0, 0, 0, 0))
    wm.alpha_composite(iptv, ((wm.width - iptv.width) // 2, 0))
    wm.alpha_composite(unlocked, ((wm.width - unlocked.width) // 2, iptv.height + gap))

    os.makedirs(f"{RES}/drawable-nodpi", exist_ok=True)
    fit(symbol, 384, 384).save(f"{RES}/drawable-nodpi/brand_symbol.png", optimize=True)
    fit(wm, 640, 640).save(f"{RES}/drawable-nodpi/brand_wordmark.png", optimize=True)

    # Launcher icons. Adaptive foreground: symbol inside the 66/108 safe zone; background: card colour.
    densities = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
    for name, k in densities.items():
        os.makedirs(f"{RES}/mipmap-{name}", exist_ok=True)
        layer = round(108 * k)
        sym = fit(symbol, round(layer * 0.56), round(layer * 0.56))
        fg = on_canvas((layer, layer), (0, 0, 0, 0), [(sym, ((layer - sym.width) / 2, (layer - sym.height) / 2))])
        fg.save(f"{RES}/mipmap-{name}/ic_launcher_foreground.png", optimize=True)
        size = round(48 * k)
        icon = rounded_square(size, SURFACE)
        sym = fit(symbol, round(size * 0.70), round(size * 0.70))
        icon.alpha_composite(sym, ((size - sym.width) // 2, (size - sym.height) // 2))
        icon.save(f"{RES}/mipmap-{name}/ic_launcher.png", optimize=True)
        # Notification icon: white silhouette (Android tints it).
        n = round(24 * k)
        a = fit(symbol, round(n * 0.9), round(n * 0.9)).getchannel("A")
        white = Image.new("RGBA", a.size, (255, 255, 255, 0))
        white.putalpha(a)
        stat = on_canvas((n, n), (0, 0, 0, 0), [(white, ((n - a.width) / 2, (n - a.height) / 2))])
        os.makedirs(f"{RES}/drawable-{name}", exist_ok=True)
        stat.save(f"{RES}/drawable-{name}/ic_stat_logo.png", optimize=True)

    # Android TV banner 320x180 dp (xhdpi 640x360): symbol + wordmark side by side.
    w, h = 640, 360
    sym = fit(symbol, 230, 230)
    word = fit(wm, 300, 190)
    total = sym.width + 36 + word.width
    banner = on_canvas((w, h), BG + (255,), [
        (sym, ((w - total) / 2, (h - sym.height) / 2)),
        (word, ((w - total) / 2 + sym.width + 36, (h - word.height) / 2)),
    ])
    banner.convert("RGB").save(f"{RES}/drawable-xhdpi/tv_banner.png", optimize=True)

    # Store: icon 512 (no text: stores ask for a simple symbol) and feature graphic 1024x500.
    os.makedirs(STORE, exist_ok=True)
    icon = Image.new("RGBA", (512, 512), SURFACE + (255,))
    sym = fit(symbol, 360, 360)
    icon.alpha_composite(sym, ((512 - sym.width) // 2, (512 - sym.height) // 2))
    icon.convert("RGB").save(f"{STORE}/icon-512.png", optimize=True)
    sym = fit(symbol, 330, 330)
    word = fit(wm, 460, 300)
    total = sym.width + 60 + word.width
    fg = on_canvas((1024, 500), BG + (255,), [
        (sym, ((1024 - total) / 2, (500 - sym.height) / 2)),
        (word, ((1024 - total) / 2 + sym.width + 60, (500 - word.height) / 2)),
    ])
    fg.convert("RGB").save(f"{STORE}/feature-graphic-1024x500.png", optimize=True)


if __name__ == "__main__":
    main()
