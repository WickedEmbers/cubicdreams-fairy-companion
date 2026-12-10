"""0.40.3: 16x16 map icons for your fairies and wild
fairies, for JourneyMap 6 (assets/journeymap/icon/entity/cubicdreams_fairy_companion/<entity>.png, plus <entity>_outlined.png for its
outlined style) and FTB Chunks (FTB Library faces: assets/ftblibrary/textures/faces/cubicdreams_fairy_companion/<entity>.png).
A glowing body, two pale wings and a dark rim, so she reads on any map colour. Original pixel art, deterministic.
Usage: python3 -I tools/make_map_icons.py src/main/resources [preview.png]"""
import math, os, sys
from PIL import Image

S = 16
BODY = {"fairy": (255, 150, 205), "wild_fairy": (170, 235, 160)}  # yours pink, wild ones meadow green

def icon(body, outlined):
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); px = im.load()
    cx, cy = 7.5, 8.5
    for y in range(S):
        for x in range(S):
            # wings: two ovals up and out, pale blue, see-through
            for sx in (-1, 1):
                ex, ey = (x - (cx + sx * 4.2)) / 3.6, (y - (cy - 3.0)) / 2.9
                if ex * ex + ey * ey <= 1: px[x, y] = (200, 235, 255, 200)
    for y in range(S):
        for x in range(S):
            d = math.hypot(x - cx, y - cy)
            if d <= 3.6:  # the glowing body, brighter towards the middle
                t = max(0.0, 1 - d / 3.6)
                px[x, y] = tuple(int(b + (255 - b) * t * 0.8) for b in body) + (255,)
    # a dark rim around everything drawn, so the icon reads on snow and on grass alike (thicker when outlined)
    rim = Image.new("RGBA", (S, S), (0, 0, 0, 0)); rp = rim.load()
    reach = 2 if outlined else 1
    for y in range(S):
        for x in range(S):
            if px[x, y][3]: continue
            near = any(0 <= x + dx < S and 0 <= y + dy < S and px[x + dx, y + dy][3] and abs(dx) + abs(dy) <= reach
                       for dx in range(-reach, reach + 1) for dy in range(-reach, reach + 1))
            if near: rp[x, y] = (40, 20, 50, 230)
    rim.alpha_composite(im)
    return rim

root = sys.argv[1]
jm = os.path.join(root, "assets/journeymap/icon/entity/cubicdreams_fairy_companion")
ftb = os.path.join(root, "assets/ftblibrary/textures/faces/cubicdreams_fairy_companion")
os.makedirs(jm, exist_ok=True); os.makedirs(ftb, exist_ok=True)
shots = []
for name, body in BODY.items():
    plain, outl = icon(body, False), icon(body, True)
    plain.save(os.path.join(jm, f"{name}.png")); outl.save(os.path.join(jm, f"{name}_outlined.png"))
    plain.save(os.path.join(ftb, f"{name}.png"))
    shots += [plain, outl]
if len(sys.argv) > 2:  # a big preview on a grass and a snow background
    sheet = Image.new("RGBA", (len(shots) * 20 * 8, 2 * 20 * 8), (0, 0, 0, 255))
    for row, bg in enumerate([(95, 140, 60, 255), (235, 240, 245, 255)]):
        for i, s in enumerate(shots):
            tile = Image.new("RGBA", (20, 20), bg); tile.alpha_composite(s, (2, 2))
            sheet.paste(tile.resize((160, 160), Image.NEAREST), (i * 160, row * 160))
    sheet.save(sys.argv[2])
