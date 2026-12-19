#!/usr/bin/env python3
"""
Apply the chosen AIHOT icon (concept A, "Heat Ring") to the Android resources.

Inputs (rendered by render.sh):
  design/render/a-heat-ring-mark.png   1024 transparent mark (ring + three heat bars + halo)

Outputs:
  app/res/mipmap-*/ic_launcher_foreground.png   adaptive foreground, 108dp canvas per density
  app/res/mipmap-*/ic_launcher_monochrome.png   Android 13 themed-icon silhouette
  app/res/drawable-*/splash_logo.png            launch screen mark, 96dp canvas per density
  design/preview/icon-masks.png                 how the launcher masks it (circle / squircle / small sizes)

The mark is designed inside the 66dp adaptive-icon safe zone (ring outer diameter ≈ 63dp of 108dp).
"""

import argparse
import pathlib

from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parents[2]
RENDER = ROOT / "design" / "render"
RES = ROOT / "app" / "res"
PREVIEW = ROOT / "design" / "preview"

DENSITIES = [("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)]
SPLASH = [("mdpi", 96), ("hdpi", 144), ("xhdpi", 192), ("xxhdpi", 288), ("xxxhdpi", 384)]
BG = (10, 18, 22, 255)  # #0a1216, close to the artwork's ground


def load_mark(slug: str) -> Image.Image:
    path = RENDER / f"{slug}-mark.png"
    if not path.exists():
        raise SystemExit(f"missing {path}; run: bash design/tools/render.sh")
    mark = Image.open(path).convert("RGBA")
    if mark.size != (1024, 1024):
        mark = mark.resize((1024, 1024), Image.LANCZOS)
    return mark


def monochrome(mark: Image.Image) -> Image.Image:
    """White silhouette with the halo knocked out, for Android 13 themed icons."""
    alpha = mark.split()[3]
    alpha = alpha.point(lambda a: 0 if a < 36 else min(255, int((a - 36) * 1.8)))
    mono = Image.new("RGBA", mark.size, (255, 255, 255, 0))
    mono.putalpha(alpha)
    return mono


def write_density_icons(mark: Image.Image, mono: Image.Image) -> None:
    for density, size in DENSITIES:
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        mark.resize((size, size), Image.LANCZOS).save(folder / "ic_launcher_foreground.png")
        mono.resize((size, size), Image.LANCZOS).save(folder / "ic_launcher_monochrome.png")


def write_splash(mark: Image.Image) -> None:
    bbox = mark.getbbox()
    core = mark.crop(bbox) if bbox else mark
    for density, size in SPLASH:
        folder = RES / f"drawable-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        target = int(size * 0.88)
        scaled = core.resize((target, target), Image.LANCZOS)
        canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        canvas.alpha_composite(scaled, ((size - target) // 2, (size - target) // 2))
        canvas.save(folder / "splash_logo.png")


def mask_preview(mark: Image.Image) -> None:
    """Render the icon under the three launcher shapes + a size ladder (for the design doc)."""
    PREVIEW.mkdir(parents=True, exist_ok=True)
    cell = 420
    sheet = Image.new("RGBA", (cell * 3 + 80, cell + 300), (233, 232, 226, 255))

    def tile(radius: int | None) -> Image.Image:
        fg = mark.resize((cell, cell), Image.LANCZOS)
        base = Image.new("RGBA", (cell, cell), BG)
        base.alpha_composite(fg)
        mask = Image.new("L", (cell, cell), 0)
        draw = ImageDraw.Draw(mask)
        if radius is None:
            draw.ellipse((0, 0, cell, cell), fill=255)
        else:
            draw.rounded_rectangle((0, 0, cell - 1, cell - 1), radius=radius, fill=255)
        out = Image.new("RGBA", (cell, cell), (0, 0, 0, 0))
        out.paste(base, (0, 0), mask)
        return out

    for i, (radius, label) in enumerate([(None, "circle"), (104, "squircle"), (56, "rounded")]):
        sheet.alpha_composite(tile(radius), (40 + i * (cell + 20), 40))

    # size ladder
    ladder = Image.new("RGBA", (cell * 3 + 60, 220), (10, 18, 22, 255))
    x = 30
    for size in (192, 128, 96, 72, 48, 32):
        fg = mark.resize((size, size), Image.LANCZOS)
        ladder.alpha_composite(fg, (x, (220 - size) // 2))
        x += size + 26
    sheet.alpha_composite(ladder, (40, 40 + cell + 30))
    sheet.convert("RGB").save(PREVIEW / "icon-masks.png")


def monochrome_preview(mono: Image.Image) -> None:
    """Show the themed-icon silhouette on the tints Android 13 may apply."""
    PREVIEW.mkdir(parents=True, exist_ok=True)
    cell = 300
    sheet = Image.new("RGBA", (cell * 3 + 80, cell + 40), (233, 232, 226, 255))
    for i, tint in enumerate([(207, 232, 224, 255), (32, 42, 48, 255), (23, 107, 117, 255)]):
        base = Image.new("RGBA", (cell, cell), tint)
        silhouette = Image.new("RGBA", (cell, cell), (255, 255, 255, 0))
        silhouette.putalpha(mono.split()[3].resize((cell, cell), Image.LANCZOS))
        base.alpha_composite(silhouette)
        mask = Image.new("L", (cell, cell), 0)
        ImageDraw.Draw(mask).ellipse((0, 0, cell, cell), fill=255)
        out = Image.new("RGBA", (cell, cell), (0, 0, 0, 0))
        out.paste(base, (0, 0), mask)
        sheet.alpha_composite(out, (40 + i * (cell + 20), 20))
    sheet.convert("RGB").save(PREVIEW / "icon-monochrome.png")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--concept", default="a-heat-ring",
                        help="concept slug: a-heat-ring | b-spark | c-monogram | d-converge")
    args = parser.parse_args()
    mark = load_mark(args.concept)
    mono = monochrome(mark)
    write_density_icons(mark, mono)
    write_splash(mark)
    mask_preview(mark)
    monochrome_preview(mono)
    # A standalone 512px PNG for README / store listings.
    out = RENDER / f"{args.concept}-512.png"
    mark.resize((512, 512), Image.LANCZOS).save(out)
    print("icon assets applied")


if __name__ == "__main__":
    main()
