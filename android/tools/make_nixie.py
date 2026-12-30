#!/usr/bin/env python3
"""Draws the screen saver's Nixie tube sprites (needs numpy, scipy, Pillow).

Every sprite is light on black, so the app simply adds it to the picture: the
unlit tube first, then what a lit digit adds to it. Several takes of each digit,
with different unevenness in the glow, let the app make the light crawl. The
cathode shapes are drawn here, after photographs of real tubes.
"""
import math, pathlib
import numpy as np
from PIL import Image, ImageDraw
from scipy.ndimage import gaussian_filter, map_coordinates

# Units are pixels of a screen 1080 across, measured from the tube's middle.
S = 1.35
HALF, TOP, BOTTOM = 100, -165, 195
W, H = int(2 * HALF * S), int((BOTTOM - TOP) * S)
TAKES = 3
OUT = pathlib.Path(__file__).resolve().parent.parent / 'app/src/main/assets/nixie'


def arc(cx, cy, rx, ry, a0, a1, n=14):
    return [(cx + rx * math.cos(math.radians(a0 + (a1 - a0) * i / n)),
             cy + ry * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)]


# One bent wire each, in a box 0.56 wide and 1 high.
SHAPES = {
    '0': arc(.28, .5, .28, .5, -90, 270, 32),
    '1': [(.28, 0), (.28, 1)],
    '2': arc(.28, .27, .27, .27, 180, 390) + [(.01, 1), (.55, 1)],
    '3': arc(.28, .26, .25, .26, 200, 450) + arc(.28, .74, .28, .26, 270, 520),
    '4': [(.40, 1), (.40, 0), (0, .70), (.56, .70)],
    '5': [(.51, 0), (.08, 0), (.04, .47)] + arc(.27, .68, .29, .32, 220, 500),
    '6': [(.44, 0), (.30, .10), (.12, .34), (.03, .56), (0, .70)] + arc(.28, .70, .28, .30, 180, 540, 30),
    '7': [(0, 0), (.56, 0), (.20, 1)],
    '8': arc(.28, .75, .28, .25, -90, 270, 28) + arc(.28, .25, .23, .25, 90, 450, 24),
    '9': [(.12, 1), (.26, .90), (.44, .66), (.53, .44), (.56, .30)] + arc(.28, .30, .28, .30, 0, 360, 30),
}
ORDER = '1627504983'  # front of the stack to the back


def cathode(c):
    """The digit's wire in sprite pixels, a little aside by its depth."""
    d = ORDER.index(c)
    k = 1 - 0.011 * d
    return [(((x - .28) * 0.93 * 180 * k + (d - 4.5) * 0.9 + HALF) * S,
             ((y - .5) * 180 * k - (d - 4.5) * 1.7 - TOP) * S) for x, y in SHAPES[c]]


yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)


def field(line):
    """Distance from every pixel to the wire."""
    D = np.full((H, W), 1e4, np.float32)
    for a, b in zip(line, line[1:]):
        dx, dy = b[0] - a[0], b[1] - a[1]
        t = np.clip(((xx - a[0]) * dx + (yy - a[1]) * dy) / (dx * dx + dy * dy + 1e-9), 0, 1)
        D = np.minimum(D, np.hypot(xx - a[0] - t * dx, yy - a[1] - t * dy))
    return D


FIELDS = {c: field(cathode(c)) for c in SHAPES}


