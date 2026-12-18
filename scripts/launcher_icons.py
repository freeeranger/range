#!/usr/bin/env python3
"""Regenerate the apps' launcher icons: a white tile with one solid shape in the app's accent.

Usage: python3 -I scripts/launcher_icons.py [--preview DIR]   (--preview also writes each icon as an SVG to look at)

Each app's shape is lit from above (a gradient from a lighter to a deeper accent) and casts a soft shadow.
Vector drawables can't blur, so the shadow is a few copies of the shape, each a little bigger and faint,
stacked so they fade out at the edge. Shapes are drawn on a 256 grid that maps onto the icon's visible
72dp (18..90 of the 108dp layer), so everything stays within the 66dp safe zone.
Writes per app: ic_launcher_background.xml, ic_launcher_foreground.xml and ic_launcher_monochrome.xml
(the plain shape for themed icons).
"""
import colorsys
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
ACCENTS = {"tasks": "#0D99FF", "lift": "#14AE5C", "notes": "#FFC700", "calc": "#F2455C"}  # RangeAccents, dark
WHITE = "#FFFFFF"
SHADOW = [-4, -2, 0, 2, 4, 6]  # how far each shadow copy grows, in grid units
SHADOW_ALPHA = 0.05
SHADOW_DROP = 7


def shade(hexc, amount):
    r, g, b = (int(hexc[i:i + 2], 16) / 255 for i in (1, 3, 5))
    h, l, s = colorsys.rgb_to_hls(r, g, b)
    r, g, b = colorsys.hls_to_rgb(h, max(0, min(1, l + amount)), s)
    return "#%02X%02X%02X" % (round(r * 255), round(g * 255), round(b * 255))


def rrect(x, y, w, h, r):
    r = max(0, min(r, w / 2, h / 2))
    return (f"M{x + r:g},{y:g}H{x + w - r:g}A{r:g},{r:g} 0 0 1 {x + w:g},{y + r:g}V{y + h - r:g}"
            f"A{r:g},{r:g} 0 0 1 {x + w - r:g},{y + h:g}H{x + r:g}A{r:g},{r:g} 0 0 1 {x:g},{y + h - r:g}"
            f"V{y + r:g}A{r:g},{r:g} 0 0 1 {x + r:g},{y:g}Z")


def circle(cx, cy, r):
    return f"M{cx - r:g},{cy:g}A{r:g},{r:g} 0 1 1 {cx + r:g},{cy:g}A{r:g},{r:g} 0 1 1 {cx - r:g},{cy:g}Z"


# A shape is (kind, geometry): ("rect", (x, y, w, h, r)), ("circle", (cx, cy, r)), ("line", (d, width)) or
# ("path", d) for one that can't grow exactly (its shadow is the shape scaled about the centre).
def grown(shape, e, dy):
    kind, g = shape
    if kind == "rect":
        x, y, w, h, r = g
        return ("fill", rrect(x - e, y - e + dy, w + 2 * e, h + 2 * e, r + e), None)
    if kind == "circle":
        cx, cy, r = g
        return ("fill", circle(cx, cy + dy, r + e), None)
    if kind == "line":
        d, width = g
        return ("stroke", d, width + 2 * e, dy)
    return ("fill", g, (1 + e / 66, dy))


def outline(shape):
    kind, g = shape
    if kind == "rect":
        return ("fill", rrect(*g))
    if kind == "circle":
        return ("fill", circle(*g))
    if kind == "line":
        return ("stroke", g[0], g[1])
    return ("fill", g)


