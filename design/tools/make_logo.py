#!/usr/bin/env python3
"""
Generate the app-icon concepts for AIHOT and the contact sheet.

Everything is drawn as SVG (1024x1024) and rasterised with headless Chrome, so the
same geometry feeds the design previews and the Android density buckets.

Run:  python3 design/tools/make_logo.py
      bash design/tools/render.sh
"""

import math
import pathlib

ROOT = pathlib.Path(__file__).resolve().parents[2]  # aihot-android/
CONCEPTS = ROOT / "design" / "concepts"
PREVIEW = ROOT / "design" / "preview"
RENDER = ROOT / "design" / "render"

CANVAS = 1024
CX = CY = CANVAS / 2

BG_DEEP = "#070d10"
BG_MID = "#101b20"
CYAN_HI = "#35ecf2"
CYAN = "#12ccd8"
TEAL = "#0a93a8"
TEAL_DEEP = "#056b7b"
PAPER = "#faf9f6"


def polar(r, degrees):
    a = math.radians(degrees)
    return CX + r * math.cos(a), CY + r * math.sin(a)


def arc(r, start_deg, end_deg):
    """Clockwise arc path in screen coordinates (0° = right, 90° = down)."""
    x1, y1 = polar(r, start_deg)
    x2, y2 = polar(r, end_deg)
    sweep = (end_deg - start_deg) % 360
    large = 1 if sweep > 180 else 0
    return f"M {x1:.2f} {y1:.2f} A {r} {r} 0 {large} 1 {x2:.2f} {y2:.2f}"


def defs(gradient_id="stroke", from_color=CYAN_HI, to_color=TEAL_DEEP):
    return f"""
  <defs>
    <linearGradient id="{gradient_id}" gradientUnits="userSpaceOnUse"
        x1="250" y1="210" x2="800" y2="850">
      <stop offset="0" stop-color="{from_color}"/>
      <stop offset="0.55" stop-color="{CYAN}"/>
      <stop offset="1" stop-color="{to_color}"/>
    </linearGradient>
    <radialGradient id="backdrop" cx="50%" cy="42%" r="72%">
      <stop offset="0" stop-color="{BG_MID}"/>
      <stop offset="0.55" stop-color="#0b1418"/>
      <stop offset="1" stop-color="{BG_DEEP}"/>
    </radialGradient>
    <radialGradient id="cyanGlow" cx="50%" cy="50%" r="50%">
      <stop offset="0" stop-color="{CYAN_HI}" stop-opacity="0.55"/>
      <stop offset="1" stop-color="{CYAN_HI}" stop-opacity="0"/>
    </radialGradient>
    <filter id="softGlow" x="-40%" y="-40%" width="180%" height="180%">
      <feGaussianBlur stdDeviation="22"/>
    </filter>
    <filter id="tightGlow" x="-40%" y="-40%" width="180%" height="180%">
      <feGaussianBlur stdDeviation="9"/>
    </filter>
  </defs>"""


def backdrop_rect():
    return f'<rect width="{CANVAS}" height="{CANVAS}" fill="url(#backdrop)"/>'


# --------------------------------------------------------------------------- concepts
def heat_ring_mark():
    """Broken ring + three rising heat bars: sources circulate, heat goes up."""
    gap_center = -45
    gap = 82
    start = gap_center + gap / 2          # -4°
    end = gap_center - gap / 2 + 360      # 275°
    ring = arc(252, start, end)
    bars = []
    for x_off, height, top_color, bottom_color in [
        (-76, 92, TEAL, TEAL_DEEP),
        (0, 148, "#16d7e0", TEAL),
        (76, 204, CYAN_HI, CYAN),
    ]:
        x = CX + x_off
        bottom = CY + 100
        top = bottom - height
        bars.append(
            f'<rect x="{x - 22:.1f}" y="{top:.1f}" width="44" height="{height}" rx="22" '
            f'fill="url(#bar{x_off + 100})"/>'
        )
    bar_defs = "".join(
        f'<linearGradient id="bar{x_off + 100}" x1="0" y1="0" x2="0" y2="1">'
        f'<stop offset="0" stop-color="{top_color}"/><stop offset="1" stop-color="{bottom_color}"/>'
        f'</linearGradient>'
        for x_off, _, top_color, bottom_color in [
            (-76, 92, TEAL, TEAL_DEEP),
            (0, 148, "#16d7e0", TEAL),
            (76, 204, CYAN_HI, CYAN),
        ]
    )
    return f"""
  <defs>{bar_defs}</defs>
  <path d="{ring}" fill="none" stroke="{CYAN}" stroke-width="116" stroke-linecap="round"
      opacity="0.16" filter="url(#softGlow)"/>
  <path d="{ring}" fill="none" stroke="{CYAN_HI}" stroke-width="104" stroke-linecap="round"
      opacity="0.10" filter="url(#tightGlow)"/>
  <path d="{ring}" fill="none" stroke="url(#stroke)" stroke-width="96" stroke-linecap="round"/>
  {''.join(bars)}
"""