def smooth(e0, e1, v):
    t = np.clip((v - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def mask(d, half):
    return 1 - smooth(half - 0.8, half + 0.8, d)


def P(x, y):
    return ((x + HALF) * S * 2, (y - TOP) * S * 2)


def draw(fn):
    im = Image.new('L', (W * 2, H * 2), 0)
    fn(ImageDraw.Draw(im))
    return np.asarray(im.resize((W, H), Image.LANCZOS), np.float32) / 255


def width(w):
    return max(1, round(w * S / 1.5))


ENVELOPE = [(-80, 142)] + arc(0, -85.4, 80, 80, 180, 360, 40) + [(80, 142)]
inside = draw(lambda d: d.polygon([P(*p) for p in ENVELOPE], fill=255))
glass = draw(lambda d: d.line([P(*p) for p in ENVELOPE + [(-80, 142)]], fill=150, width=width(5), joint='curve'))


def shine(d):
    for x, a, b, v, w in ((-66, -72, 110, 150, 14), (-56, -66, 96, 60, 4), (70, -60, 118, 80, 6)):
        d.line([P(x, a), P(x, b)], fill=v, width=width(w))
    d.line([P(*p) for p in arc(0, -85, 64, 38, 205, 285, 20)], fill=130, width=width(9))


gleam = gaussian_filter(draw(shine), 2.5 * S / 1.5)


def hexes(d):
    r = 6.8
    dx, y, j = r * math.sqrt(3), -112, 0
    while y < 118:
        x = -72 + (dx / 2 if j % 2 else 0)
        while x < 72:
            d.line([P(x + r * math.sin(math.radians(a)), y + r * math.cos(math.radians(a)))
                    for a in range(0, 361, 60)], fill=255, width=width(2))
            x += dx
        y += 1.5 * r
        j += 1


mesh = draw(hexes) * draw(lambda d: d.rounded_rectangle([P(-69, -112), P(69, 116)], radius=60 * S * 2, fill=255))


def hardware(d):
    for o in (-52, 52):
        d.line([P(o, -108), P(o, 140)], fill=255, width=width(8))
    d.line([P(-60, 116), P(60, 116)], fill=255, width=width(12))
    for o in range(-40, 41, 16):
        d.line([P(o, 118), P(o * 1.2, 139)], fill=200, width=width(5))


rods = draw(hardware)
plate = draw(lambda d: d.rounded_rectangle([P(-60, -112), P(60, 114)], radius=26 * S * 2, fill=255))
dots = draw(lambda d: [d.ellipse([P(o - 5, y - 5), P(o + 5, y + 5)], fill=255)
                       for o in (-52, 52) for y in (-108, 110)])
base = draw(lambda d: d.rounded_rectangle([P(-84, 138), P(84, 184)], radius=8 * S * 2, fill=255))
tip = draw(lambda d: d.polygon([P(x, y) for x, y in
                                ((-12, -134), (-6, -144), (-4, -152), (0, -156), (4, -152), (6, -144), (12, -134))],
                               fill=255))
lip = draw(lambda d: d.line([P(-80, 142), P(80, 142)], fill=255, width=width(5)))


def noise(rng, cell):
    g = rng.random((H // cell + 3, W // cell + 3)).astype(np.float32)
    return map_coordinates(g, [yy / cell, xx / cell], order=1)


def rgb(*c):
    return np.array(c, np.float32)


ORANGE, HOT, HAZE = rgb(255, 92, 18), rgb(255, 196, 120), rgb(190, 36, 30)


def over(img, a, col):
    img *= 1 - a[..., None]
    img += a[..., None] * col


def add(img, a, col):
    img += a[..., None] * col


def tube(lit, take):
    """One tube, with the digit `lit` glowing, or none."""
    rng = np.random.default_rng(100 + take)
    img = np.zeros((H, W, 3), np.float32)
    add(img, inside, rgb(10, 5, 4))
    energy = np.zeros((H, W), np.float32)
    hot, haze, na = energy.copy(), energy.copy(), energy.copy()
    if lit:
        na = noise(rng, round(21 * S / 1.5))
        nb = noise(rng, round(9 * S / 1.5))
        nc = noise(rng, round(4 * S / 1.5))
        d = FIELDS[lit] / S
        e = np.clip(0.55 + 0.9 * na + 0.25 * (nb - 0.5), 0.5, 1.3) * (0.86 + 0.3 * nc)
        energy = np.exp(-(d / (7.6 * (1 + 0.34 * (na - 0.5) + 0.16 * (nb - 0.5)))) ** 4) * e
        hot = np.exp(-((d - 3.4) / 2.0) ** 2) * e + np.exp(-(d / 3) ** 2) * e * 0.35
        haze = np.where(d < 39, np.exp(-(d / 17) ** 2) - math.exp(-(39 / 17) ** 2), 0).clip(0)
    wide = gaussian_filter(energy, 26 * S / 1.5)
    warm = gaussian_filter(energy, 42 * S / 1.5)
    over(img, plate * 0.7, rgb(17, 9, 7))
    add(img, plate * np.clip(warm * 5.5, 0, 1.1), rgb(66, 23, 8))
    add(img, wide * 1.5 * inside, HAZE)
    for depth in range(9, -1, -1):
        c = ORDER[depth]
        if c == lit:
            e = np.clip(energy, 0, 1.25)[..., None]
            a = np.clip(e * 1.15, 0, 0.97)
            img[:] = img * (1 - a) + a * ORANGE * np.minimum(e * 1.1, 1)
            img += np.clip(hot, 0, 1)[..., None] * (HOT - ORANGE) * 0.85
            img -= mask(FIELDS[c], 0.9 * S)[..., None] * e * rgb(18, 30, 14)
            continue
        behind = lit is None or depth > ORDER.index(lit)
        near = np.clip(wide * 3.2, 0, 1)[..., None]
        a = (mask(FIELDS[c], 1.15 * S) * inside * (0.55 if behind else 0.76))[..., None]
        img *= 1 - a
        img += a * (rgb(82, 68, 57) * (1 - 0.035 * depth) + near * rgb(105, 34, 10) * (1 if behind else 0.35))
        add(img, mask(FIELDS[c], 0.6 * S) * inside * (0.5 if behind else 1), rgb(34, 28, 23))
    add(img, haze * 0.17 * inside, rgb(255, 70, 22))
    lum = np.clip(wide * 2.6, 0, 1)
    a = (mesh * 0.62)[..., None]
    img *= 1 - a
    img += a * (rgb(24, 18, 16) + lum[..., None] * rgb(34, 8, 2))
    over(img, rods * inside * 0.75, rgb(34, 26, 23))
    add(img, rods * inside * lum, rgb(90, 30, 10))
    over(img, dots * 0.8, rgb(60, 52, 46))
    add(img, dots * lum, rgb(150, 88, 50))
    over(img, base, rgb(11, 9, 9))
    add(img, base * np.clip(warm * 3, 0, 1) * np.clip(1 - (yy / S + TOP - 142) / 44, 0, 1), rgb(38, 13, 5))
    add(img, lip * (0.3 + np.clip(warm * 5, 0, 1)), rgb(80, 48, 32))
    over(img, tip * 0.85, rgb(46, 38, 38))
    add(img, tip * glass, rgb(150, 135, 130))
    add(img, glass * (0.55 + lum * 0.8), rgb(115, 100, 100))
    add(img, gleam * (0.3 + lum * 0.5), rgb(120, 105, 108))
    img += gaussian_filter(np.clip(energy - 0.45, 0, None), 5 * S / 1.5)[..., None] * rgb(80, 28, 8)
    return np.clip(img, 0, 255)


def lamps(take=None):
    """The colon: two small neon lamps in a slim tube, lit for a `take`, or dark.

    Lit, they glow as the digits do: a hot middle, a soft uneven sheath, and
    light spilling into the air and onto the glass around them."""
    img = np.zeros((H, W, 3), np.float32)
    top = -104
    outline = [(-17, 142), (-17, top)] + arc(0, top, 17, 20, 180, 360, 16) + [(17, 142)]
    energy, hot, haze = (np.zeros((H, W), np.float32) for _ in range(3))
    core = energy.copy()
    if take is not None:
        rng = np.random.default_rng(200 + take)
        na = noise(rng, round(21 * S / 1.5))
        nc = noise(rng, round(4 * S / 1.5))
        for y in (-40, 40):
            d = np.hypot(xx - HALF * S, yy - (y - TOP) * S) / S
            e = np.clip(0.75 + 0.5 * na, 0.7, 1.2) * (0.88 + 0.25 * nc)
            energy = np.maximum(energy, np.exp(-(d / (13.5 * (1 + 0.3 * (na - 0.5)))) ** 4) * e)
            hot = np.maximum(hot, np.exp(-(d / 7.5) ** 4) * e)
            haze += np.where(d < 48, np.exp(-(d / 21) ** 2) - math.exp(-(48 / 21) ** 2), 0).clip(0)
    else:
        for y in (-40, 40):
            core = np.maximum(core, mask(np.hypot(xx - HALF * S, yy - (y - TOP) * S), 8 * S))
        add(img, core, rgb(26, 20, 17))
    wide = gaussian_filter(energy, 20 * S / 1.5)
    add(img, wide * 3.2, HAZE)
    e = np.clip(energy, 0, 1.25)[..., None]
    a = np.clip(e * 1.15, 0, 0.97)
    img[:] = img * (1 - a) + a * ORANGE * np.minimum(e * 1.1, 1)
    img += np.clip(hot, 0, 1)[..., None] * (HOT - ORANGE) * 0.8
    add(img, haze * 0.48, rgb(255, 70, 22))
    over(img, draw(lambda d: d.rounded_rectangle([P(-23, 138), P(23, 184)], radius=6 * S * 2, fill=255)), rgb(11, 9, 9))
    lum = np.clip(wide * 4, 0, 1)
    add(img, draw(lambda d: d.line([P(*p) for p in outline], fill=150, width=width(4), joint='curve'))
        * (0.55 + lum * 0.8), rgb(115, 90, 86))
    return np.clip(img, 0, 255)


def save(name, a):
    Image.fromarray(np.round(np.clip(a, 0, 255)).astype(np.uint8)).save(OUT / (name + '.webp'), quality=92, method=6)


OUT.mkdir(parents=True, exist_ok=True)
dark, lamp_dark = tube(None, 0), lamps()
save('dark', dark)
save('lamp_dark', lamp_dark)
for take in range(TAKES):
    save(f'lamp_lit_{take}', lamps(take) - lamp_dark)
for c in SHAPES:
    for take in range(TAKES):
        save(f'{c}_{take}', tube(c, take) - dark)
(OUT / 'wires.txt').write_text(''.join(
    c + ' ' + ' '.join(f'{x:.1f},{y:.1f}' for x, y in cathode(c)) + '\n' for c in sorted(SHAPES)))