def marks():
    """Each app: (the solid shapes in the accent, white details on top, the monochrome shapes)."""
    page = "M92,60H164A20,20 0 0 1 184,80V148L144,196H92A20,20 0 0 1 72,176V80A20,20 0 0 1 92,60Z"
    lines = [(96, 92, 64, 14, 7), (96, 118, 64, 14, 7), (96, 144, 34, 14, 7)]
    tick = ("line", ("M96,129L118,151L161,106", 21))
    dumbbell = [("rect", (90, 118, 76, 20, 10)), ("rect", (60, 80, 32, 96, 15)), ("rect", (164, 80, 32, 96, 15)),
                ("rect", (38, 99, 22, 58, 11)), ("rect", (196, 99, 22, 58, 11))]
    signs = [("line", ("M96,74V118M74,96H118", 17)), ("line", ("M138,96H182", 17)),
             ("line", ("M80,144L112,176M112,144L80,176", 17)), ("line", ("M138,149H182M138,171H182", 17))]
    return {
        # Tasks: a done tick in a circle.
        "tasks": ([("circle", (128, 128, 72))], [tick],
                  [("ring", (128, 128, 65, 14)), tick]),
        # Lift: a dumbbell, level.
        "lift": (dumbbell, [], dumbbell),
        # Notes: a page with three lines of writing and its corner folded over.
        "notes": ([("path", page)],
                  [("fold", "M184,148L144,196V164A16,16 0 0 1 160,148Z")] + [("rect", r) for r in lines],
                  [("page", page + "".join(rrect(*r) for r in lines))]),
        # Calculator: + − × = in a square.
        "calc": (signs, [], signs),
    }


# ---- Android vector drawables ----

def gradient(attr, a):
    return f'''
        <aapt:attr name="android:{attr}">
            <gradient android:type="linear" android:startX="0" android:startY="56" android:endX="0" android:endY="204">
                <item android:offset="0" android:color="#FF{shade(a, .08)[1:]}" />
                <item android:offset="1" android:color="#FF{shade(a, -.08)[1:]}" />
            </gradient>
        </aapt:attr>'''


def xml_path(kind, d, paint, alpha=1.0, width=None, a=None):
    attrs = f'android:pathData="{d}"'
    inner = ""
    if kind == "fill":
        if paint == "accent":
            inner = gradient("fillColor", a)
        else:
            attrs += f' android:fillColor="#FF{paint[1:]}"'
        if alpha != 1:
            attrs += f' android:fillAlpha="{alpha:g}"'
    else:
        attrs += f' android:strokeWidth="{width:g}" android:strokeLineCap="round" android:strokeLineJoin="round"'
        if paint == "accent":
            inner = gradient("strokeColor", a)
        else:
            attrs += f' android:strokeColor="#FF{paint[1:]}"'
        if alpha != 1:
            attrs += f' android:strokeAlpha="{alpha:g}"'
    return f"            <path {attrs}>{inner}\n            </path>" if inner else f"            <path {attrs} />"


def drawable(comment, paths):
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- {comment}
     Generated by scripts/launcher_icons.py, which explains the shapes; edit it there. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <group android:translateX="18" android:translateY="18" android:scaleX="0.28125" android:scaleY="0.28125">
{chr(10).join(paths)}
    </group>
</vector>
'''


def layers(app, a):
    """The foreground as (kind, d, paint, alpha, width, transform) in drawing order."""
    solid, details, _ = marks()[app]
    out = []
    dark = shade(a, -.28)
    for e in SHADOW:
        for s in solid:
            g = grown(s, e, SHADOW_DROP)
            if g[0] == "stroke":
                out.append(("stroke", g[1], dark, SHADOW_ALPHA, g[2], (1, g[3])))
            elif g[2] is None:
                out.append(("fill", g[1], dark, SHADOW_ALPHA, None, (1, 0)))
            else:
                out.append(("fill", g[1], dark, SHADOW_ALPHA, None, g[2]))
    for s in solid:
        kind, d, *w = outline(s)
        out.append((kind, d, "accent", 1, w[0] if w else None, (1, 0)))
    for kind, g in details:
        if kind == "fold":
            out.append(("fill", g, WHITE, 0.55, None, (1, 0)))
        else:
            k, d, *w = outline((kind, g))
            out.append((k, d, WHITE, 1, w[0] if w else None, (1, 0)))
    return out


def xml_layer(layer, a):
    kind, d, paint, alpha, width, (factor, dy) = layer
    p = xml_path(kind, d, paint, alpha, width, a)
    if factor == 1 and dy == 0:
        return p
    move = 128 * (1 - factor)
    return (f'            <group android:translateX="{move:g}" android:translateY="{move + dy:g}" '
            f'android:scaleX="{factor:g}" android:scaleY="{factor:g}">\n    {p}\n            </group>')


def monochrome(app):
    _, _, mono = marks()[app]
    paths = []
    for kind, g in mono:
        if kind == "ring":
            cx, cy, r, w = g
            paths.append(xml_path("stroke", circle(cx, cy, r), WHITE, width=w))
        elif kind == "page":
            paths.append(f'            <path android:pathData="{g}" android:fillColor="#FFFFFFFF" android:fillType="evenOdd" />')
        else:
            k, d, *w = outline((kind, g))
            paths.append(xml_path(k, d, WHITE, width=w[0] if w else None))
    return paths


BACKGROUND = '''<?xml version="1.0" encoding="utf-8"?>
<!-- White, a touch greyer at the bottom. Generated by scripts/launcher_icons.py. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="0" android:startY="18" android:endX="0" android:endY="90">
                <item android:offset="0" android:color="#FFFFFFFF" />
                <item android:offset="1" android:color="#FFEBECEF" />
            </gradient>
        </aapt:attr>
    </path>
