"""Generates the 18x18 status-effect icons: Fairy's Blessing (a four-point sparkle with wings), Steady (a petal shield)
and Ethereal (a faint, hollow sparkle). Original pixel art, deterministic.
Usage: python3 -I tools/make_effect_icons.py src/main/resources/assets/cubicdreams_fairy_companion/textures/mob_effect"""
import math, sys
from PIL import Image
out = sys.argv[1]
S = 18; c = (S - 1) / 2

def star(px, rgb, alpha_scale=1.0, hollow=False):
    for y in range(S):
        for x in range(S):
            dx, dy = abs(x - c), abs(y - c)
            # four-point star: arms along the axes that taper to a point 8 pixels out, plus a round heart
            lo, hi = min(dx, dy), max(dx, dy)
            arm = 1 - lo / max(0.01, 2.2 * (1 - hi / 8.2)) if hi < 8.2 else 0
            v = max(0.0, arm, 1 - math.hypot(dx, dy) / 3.4)
            if hollow and math.hypot(dx, dy) < 2.2: v *= 0.25
            if v > 0.05:
                a = int(255 * min(1.0, v * 1.6) * alpha_scale)
                px[x, y] = (*rgb, a)

def blessing():
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); px = im.load()
    # wings: two soft ovals behind, pale blue
    for y in range(S):
        for x in range(S):
            for sx in (-1, 1):
                ex, ey = (x - (c + sx * 4.5)) / 4.2, (y - (c - 2.5)) / 3.0
                if ex * ex + ey * ey <= 1: px[x, y] = (190, 230, 255, 120)
    star(px, (255, 160, 200))
    px[int(c), int(c)] = (255, 255, 255, 255)
    im.save(f"{out}/blessing.png")

def steady():
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); px = im.load()
    for y in range(S):
        for x in range(S):
            # a shield: round top, pointed bottom; petal pink with a darker rim
            nx, ny = (x - c) / 7.0, (y - 2) / 14.0
            inside = 0 <= ny <= 1 and abs(nx) <= (1 - ny ** 2.2) ** 0.5
            if inside:
                rim = abs(nx) > (1 - ny ** 2.2) ** 0.5 - 0.22 or ny > 0.9 or ny < 0.07
                px[x, y] = (200, 90, 130, 255) if rim else (245, 150, 185, 255)
    # a leaf vein down the middle
    for y in range(4, 14): px[int(c), y] = (255, 210, 225, 255)
    im.save(f"{out}/steady.png")

def ethereal():
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); px = im.load()
    star(px, (200, 235, 255), alpha_scale=0.7, hollow=True)
    im.save(f"{out}/ethereal.png")

blessing(); steady(); ethereal()
