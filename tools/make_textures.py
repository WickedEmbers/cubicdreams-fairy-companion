"""Generates the fairy sprite sheet (fuzzy body left, wing right; white, tinted in game). Deterministic (fixed seed).
Usage: python3 -I tools/make_textures.py src/main/resources/assets/cubicdreams_fairy_companion/textures/entity"""
import math, random, sys
from PIL import Image, ImageDraw
out = sys.argv[1]
rnd = random.Random(8)

# body: a soft, fuzzy ball. Solid middle, fur strands fading out at the edge.
S = 64; c = (S - 1) / 2
body = Image.new("RGBA", (S, S), (0, 0, 0, 0))
px = body.load()
core, edge = 15.0, 29.0
fur = [rnd.uniform(-3.5, 3.5) for _ in range(90)]  # per-angle fur length
for y in range(S):
    for x in range(S):
        dx, dy = x - c, y - c
        r = math.hypot(dx, dy)
        a = (math.atan2(dy, dx) + math.pi) / (2 * math.pi) * len(fur)
        i = int(a) % len(fur); f = a - int(a)
        reach = edge + fur[i] * (1 - f) + fur[(i + 1) % len(fur)] * f
        if r <= core:
            alpha = 255
        elif r < reach:
            t = (r - core) / (reach - core)
            alpha = int(255 * (1 - t) ** 1.6 * rnd.uniform(0.75, 1.0))
        else:
            alpha = 0
        # a little shading: lighter towards the upper left
        shade = 1.0 - 0.18 * max(0, (dx + dy) / (S * 0.7))
        v = int(255 * max(0.75, min(1, shade)))
        px[x, y] = (v, v, v, alpha)

# wing: a translucent teardrop with a brighter rim and two veins. Root at the left middle, tip at the upper right.
W = 64
wing = Image.new("RGBA", (W, W), (0, 0, 0, 0))
d = ImageDraw.Draw(wing)
pts = []
for k in range(64):
    t = k / 63 * 2 * math.pi
    # teardrop: x from 0 (root) to ~60, tilted up
    x = 30 * (1 - math.cos(t)) ; y = 16 * math.sin(t) * (1 - math.cos(t)) / 2
    ang = -0.45
    xr = x * math.cos(ang) - y * math.sin(ang); yr = x * math.sin(ang) + y * math.cos(ang)
    pts.append((2 + xr, 40 + yr))
d.polygon(pts, fill=(235, 245, 255, 120))
d.line(pts + [pts[0]], fill=(255, 255, 255, 210), width=2)
for ang in (-0.30, -0.62):
    d.line([(3, 40), (3 + 46 * math.cos(ang), 40 + 46 * math.sin(ang))], fill=(255, 255, 255, 150), width=1)

# one sheet (body left, wing right), so the game draws them in one batch, in order
sheet = Image.new("RGBA", (128, 64), (0, 0, 0, 0))
sheet.paste(body, (0, 0)); sheet.paste(wing, (64, 0))
sheet.save(f"{out}/fairy.png")
