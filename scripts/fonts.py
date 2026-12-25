"""Makes the fonts of the menu: a small Inter and the icons from Lucide as letters.

    pip install fonttools skia-pathops
    python scripts/fonts.py <Inter variable font.ttf> <folder with Lucide svg files>
"""
import json
import sys
from pathlib import Path

import pathops
from fontTools import subset
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.cu2quPen import Cu2QuPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.svgLib.path import SVGPath
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

OUT = Path(__file__).parent.parent / "engine/src/main/resources/assets/livemods/font"
# the place in this list is the letter, the same order as in Icon.java
ICONS = ["package", "compass", "layers", "bookmark", "settings", "search", "undo-2", "rotate-cw", "power", "trash-2", "external-link", "x", "plus",
         "check", "chevron-left", "chevron-right", "folder", "download", "triangle-alert", "ellipsis", "server", "refresh-cw", "info", "image", "sun",
         "save", "loader-circle", "arrow-up"]
LETTERS = [*range(0x20, 0x7F), *range(0xA0, 0x180), *range(0x370, 0x460), *range(0x2010, 0x2028), 0x2030, 0x20AC, 0x2122, *range(0x2190, 0x2194), 0x2212]
# name: file, size. One letter is as large as the pixels of the screen, so there is one font for each scale of the interface.
FONTS = {"small": ("medium", 7), "body": ("medium", 8), "bold": ("semibold", 8), "title": ("semibold", 12), "icon": ("icons", 9), "big_icon": ("icons", 14)}
SCALES = range(2, 9)
UNITS = 960


def inter(source, weight, name):
    font = instancer.instantiateVariableFont(TTFont(source), {"wght": weight, "opsz": 14})
    options = subset.Options(layout_features=[], hinting=False, name_IDs=[0, 1, 2, 4, 6, 13, 14], notdef_outline=True)
    small = subset.Subsetter(options)
    small.populate(unicodes=LETTERS)
    small.subset(font)
    font.save(OUT / f"{name}.ttf")
    return font.getBestCmap()


def icons(folder):
    glyphs = {".notdef": TTGlyphPen(None).glyph()}
    names = {}
    for place, name in enumerate(ICONS):
        path = pathops.Path()
        flip = (UNITS / 24, 0, 0, -UNITS / 24, 0, UNITS)
        SVGPath(str(Path(folder) / f"{name}.svg")).draw(TransformPen(path.getPen(glyphSet=None), flip))
        path.stroke(2 * UNITS / 24, pathops.LineCap.ROUND_CAP, pathops.LineJoin.ROUND_JOIN, 4)
        path.convertConicsToQuads(0.5)
        path.simplify(fix_winding=True, keep_starting_points=False)
        pen = TTGlyphPen(None)
        path.draw(Cu2QuPen(pen, max_err=1.5, reverse_direction=True))
        glyphs[f"i{place}"] = pen.glyph()
        names[0xE000 + place] = f"i{place}"
    build = FontBuilder(UNITS, isTTF=True)
    build.setupGlyphOrder(list(glyphs))
    build.setupCharacterMap(names)
    build.setupGlyf(glyphs)
    build.setupHorizontalMetrics({name: (UNITS, build.font["glyf"][name].xMin if glyphs[name].numberOfContours else 0) for name in glyphs})
    build.setupHorizontalHeader(ascent=UNITS, descent=0)
    build.setupNameTable({"familyName": "LiveMods Icons", "styleName": "Regular", "fullName": "LiveMods Icons", "psName": "LiveModsIcons", "copyright": "Lucide Contributors, ISC License"})
    build.setupOS2(sTypoAscender=UNITS, usWinAscent=UNITS, usWinDescent=0)
    build.setupPost(keepGlyphNames=False)
    build.save(OUT / "icons.ttf")


OUT.mkdir(parents=True, exist_ok=True)
# all other letters come from the font of the game
(OUT / "letters.txt").write_text("".join(map(chr, sorted(inter(sys.argv[1], 500, "medium")))), encoding="utf-8", newline="\n")
inter(sys.argv[1], 600, "semibold")
icons(sys.argv[2])
for old in OUT.glob("*.json"):
    old.unlink()
for name, (file, size) in FONTS.items():
    for scale in SCALES:
        providers = [{"type": "ttf", "file": f"livemods:{file}.ttf", "size": size, "oversample": scale}]
        (OUT / f"{name}_{scale}.json").write_text(json.dumps({"providers": providers}) + "\n", newline="\n")
print(*(f"{file.name} {file.stat().st_size}" for file in sorted(OUT.glob("*.ttf"))))
