#!/usr/bin/env python3
"""
DuoAImon D icon with day/night variants, transparent foreground.

Why transparent: the previous version baked a white/ink tile into the adaptive
foreground. Some launchers (vivo is fine, others not) draw that tile at a
different scale/mask, so the D looks oversized. The correct adaptive icon is
background layer + transparent foreground; the launcher then masks/scales both
consistently.

Day:  D from D_light_1254.png, background #fefdff.
Night: D from D_1024.png, background #000214.
D width 52dp on the 108dp canvas (max radius 32.7dp, inside the 66dp safe zone).
Splash D is kept at 50% of its canvas: the Android 12 splash mask needs the same safe-zone discipline as the adaptive icon, otherwise the lower-left tip is cropped.
Splash assets are 288dp base (not 96dp): the system splash renders at ~240dp, so a 96dp PNG was upscaled and blurry. 288dp is downscaled and stays crisp on phones up to xxxhdpi.
"""

import pathlib

from PIL import Image, ImageDraw, ImageFilter

ROOT = pathlib.Path(__file__).resolve().parents[2]
DARK = ROOT / "design" / "source" / "duoaimon" / "D_1024.png"
LIGHT = ROOT / "design" / "source" / "duoaimon" / "D_light_1254.png"
PREVIEW = ROOT / "design" / "preview"
RES = ROOT / "app" / "res"

DENSITIES = [("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)]
SPLASH = [("mdpi", 288), ("hdpi", 432), ("xhdpi", 576), ("xxhdpi", 864), ("xxxhdpi", 1152)]
D_DP = 52.0
SPLASH_RATIO = 0.50


def load(p: pathlib.Path) -> Image.Image:
    return Image.open(p).convert("RGBA")


def extract_mark(img: Image.Image) -> Image.Image:
    """Remove the flat background (flood fill from a corner), keep the D incl. its inner hole."""
    work = img.convert("RGB").copy()
    ImageDraw.floodfill(work, (0, 0), (255, 0, 255), thresh=18)
    w = work.load()
    src = img.load()
    alpha = Image.new("L", img.size, 255)
    ap = alpha.load()
    for y in range(img.height):
        for x in range(img.width):
            if w[x, y] == (255, 0, 255):
                ap[x, y] = 0
    alpha = alpha.filter(ImageFilter.GaussianBlur(0.45))
    out = img.copy()
    out.putalpha(alpha)
    return out.crop(out.getbbox())


def foreground(mark: Image.Image, size: int) -> Image.Image:
    width = int(size * D_DP / 108)
    height = int(mark.height * width / mark.width)
    art = mark.resize((width, height), Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(art, ((size - width) // 2, (size - height) // 2))
    return canvas


def splash(mark: Image.Image, size: int) -> Image.Image:
    width = int(size * SPLASH_RATIO)
    height = int(mark.height * width / mark.width)
    art = mark.resize((width, height), Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(art, ((size - width) // 2, (size - height) // 2))
    return canvas


def masked(icon: Image.Image, cell: int) -> Image.Image:
    d = int(cell * 72 / 108)
    tile = icon.resize((cell, cell), Image.LANCZOS)
    off = (cell - d) // 2
    crop = tile.crop((off, off, off + d, off + d))
    mask = Image.new("L", (d, d), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, d - 1, d - 1), fill=255)
    base = Image.new("RGB", (d, d), (233, 232, 226))
    base.paste(crop, (0, 0), mask)
    return base


def master(mark: Image.Image, bg: tuple[int, int, int], size: int = 1024) -> Image.Image:
    out = Image.new("RGBA", (size, size), bg + (255,))
    art = foreground(mark, size)
    out.alpha_composite(art)
    return out


def main() -> None:
    dark = extract_mark(load(DARK))
    light = extract_mark(load(LIGHT))
    dark.save(ROOT / "design" / "source" / "duoaimon" / "D_mark_dark.png")
    light.save(ROOT / "design" / "source" / "duoaimon" / "D_mark_light.png")

    for density, size in DENSITIES:
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        foreground(light, size).save(folder / "ic_launcher_foreground.png")
        foreground(dark, size).save(folder / "ic_launcher_foreground_night.png")
    for density, size in SPLASH:
        (RES / f"drawable-{density}").mkdir(parents=True, exist_ok=True)
        splash(light, size).save(RES / f"drawable-{density}" / "splash_logo.png")

    PREVIEW.mkdir(parents=True, exist_ok=True)
    day = master(light, (254, 253, 255))
    night = master(dark, (0, 2, 20))
    day.convert("RGB").save(PREVIEW / "current-icon-day.png")
    night.convert("RGB").save(PREVIEW / "current-icon-night.png")
    day.convert("RGB").save(PREVIEW / "current-icon.png")
    pair = Image.new("RGB", (2 * 420 + 30, 450), (233, 232, 226))
    for i, icon in enumerate((day, night)):
        im = masked(icon, 420)
        pair.paste(im, (15 + i * 430 + (420 - im.width) // 2, 15))
    pair.save(PREVIEW / "duo-day-night.png")

    sheet = Image.new("RGB", (960, 300), (233, 232, 226))
    x = 24
    for size in (240, 192, 144, 108, 72, 48, 32):
        im = masked(day, size)
        sheet.paste(im, (x, 250 - im.height))
        x += im.width + 24
    sheet.save(PREVIEW / "current-icon-ladder.png")
    print("transparent day/night foreground + splash generated")


if __name__ == "__main__":
    main()
