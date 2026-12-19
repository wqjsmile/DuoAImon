#!/usr/bin/env python3
"""
Apply the playful AIHot logo (speech bubbles + wordmark) to Android.

Source: design/source/logo-aihot-playful-mark.png (1508x1063, transparent)
- logo width 60dp on the 108dp adaptive canvas (max radius 35.4dp, inside the 72dp visible circle)
- background: warm cream gradient (matches the logo's cream accents)
- splash: transparent mark on a cream disc
- no monochrome layer: the wordmark's counters/pastel accents do not survive a single-colour
  silhouette (theme icon falls back to the coloured icon)

Run with the workspace Python (Pillow):
  python3 \
      design/tools/apply_logo_playful.py
"""

import pathlib

from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parents[2]
SRC = ROOT / "design" / "source" / "logo-aihot-playful-mark.png"
PREVIEW = ROOT / "design" / "preview"
RES = ROOT / "app" / "res"

DENSITIES = [("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)]
SPLASH = [("mdpi", 96), ("hdpi", 144), ("xhdpi", 192), ("xxhdpi", 288), ("xxxhdpi", 384)]
LOGO_DP = 62.0
SPLASH_RATIO = 0.70
CANVAS = 1024
CREAM_TOP = (253, 247, 237)
CREAM_BOTTOM = (251, 234, 216)


def load() -> Image.Image:
    return Image.open(SRC).convert("RGBA")


def cream_master(logo: Image.Image) -> Image.Image:
    import numpy as np

    rows = np.linspace(0, 1, CANVAS)[:, None]
    top = np.array(CREAM_TOP, float)
    bottom = np.array(CREAM_BOTTOM, float)
    column = (top[None, :] * (1 - rows) + bottom[None, :] * rows).astype("uint8")
    background = Image.fromarray(np.repeat(column[:, None, :], CANVAS, axis=1), "RGB").convert("RGBA")
    width = int(CANVAS * LOGO_DP / 108)
    height = int(logo.height * width / logo.width)
    art = logo.resize((width, height), Image.LANCZOS)
    background.alpha_composite(art, ((CANVAS - width) // 2, (CANVAS - height) // 2))
    return background


def foreground(logo: Image.Image, size: int) -> Image.Image:
    width = int(size * LOGO_DP / 108)
    height = int(logo.height * width / logo.width)
    art = logo.resize((width, height), Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(art, ((size - width) // 2, (size - height) // 2))
    return canvas


def splash(logo: Image.Image, size: int) -> Image.Image:
    width = int(size * SPLASH_RATIO)
    height = int(logo.height * width / logo.width)
    art = logo.resize((width, height), Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(art, ((size - width) // 2, (size - height) // 2))
    return canvas


def preview(icon: Image.Image) -> None:
    PREVIEW.mkdir(parents=True, exist_ok=True)
    icon.convert("RGB").save(PREVIEW / "current-icon.png")
    icon.resize((512, 512), Image.LANCZOS).convert("RGB").save(PREVIEW / "current-icon-512.png")

    sheet = Image.new("RGB", (960, 300), (233, 232, 226))
    x = 24
    for size in (240, 192, 144, 108, 72, 48, 32):
        d = int(size * 72 / 108)
        tile = icon.resize((size, size), Image.LANCZOS)
        off = (size - d) // 2
        crop = tile.crop((off, off, off + d, off + d))
        mask = Image.new("L", (d, d), 0)
        ImageDraw.Draw(mask).ellipse((0, 0, d - 1, d - 1), fill=255)
        circle = Image.new("RGB", (d, d), (233, 232, 226))
        circle.paste(crop, (0, 0), mask)
        sheet.paste(circle, (x, 250 - d))
        x += d + 24
    sheet.save(PREVIEW / "current-icon-ladder.png")


def main() -> None:
    logo = load()
    for density, size in DENSITIES:
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        foreground(logo, size).save(folder / "ic_launcher_foreground.png")
    for density, size in SPLASH:
        folder = RES / f"drawable-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        splash(logo, size).save(folder / "splash_logo.png")
    preview(cream_master(logo))
    print(f"mark {logo.size}, foreground {LOGO_DP}dp on 108dp, splash {int(SPLASH_RATIO*100)}%")


if __name__ == "__main__":
    main()
