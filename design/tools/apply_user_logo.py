#!/usr/bin/env python3
"""
Apply the user's mascot (flame reading a newspaper) as the AIHOT app icon.

Source: design/source/user-logo-flame-newspaper.png (1254x1254, transparent)
- normalises the near-opaque body (the export has alpha ~252) and keeps anti-aliased edges
- trims the transparent margin, then places the character at 60dp of the 108dp adaptive canvas
  (max radius ≈33.4dp, inside the 72dp visible circle and ~the 66dp safe zone)
- the background is a warm cream gradient (drawable/ic_launcher_background.xml), not a flat colour
- splash mark: 70% of the drawable canvas, on the theme's splash icon background (cream circle)

Run with the workspace Python (it has Pillow):
  python3 \
      design/tools/apply_user_logo.py
"""

import pathlib

from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parents[2]
SRC = ROOT / "design" / "source" / "user-logo-flame-newspaper.png"
PREVIEW = ROOT / "design" / "preview"
RES = ROOT / "app" / "res"

DENSITIES = [("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)]
SPLASH = [("mdpi", 96), ("hdpi", 144), ("xhdpi", 192), ("xxhdpi", 288), ("xxxhdpi", 384)]
CHAR_DP = 60.0          # character height on the 108dp icon canvas
SPLASH_RATIO = 0.70     # character height relative to the splash drawable canvas
CREAM_TOP = (255, 248, 238)
CREAM_BOTTOM = (255, 226, 197)
CANVAS = 1024


def load_character() -> Image.Image:
    image = Image.open(SRC).convert("RGBA")
    # The export stores the body at alpha ≈252; make it fully opaque, keep the soft edge.
    pixels = image.load()
    for y in range(image.height):
        for x in range(image.width):
            r, g, b, a = pixels[x, y]
            if a > 200:
                a = 255
            elif a < 10:
                a = 0
            else:
                a = int((a - 10) * 255 / 190)
            pixels[x, y] = (r, g, b, a)
    return image.crop(image.getbbox())


def cream_master(character: Image.Image) -> Image.Image:
    top = CREAM_TOP
    bottom = CREAM_BOTTOM
    column = Image.new("RGB", (1, CANVAS))
    for y in range(CANVAS):
        t = y / (CANVAS - 1)
        column.putpixel((0, y), tuple(int(top[i] * (1 - t) + bottom[i] * t) for i in range(3)))
    background = column.resize((CANVAS, CANVAS))
    icon = background.convert("RGBA")
    height = int(CANVAS * CHAR_DP / 108)
    width = int(character.width * height / character.height)
    art = character.resize((width, height), Image.LANCZOS)
    icon.alpha_composite(art, ((CANVAS - width) // 2, (CANVAS - height) // 2))
    return icon


def foreground(character: Image.Image, size: int) -> Image.Image:
    height = int(size * CHAR_DP / 108)
    width = int(character.width * height / character.height)
    art = character.resize((width, height), Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(art, ((size - width) // 2, (size - height) // 2))
    return canvas


def splash(character: Image.Image, size: int) -> Image.Image:
    height = int(size * SPLASH_RATIO)
    width = int(character.width * height / character.height)
    art = character.resize((width, height), Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(art, ((size - width) // 2, (size - height) // 2))
    return canvas


def preview(icon: Image.Image) -> None:
    PREVIEW.mkdir(parents=True, exist_ok=True)
    icon.convert("RGB").save(PREVIEW / "current-icon.png")
    icon.resize((512, 512), Image.LANCZOS).convert("RGB").save(PREVIEW / "current-icon-512.png")
    # 72dp launcher mask preview (the adaptive canvas is 108dp, the mask shows 72dp).
    sheet = Image.new("RGB", (900, 320), (233, 232, 226))
    x = 30
    for size in (240, 192, 144, 96, 72, 48, 32):
        tile = icon.resize((size, size), Image.LANCZOS)
        if size >= 48:
            d = int(size * 72 / 108)
            off = (size - d) // 2
            crop = tile.crop((off, off, off + d, off + d))
            mask = Image.new("L", (d, d), 0)
            ImageDraw.Draw(mask).ellipse((0, 0, d - 1, d - 1), fill=255)
            circle = Image.new("RGB", (d, d), (233, 232, 226))
            circle.paste(crop, (0, 0), mask)
            sheet.paste(circle, (x, 240 - d))
            x += d + 24
        else:
            sheet.paste(tile.convert("RGB"), (x, 240 - size))
            x += size + 24
    sheet.save(PREVIEW / "current-icon-ladder.png")


def main() -> None:
    character = load_character()
    for density, size in DENSITIES:
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        foreground(character, size).save(folder / "ic_launcher_foreground.png")
    for density, size in SPLASH:
        folder = RES / f"drawable-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        splash(character, size).save(folder / "splash_logo.png")
    icon = cream_master(character)
    preview(icon)
    print(f"character {character.size}, icon master 1024, {CHAR_DP}dp on 108dp canvas")


if __name__ == "__main__":
    main()
