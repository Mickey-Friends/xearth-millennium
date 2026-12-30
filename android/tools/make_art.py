#!/usr/bin/env python3
"""Draw the app icon and screen saver preview from the renderer itself.

Needs a C compiler and Pillow. Run from anywhere:  python3 make_art.py
"""
import io
import subprocess
import tempfile
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw

here = Path(__file__).resolve().parent
root = here.parent.parent
res = here.parent / "app/src/main/res"
nodpi, dense = res / "drawable-nodpi", res / "drawable-xxxhdpi"
core = ["api.c", "bitmap.c", "dither.c", "extarr.c", "mapdata.c", "markers.c",
        "overlay.c", "render.c", "scan.c", "scene.c", "sunpos.c"]


def disc(size, diameter):
    """An anti-aliased circular mask, centred."""
    big = Image.new("L", (size * 4, size * 4), 0)
    a, b = (size - diameter) * 2, (size + diameter) * 2
    ImageDraw.Draw(big).ellipse((a, a, b - 1, b - 1), fill=255)
    return big.resize((size, size), Image.LANCZOS)


with tempfile.TemporaryDirectory() as work:
    tool = Path(work) / "globe_ppm"
    subprocess.run(["cc", "-std=c99", "-O2", "-D_DEFAULT_SOURCE", "-I", str(root),
                    str(here / "globe_ppm.c"), *[str(root / c) for c in core],
                    "-lm", "-o", str(tool)], check=True)

    def globe(size, light):
        ppm = subprocess.run([str(tool), str(size), light], check=True,
                             capture_output=True).stdout
        return Image.open(io.BytesIO(ppm)).convert("RGB")

    nodpi.mkdir(parents=True, exist_ok=True)
    dense.mkdir(parents=True, exist_ok=True)
    globe(480, "sunlit").save(nodpi / "dream_preview.png", optimize=True)

    # Launcher foreground: the globe alone, inside the adaptive icon's safe zone.
    # The renderer draws the sphere at 0.99 of the frame.
    size, diameter = 432, 272
    lit = globe(round(diameter / 0.99), "sunlit")
    canvas = Image.new("RGB", (size, size))
    offset = (size - lit.width) // 2
    canvas.paste(lit, (offset, offset))
    foreground = canvas.convert("RGBA")
    foreground.putalpha(disc(size, diameter - 2))
    foreground.save(dense / "icon_globe.png", optimize=True)

    # One-colour glyph: land and a rim on transparency. Android tints it, so
    # only the alpha channel matters.
    flat = globe(768, "flat")
    r, g, b = flat.split()
    land = ImageChops.subtract(g, b).point(lambda v: 255 if v > 30 else 0)
    ring = ImageChops.subtract(disc(768, 760), disc(768, 690))
    alpha = ImageChops.lighter(ImageChops.multiply(land, disc(768, 740)), ring)

    def glyph(size, inner):
        mask = Image.new("L", (size, size), 0)
        offset = (size - inner) // 2
        mask.paste(alpha.resize((inner, inner), Image.LANCZOS), (offset, offset))
        image = Image.new("RGBA", (size, size), (255, 255, 255, 0))
        image.putalpha(mask)
        return image

    glyph(96, 90).save(dense / "icon_glyph.png", optimize=True)
    glyph(432, 264).save(dense / "icon_monochrome.png", optimize=True)
