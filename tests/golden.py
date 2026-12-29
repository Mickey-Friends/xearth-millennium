#!/usr/bin/env python3
"""Compare decoded RGB pixels, never compressed PNG byte streams."""
import argparse
import io
import os
from pathlib import Path
import struct
import subprocess
import tempfile

from PIL import Image, ImageChops

HERE = Path(__file__).resolve().parent
ENV = dict(os.environ, LC_ALL="C", TZ="UTC")
BASE = ["-nostars", "-time", "1734782400", "-pos", "fixed 36,-103", "-grid"]
SIZE = ["-size", "640,480"]
X_SCENES = [
    ("x11", [*BASE, "-label"]),
    ("x11-custom", [*BASE, "-label", "-markerfile", str(HERE / "markers.txt")]),
]


def check(image, fixture, backend):
    original = Image.open(HERE / "golden" / (fixture + ".png")).convert("RGB")
    image = image.convert("RGB")
    assert image.size == original.size, (fixture, image.size, original.size)
    delta = ImageChops.difference(original, image)
    bbox = delta.getbbox()
    if bbox:
        diff = sum(pixel != (0, 0, 0) for pixel in delta.getdata())
        raise AssertionError(f"{backend}/{fixture}: {diff} different pixels, bounding box {bbox}")
    print(f"{backend}/{fixture}: {image.width}x{image.height}, zero differing pixels", flush=True)


def run(args):
    return subprocess.check_output(args, env=ENV, timeout=20)


def decode_xwd(raw):
    h = struct.unpack(">25I", raw[:100])
    assert h[1:4] == (7, 2, 24) and h[7] == 0 and h[11] == 32
    assert h[14:17] == (0xff0000, 0xff00, 0xff)
    return Image.frombytes("RGB", (h[4], h[5]), raw[h[0]+12*h[19]:],
                           "raw", "BGRX", h[12])


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("binary", type=lambda s: str(Path(s).resolve()))
    parser.add_argument("--x11-font-path")
    args = parser.parse_args()
    if args.x11_font_path:
        for fixture, flags in X_SCENES:
            with tempfile.TemporaryDirectory() as home:
                env = dict(ENV, HOME=home)
                raw = subprocess.check_output([
                    "xvfb-run", "-a", "-s",
                    f"-screen 0 640x480x24 -noreset -fp {args.x11_font_path},built-ins",
                    "sh", "-ec", '"$@"; xwd -silent -root', "x11-test",
                    args.binary, "-once", "-root", "-font",
                    "-adobe-helvetica-bold-r-normal--12-120-75-75-p-70-iso8859-1", *flags,
                ], env=env, timeout=20)
                check(decode_xwd(raw), fixture, "X11")
        return

    scenarios = [
        ("orth", "-ppm", BASE),
        ("merc", "-ppm", ["-nostars", "-time", "946728000", "-proj", "merc",
                           "-pos", "moon", "-rot", "galactic"]),
        ("cyl", "-gif", ["-nostars", "-time", "1592740800", "-proj", "cyl",
                          "-pos", "orbit 2 23", "-shift", "9 -14"]),
        *((name, "-png", flags) for name, flags in X_SCENES),
    ]
    for fixture, format_flag, flags in scenarios:
        check(Image.open(io.BytesIO(run([args.binary, format_flag, *SIZE, *flags]))),
              fixture, format_flag[1:].upper())

    # Smoke-test the normal stars path and a dated frame beyond 2038 on a
    # host with wide time_t; the time and position label must be optional.
    png = run([args.binary, "-png", "-size", "161,159", "-nomarkers"])
    assert Image.open(io.BytesIO(png)).size == (161, 159)
    if struct.calcsize("P") == 8:
        png = run([args.binary, "-png", "-size", "161,159", "-time", "3345062400",
                   "-label", "-labelpos", "+3+4"])
        assert Image.open(io.BytesIO(png)).size == (161, 159)


if __name__ == "__main__":
    main()
