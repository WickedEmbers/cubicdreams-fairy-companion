"""Generates the 18x18 status-effect icons: Fairy's Blessing (a four-point sparkle with wings), Steady (a petal shield)
Ethereal (a faint, hollow sparkle)
and Brittle (a cracked grey shield); 0.24.0: the fairy frame for each fairy mark (the game draws the vanilla icon inside
it at run time). Original pixel art, deterministic.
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

def brittle():
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); px = im.load()
    for y in range(S):
        for x in range(S):
            # a grey shield with a jagged crack down it
            nx, ny = (x - c) / 7.0, (y - 2) / 14.0
            if 0 <= ny <= 1 and abs(nx) <= (1 - ny ** 2.2) ** 0.5:
                rim = abs(nx) > (1 - ny ** 2.2) ** 0.5 - 0.22 or ny > 0.9 or ny < 0.07
                px[x, y] = (90, 95, 105, 255) if rim else (150, 155, 165, 255)
    crack = [(9, 3), (8, 5), (10, 7), (8, 9), (9, 11), (8, 13)]
    for (x0, y0), (x1, y1) in zip(crack, crack[1:]):
        for t in range(9):
            px[round(x0 + (x1 - x0) * t / 8), round(y0 + (y1 - y0) * t / 8)] = (0, 0, 0, 0)
    im.save(f"{out}/brittle.png")

def frame(name, rgb):
    """A soft ring in the mark's colour along the edge, with a little four-point sparkle in each corner; the middle stays clear."""
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); px = im.load()
    for y in range(S):
        for x in range(S):
            edge = min(x, y, S - 1 - x, S - 1 - y)
            if edge == 0 and 3 <= x <= S - 4 or edge == 0 and 3 <= y <= S - 4: px[x, y] = (*rgb, 150)
    for cx, cy in ((1, 1), (S - 2, 1), (1, S - 2), (S - 2, S - 2)):
        for dx, dy, a in ((0, 0, 255), (1, 0, 200), (-1, 0, 200), (0, 1, 200), (0, -1, 200)):
            x, y = cx + dx, cy + dy
            if 0 <= x < S and 0 <= y < S: px[x, y] = (255, 240, 250, a) if (dx, dy) == (0, 0) else (*rgb, a)
    im.save(f"{out}/{name}.png")

blessing(); steady(); ethereal(); brittle()
for name, rgb in (("fairy_night_vision", (184, 200, 255)), ("fairy_featherfall", (247, 240, 224)), ("fairy_fire_ward", (255, 176, 112)),
                  ("fairy_air", (159, 224, 255)), ("fairy_ward", (249, 200, 216)), ("fairy_hearts", (255, 216, 107)), ("fairy_bloom", (247, 160, 200))):
    frame(name, rgb)

# 0.33.0: the two shun effects. A pair of fairy wings; Fairy Wrath hot pink with sparks, Shunned grey-lavender with a red slash.
WINGS = ["..................", "..................", "..###........###..", ".#####......#####.", ".######....######.", ".#######..#######.",
         "..######.########.", "..#######.######..", "...#####.##.####..", "....####.##.###...", "...#####.##.####..", "..######....#####.",
         "..#####......####.", "...###........##..", "..................", "..................", "..................", ".................."]
def wings(name, fill, edge, body, extra):
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); px = im.load()
    for y, row in enumerate(WINGS):
        for x, c in enumerate(row):
            if c != "#": continue
            e = any(not (0 <= x + dx < S and 0 <= y + dy < S) or WINGS[y + dy][x + dx] != "#" for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            px[x, y] = edge if e else fill
    for y in range(6, 11): px[9, y] = body
    extra(px)
    im.save(f"{out}/{name}.png")
def sparks(px):
    for p in ((8, 1), (10, 1), (9, 0), (2, 15), (15, 15), (9, 15), (9, 16)): px[p] = (255, 230, 120, 255)
def slash(px):
    for i in range(13):
        for dx in (0, 1):
            if 2 + i + dx < S: px[2 + i + dx, 2 + i] = (200, 40, 50, 255)
wings("fairy_wrath", (235, 80, 110, 255), (140, 20, 50, 255), (255, 230, 120, 255), sparks)
wings("shunned", (200, 190, 220, 255), (110, 100, 130, 255), (230, 230, 240, 255), slash)