def spark_mark():
    """A four-point spark inside a thin broken orbit: the highlight picked out of the noise."""
    gap_center = -45
    gap = 96
    orbit = arc(300, gap_center + gap / 2, gap_center - gap / 2 + 360)
    # Four-point sparkle: long vertical/horizontal points, short diagonals.
    outer, inner = 214, 44
    points = []
    for i in range(8):
        r = outer if i % 2 == 0 else inner
        angle = -90 + i * 45
        points.append("%.1f,%.1f" % polar(r, angle))
    star = " ".join(points)
    return f"""
  <circle cx="{CX}" cy="{CY}" r="214" fill="url(#cyanGlow)" opacity="0.5"/>
  <path d="{orbit}" fill="none" stroke="{CYAN}" stroke-width="30" stroke-linecap="round"
      opacity="0.85"/>
  <polygon points="{star}" fill="url(#stroke)"/>
  <circle cx="{CX}" cy="{CY}" r="30" fill="{PAPER}" opacity="0.92"/>
"""


def monogram_mark():
    """A geometric A: the first letter of AIHOT, built from one continuous ribbon."""
    return f"""
  <path d="M 292 760 L 512 268 L 732 760" fill="none" stroke="url(#stroke)"
      stroke-width="112" stroke-linecap="round" stroke-linejoin="round"/>
  <path d="M 392 594 L 632 594" fill="none" stroke="{CYAN_HI}" stroke-width="92"
      stroke-linecap="round"/>
"""


def converge_mark():
    """Three streams of sources flow into one highlighted point."""
    return f"""
  <path d="M 196 300 C 380 300, 520 350, 612 432" fill="none" stroke="url(#stroke)"
      stroke-width="66" stroke-linecap="round"/>
  <path d="M 170 512 C 360 512, 500 512, 600 512" fill="none" stroke="url(#stroke)"
      stroke-width="66" stroke-linecap="round" opacity="0.9"/>
  <path d="M 196 724 C 380 724, 520 674, 612 592" fill="none" stroke="url(#stroke)"
      stroke-width="66" stroke-linecap="round" opacity="0.9"/>
  <circle cx="676" cy="512" r="118" fill="url(#cyanGlow)"/>
  <circle cx="676" cy="512" r="74" fill="{CYAN_HI}"/>
"""


CONCEPT_FUNCS = {
    "a-heat-ring": heat_ring_mark,
    "b-spark": spark_mark,
    "c-monogram": monogram_mark,
    "d-converge": converge_mark,
}


def svg(body, with_background):
    return f"""<svg width="{CANVAS}" height="{CANVAS}" viewBox="0 0 {CANVAS} {CANVAS}"
  xmlns="http://www.w3.org/2000/svg">
{defs()}
{backdrop_rect() if with_background else ''}
{body}
</svg>"""


def write_files():
    CONCEPTS.mkdir(parents=True, exist_ok=True)
    for slug, fn in CONCEPT_FUNCS.items():
        body = fn()
        (CONCEPTS / f"{slug}.svg").write_text(svg(body, True), encoding="utf-8")
        (CONCEPTS / f"{slug}-mark.svg").write_text(svg(body, False), encoding="utf-8")