</vector>
'''

ADAPTIVE = '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
'''

NAMES = {"tasks": "Tasks: a done tick in a circle.", "lift": "Lift: a dumbbell.",
         "notes": "Notes: a page with three lines and a folded corner.", "calc": "Calculator: + − × = in a square."}


# ---- SVG previews ----

def svg_icon(app, a):
    tile = "M56 0H200C231 0 256 25 256 56V200C256 231 231 256 200 256H56C25 256 0 231 0 200V56C0 25 25 0 56 0Z"
    body = []
    for kind, d, paint, alpha, width, (factor, dy) in layers(app, a):
        fill = "url(#acc)" if paint == "accent" else paint
        if kind == "fill":
            el = f'<path d="{d}" fill="{fill}" fill-opacity="{alpha:g}"/>'
        else:
            el = (f'<path d="{d}" fill="none" stroke="{fill}" stroke-opacity="{alpha:g}" stroke-width="{width:g}" '
                  f'stroke-linecap="round" stroke-linejoin="round"/>')
        if factor != 1 or dy:
            move = 128 * (1 - factor)
            el = f'<g transform="translate({move:g} {move + dy:g}) scale({factor:g})">{el}</g>'
        body.append(el)
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256"><defs>'
            f'<linearGradient id="bg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF"/><stop offset="1" stop-color="#EBECEF"/></linearGradient>'
            f'<linearGradient id="acc" gradientUnits="userSpaceOnUse" x1="0" y1="56" x2="0" y2="204">'
            f'<stop offset="0" stop-color="{shade(a, .08)}"/><stop offset="1" stop-color="{shade(a, -.08)}"/></linearGradient></defs>'
            f'<path d="{tile}" fill="url(#bg)"/>{"".join(body)}</svg>')


def main():
    preview = Path(sys.argv[sys.argv.index("--preview") + 1]) if "--preview" in sys.argv else None
    for app, a in ACCENTS.items():
        res = REPO / f"apps/{app}/src/main/res"
        (res / "drawable/ic_launcher_background.xml").write_text(BACKGROUND)
        (res / "drawable/ic_launcher_foreground.xml").write_text(
            drawable(f"The Range {NAMES[app]} Lit from above, with a soft shadow.", [xml_layer(l, a) for l in layers(app, a)]))
        (res / "drawable/ic_launcher_monochrome.xml").write_text(
            drawable(f"The Range {NAMES[app]} One colour, for themed icons.", monochrome(app)))
        (res / "mipmap-anydpi/ic_launcher.xml").write_text(ADAPTIVE)
        if preview:
            preview.mkdir(parents=True, exist_ok=True)
            (preview / f"{app}.svg").write_text(svg_icon(app, a))
        print("wrote", app)


if __name__ == "__main__":
    main()
