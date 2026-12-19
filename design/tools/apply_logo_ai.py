#!/usr/bin/env python3
"""
Apply the new AI + flame mark (user-supplied JPEG, background removed) to Android.

Source: design/source/logo-ai-flame-mark.png  (1024x674, transparent)
- logo width 60dp on the 108dp adaptive canvas (max radius 35.7dp, inside the 72dp visible circle)
- background: deep ink radial gradient drawable
- monochrome silhouette for Android 13 themed icons (the flat mark survives it well)
- splash mark: 70% of the drawable canvas, on a dark ink disc

Run with the workspace Python (Pillow):
  python3 \
      design/tools/apply_logo_ai.py
"""

import pathlib

from PIL import Image, ImageDraw, ImageFilter

ROOT = pathlib.Path(__file__).resolve().parents[2]
SRC = ROOT / "design" / "source" / "logo-ai-flame-mark.png"
PREVIEW = ROOT / "design" / "preview"
RES = ROOT / "app" / "res"

DENSITIES = [("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)]
SPLASH = [("mdpi", 96), ("hdpi", 144), ("xhdpi", 192), ("xxhdpi", 288), ("xxxhdpi", 384)]
LOGO_DP = 60.0
SPLASH_RATIO = 0.70
CANVAS = 1024


def load() -> Image.Image:
    return Image.open(SRC).convert("RGBA")


def dark_master(logo: Image.Image) -> Image.Image:
    """Preview composition: deep ink radial ground + the mark at its adaptive size."""
    import numpy as np

    yy, xx = np.mgrid[0:CANVAS, 0:CANVAS]
    d = np.clip(np.sqrt((xx - CANVAS / 2) ** 2 + (yy - CANVAS / 2) ** 2) / (CANVAS * 0.72), 0, 1)
    center = np.array((27, 42, 48), float)
    edge = np.array((7, 13, 16), float)
    arr = (center[None, None, :] * (1 - d[..., None]) + edge[None, None, :] * d[..., None]).astype("uint8")
    icon = Image.fromarray(arr, "RGB").convert("RGBA")
    width = int(CANVAS * LOGO_DP / 108)
    height = int(logo.height * width / logo.width)
    art = logo.resize((width, height), Image.LANCZOS)
    icon.alpha_composite(art, ((CANVAS - width) // 2, (CANVAS - height) // 2))
    return icon


def foreground(logo: Image.Image, size: int) -> Image.Image:
    width = int(size * LOGO_DP / 108)
    height = int(logo.height * width / logo.width)
    art = logo.resize((width, height), Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(art, ((size - width) // 2, (size - height) // 2))
    return canvas


def monochrome(logo: Image.Image) -> Image.Image:
    alpha = logo.split()[3].point(lambda a: 255 if a > 36 else 0)
    alpha = alpha.filter(ImageFilter.GaussianBlur(0.4))
    mono = Image.new("RGBA", logo.size, (255, 255, 255, 0))
    mono.putalpha(alpha)
    return mono


def splash(logo: Image.Image, size: int) -> Image.Image:
    width = int(size * SPLASH_RATIO)
    height = int(logo.height * width / logo.width)
    art = logo.resize((width, height), Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(art, ((size - width) // 2, (size - height) // 2))
    return canvas


def preview(icon: Image.Image, mono: Image.Image) -> None:
    PREVIEW.mkdir(parents=True, exist_ok=True)
    icon.convert("RGB").save(PREVIEW / "current-icon.png")
    icon.resize((512, 512), Image.LANCZOS).convert("RGB").save(PREVIEW / "current-icon-512.png")

    # launcher masks: 72dp of the 108dp canvas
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

    # monochrome on the tints the launcher may apply
    cell = 300
    strip = Image.new("RGB", (cell * 3 + 80, cell + 40), (233, 232, 226))
    for i, tint in enumerate([(207, 232, 224), (20, 28, 32), (23, 107, 117)]):
        base = Image.new("RGB", (cell, cell), tint)
        silhouette = Image.new("RGBA", (cell, cell), (255, 255, 255, 0))
        silhouette.putalpha(mono.split()[3].resize((cell, cell), Image.LANCZOS))
        base.paste(silhouette, (0, 0), silhouette)
        mask = Image.new("L", (cell, cell), 0)
        ImageDraw.Draw(mask).ellipse((0, 0, cell - 1, cell - 1), fill=255)
        out = Image.new("RGB", (cell, cell), (233, 232, 226))
        out.paste(base, (0, 0), mask)
        strip.paste(out, (40 + i * (cell + 20), 20))
    strip.save(PREVIEW / "current-icon-monochrome.png")


def main() -> None:
    logo = load()
    mono = monochrome(logo)
    for density, size in DENSITIES:
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        foreground(logo, size).save(folder / "ic_launcher_foreground.png")
        mono.resize((size, size), Image.LANCZOS).save(folder / "ic_launcher_monochrome.png")
    for density, size in SPLASH:
        folder = RES / f"drawable-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        splash(logo, size).save(folder / "splash_logo.png")
    icon = dark_master(logo)
    preview(icon, mono)
    print(f"mark {logo.size}, foreground {LOGO_DP}dp on 108dp, splash {int(SPLASH_RATIO*100)}%")


if __name__ == "__main__":
    main()