def contact_sheet():
    cards = []
    labels = {
        "a-heat-ring": ("A", "热环 Heat Ring", "断口环 + 三根上升热度条：信源在循环，热度在上涨"),
        "b-spark": ("B", "星火 Spark", "细轨道环里的一颗四角星：从噪音里挑出的亮点"),
        "c-monogram": ("C", "A 字标 Monogram", "用一条缎带折出 AIHOT 的首字母 A"),
        "d-converge": ("D", "汇聚 Converge", "三股信源流进同一个高亮点"),
    }
    for slug, (letter, name, desc) in labels.items():
        cards.append(f"""
    <section class="card">
      <div class="big"><img src="../render/{slug}.png" alt="{name}"></div>
      <div class="meta">
        <div class="title"><span class="letter">{letter}</span> {name}</div>
        <p>{desc}</p>
        <div class="small">
          <div class="chip dark"><img src="../render/{slug}.png"></div>
          <div class="chip circle"><img src="../render/{slug}.png"></div>
          <div class="chip s96"><img src="../render/{slug}.png"></div>
          <div class="chip s48"><img src="../render/{slug}.png"></div>
        </div>
      </div>
    </section>""")
    html = f"""<!doctype html><html><head><meta charset="utf-8"><style>
  *{{box-sizing:border-box}}
  body{{margin:0;background:#e9e8e2;font-family:-apple-system,"PingFang SC","Hiragino Sans GB",sans-serif;
       color:#202a30;padding:40px 44px}}
  h1{{font-size:26px;margin:0 0 4px;letter-spacing:.02em}}
  .sub{{color:#59656b;font-size:13.5px;margin:0 0 26px}}
  .grid{{display:grid;grid-template-columns:repeat(2,1fr);gap:26px}}
  .card{{background:#faf9f6;border:1px solid #dfe4e1;border-radius:20px;padding:20px;display:flex;gap:20px}}
  .big{{width:260px;height:260px;border-radius:26px;overflow:hidden;background:#070d10;flex:none;
        box-shadow:0 12px 30px rgba(10,16,18,.22)}}
  .big img{{width:100%;height:100%;display:block}}
  .meta{{min-width:0;display:flex;flex-direction:column;gap:6px;flex:1}}
  .title{{font-size:19px;font-weight:650;display:flex;align-items:center;gap:8px}}
  .letter{{display:inline-grid;place-items:center;width:26px;height:26px;border-radius:8px;
           background:#176b75;color:#fff;font-size:13px;font-weight:700}}
  .meta p{{margin:0;font-size:12.8px;line-height:1.55;color:#59656b}}
  .small{{margin-top:auto;display:flex;gap:10px;align-items:center}}
  .chip{{width:52px;height:52px;border-radius:14px;overflow:hidden;background:#070d10;flex:none}}
  .chip img{{width:100%;height:100%;display:block}}
  .chip.circle{{border-radius:50%}}
  .chip.s96{{width:64px;height:64px;border-radius:18px}}
  .chip.s48{{width:40px;height:40px;border-radius:11px}}
  h2{{font-size:15px;margin:34px 0 10px;color:#303c42}}
  .strip{{display:flex;gap:14px;align-items:flex-end;background:#13191c;border-radius:16px;padding:20px}}
  .strip img{{display:block;border-radius:12px}}
  footer{{margin-top:26px;font-size:12.5px;color:#657176;line-height:1.7}}
</style></head><body>
  <h1>AIHOT · Android app icon — 4 个方向</h1>
  <p class="sub">全部基于站点品牌色（#12ccd8 / #13191c）重新绘制；每个方案都按自适应图标安全区（66%）设计。</p>
  <div class="grid">{''.join(cards)}</div>
  <h2>深色主屏与小尺寸</h2>
  <div class="strip">
    <img src="../render/a-heat-ring.png" width="96" height="96">
    <img src="../render/b-spark.png" width="96" height="96">
    <img src="../render/c-monogram.png" width="96" height="96">
    <img src="../render/d-converge.png" width="96" height="96">
    <img src="../render/a-heat-ring.png" width="72" height="72">
    <img src="../render/b-spark.png" width="72" height="72">
    <img src="../render/c-monogram.png" width="72" height="72">
    <img src="../render/d-converge.png" width="72" height="72">
    <img src="../render/a-heat-ring.png" width="48" height="48">
    <img src="../render/b-spark.png" width="48" height="48">
    <img src="../render/c-monogram.png" width="48" height="48">
    <img src="../render/d-converge.png" width="48" height="48">
  </div>
  <footer>建议：A 与站点同基因（青色环），最不像“又一个新闻 app”；B 在 48px 下最清晰；C 最像品牌字标；D 故事最好但缩小后细节偏多。<br>
  单色版本用于 Android 13+ 的主题图标（系统按壁纸取色），只保留轮廓。</footer>
</body></html>"""
    PREVIEW.mkdir(parents=True, exist_ok=True)
    (PREVIEW / "contact.html").write_text(html, encoding="utf-8")


if __name__ == "__main__":
    write_files()
    contact_sheet()
    print("SVGs + contact.html written")
