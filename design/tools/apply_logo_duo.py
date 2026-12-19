#!/usr/bin/env python3
"""
Apply the DuoAImon D mark to Android.

Source: design/source/duoaimon/D_1024.png (the brand pack's dark tile, 1024x1024).
- keep the original tile (dark ground + gradient D); place it at 76dp on the 108dp canvas
  (D content ends up ~56dp wide, max radius 35.4dp, inside the 72dp visible circle)
- splash: the same tile on a dark disc
- no monochrome layer (the wordmark pack has no simplified glyph; coloured icon is used)

Run with the workspace Python (Pillow):
  python3 \
      design/tools/apply_logo_duo.py
"""

import pathlib

from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parents[2]
SRC = ROOT / "design" / "source" / "duoaimon" / "D_1024.png"
PREVIEW = ROOT / "design" / "preview"
RES = ROOT / "app" / "res"

DENSITIES = [("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)]
SPLASH = [("mdpi", 96), ("hdpi", 144), ("xhdpi", 192), ("xxhdpi", 288), ("xxxhdpi", 384)]
TILE_DP = 76.0
SPLASH_RATIO = 0.80
BG = (0, 2, 20)


def load() -> Image.Image:
    return Image.open(SRC).convert("RGBA")


def foreground(tile: Image.Image, size: int) -> Image.Image:
    width = int(size * TILE_DP / 108)
    art = tile.resize((width, width), Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(art, ((size - width) // 2, (size - width) // 2))
    return canvas


def splash(tile: Image.Image, size: int) -> Image.Image:
    width = int(size * SPLASH_RATIO)
    art = tile.resize((width, width), Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(art, ((size - width) // 2, (size - width) // 2))
    return canvas


def preview(tile: Image.Image) -> None:
    PREVIEW.mkdir(parents=True, exist_ok=True)
    S = 1024
    width = int(S * TILE_DP / 108)
    master = Image.new("RGBA", (S, S), BG + (255,))
    art = tile.resize((width, width), Image.LANCZOS)
    master.alpha_composite(art, ((S - width) // 2, (S - width) // 2))
    master.convert("RGB").save(PREVIEW / "current-icon.png")
    master.resize((512, 512), Image.LANCZOS).convert("RGB").save(PREVIEW / "current-icon-512.png")

    sheet = Image.new("RGB", (960, 300), (233, 232, 226))
    x = 24
    for size in (240, 192, 144, 108, 72, 48, 32):
        d = int(size * 72 / 108)
        tile_img = master.resize((size, size), Image.LANCZOS)
        off = (size - d) // 2
        crop = tile_img.crop((off, off, off + d, off + d))
        mask = Image.new("L", (d, d), 0)
        ImageDraw.Draw(mask).ellipse((0, 0, d - 1, d - 1), fill=255)
        circle = Image.new("RGB", (d, d), (233, 232, 226))
        circle.paste(crop, (0, 0), mask)
        sheet.paste(circle, (x, 250 - d))
        x += d + 24
    sheet.save(PREVIEW / "current-icon-ladder.png")


def main() -> None:
    tile = load()
    for density, size in DENSITIES:
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        foreground(tile, size).save(folder / "ic_launcher_foreground.png")
    for density, size in SPLASH:
        folder = RES / f"drawable-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        splash(tile, size).save(folder / "splash_logo.png")
    preview(tile)
    print(f"tile {tile.size}, tile {TILE_DP}dp on 108dp, splash {int(SPLASH_RATIO*100)}%")


if __name__ == "__main__":
    main()
