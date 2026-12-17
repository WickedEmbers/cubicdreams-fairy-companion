"""Generates item textures: the Fairy Treat (0.24.0), a pink macaron, and the fairy guide (0.34.0), a lilac book. Original pixel
art, deterministic. Usage: python3 -I tools/make_item_textures.py src/main/resources/assets/cubicdreams_fairy_companion/textures/item"""
import sys
from PIL import Image
out = sys.argv[1]
S = 16
im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); px = im.load()
cx = 7.5
def shell(y0, y1, light, dark):
    for y in range(y0, y1 + 1):
        t = (y - y0) / max(1, y1 - y0)
        half = 6.0 - 2.2 * (abs(t - 0.5) * 2) ** 2   # rounded top and bottom
        for x in range(S):
            if abs(x - cx) <= half:
                edge = abs(x - cx) > half - 1 or y in (y0, y1)
                px[x, y] = (*dark, 255) if edge else (*light, 255)
shell(4, 7, (255, 170, 210), (200, 100, 150))      # top shell
for x in range(3, 13): px[x, 8] = (255, 245, 230, 255)  # cream
for x in (2, 13): px[x, 8] = (230, 210, 190, 255)
shell(9, 12, (255, 170, 210), (200, 100, 150))     # bottom shell
for x, y in ((5, 5), (6, 5), (9, 10), (10, 10)): px[x, y] = (255, 215, 235, 255)  # shine
for x, y, a in ((12, 1, 255), (11, 1, 160), (13, 1, 160), (12, 0, 160), (12, 2, 160)): px[x, y] = (255, 250, 200, a)  # sparkle
im.save(f"{out}/fairy_treat.png")

# 0.34.0: the fairy guide, a little lilac book with gold-edged pages, a glowing fairy on the cover and a sparkle.
im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); px = im.load()
cover, dark, spine = (190, 140, 230), (110, 70, 160), (140, 90, 190)
for y in range(2, 15):
    for x in range(3, 14):
        px[x, y] = (*cover, 255)
    px[3, y] = (*spine, 255); px[4, y] = (*spine, 255)
for x in range(3, 14): px[x, 2] = (*dark, 255); px[x, 14] = (*dark, 255)
for y in range(2, 15): px[13, y] = (*dark, 255); px[2, y] = (*dark, 255)
for y in range(3, 14): px[14, y] = (255, 240, 200, 255)   # page edges
for y in range(4, 14, 3): px[14, y] = (225, 200, 150, 255)
for x, y, c in ((8, 7, (255, 255, 230)), (7, 7, (255, 230, 250)), (9, 7, (255, 230, 250)), (8, 6, (255, 230, 250)), (8, 8, (255, 230, 250)),
                (6, 6, (210, 240, 255)), (10, 6, (210, 240, 255))):  # a glowing fairy with two little wings
    px[x, y] = (*c, 255)
for x in range(6, 11): px[x, 11] = (240, 200, 90, 255)     # a gold title line
for x, y, a in ((12, 0, 255), (11, 0, 150), (13, 0, 150), (12, 1, 150)): px[x, y] = (255, 250, 200, a)  # sparkle
im.save(f"{out}/fairy_guide.png")
# 1.1.0: the pressed-flower keepsake, a cream card with a flat pink flower, and the Fairy Locket, a small gold heart on a chain.
im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); px = im.load()
paper, edge = (245, 235, 210), (190, 170, 140)
for y in range(2, 15):
    for x in range(3, 13):
        px[x, y] = (*(edge if x in (3, 12) or y in (2, 14) else paper), 255)
for y in range(8, 14): px[8, y] = (90, 150, 80, 255)                     # stem
for x, y in ((7, 11), (6, 10), (9, 12), (10, 11)): px[x, y] = (110, 170, 90, 255)  # leaves
petal, core = (235, 130, 175), (250, 215, 110)
for x, y in ((8, 4), (7, 5), (9, 5), (6, 6), (10, 6), (7, 7), (9, 7), (8, 8), (6, 5), (10, 5), (7, 4), (9, 4)): px[x, y] = (*petal, 255)
px[8, 6] = (*core, 255); px[8, 5] = (*core, 255)
for x, y in ((7, 6), (9, 6)): px[x, y] = (215, 105, 150, 255)
im.save(f"{out}/pressed_flower.png")
im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); px = im.load()
chain = (200, 200, 210)
for x, y in ((5, 1), (6, 2), (7, 3), (8, 3), (9, 2), (10, 1), (4, 0), (11, 0)): px[x, y] = (*chain, 255)
gold, dark, light = (240, 190, 60), (170, 120, 30), (255, 235, 150)
heart = ["  ##   ##  ", " #### #### ", "###########", "###########", "###########", " ######### ", "  #######  ", "   #####   ", "    ###    ", "     #     "]
for j, row in enumerate(heart):
    for i, c in enumerate(row):
        if c == "#": px[2 + i, 4 + j] = (*gold, 255)
for j, row in enumerate(heart):  # outline
    for i, c in enumerate(row):
        if c != "#": continue
        n = [(i + di, j + dj) for di, dj in ((1, 0), (-1, 0), (0, 1), (0, -1))]
        if any(not (0 <= a < 11 and 0 <= b < len(heart)) or heart[b][a] != "#" for a, b in n): px[2 + i, 4 + j] = (*dark, 255)
for x, y in ((4, 6), (5, 6), (4, 7)): px[x, y] = (*light, 255)  # shine
for x, y in ((7, 8), (8, 8), (7, 9)): px[x, y] = (255, 150, 200, 255)  # a pink gem
im.save(f"{out}/fairy_locket.png")
# 1.3.0: Fairy Tea, a little white teacup of pink tea with steam, and Fairy Pie, a golden pie with pink berries and a sparkle.
im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); px = im.load()
cup, cupd, tea = (245, 245, 250), (180, 180, 200), (240, 140, 190)
for y in range(7, 13):
    w = 5 if y < 11 else 4 - (y - 11)
    for x in range(int(cx - w), int(cx + w) + 1):
        px[x, y] = (*(cupd if x in (int(cx - w), int(cx + w)) or y == 12 else cup), 255)
for x in range(3, 13): px[x, 7] = (*tea, 255)
px[3, 7] = px[12, 7] = (*cupd, 255)
for x, y in ((13, 8), (14, 9), (13, 10)): px[x, y] = (*cupd, 255)   # handle
for x in range(4, 12): px[x, 13] = (*cupd, 255)                      # saucer
for x, y, a in ((6, 4, 150), (7, 3, 120), (9, 5, 150), (10, 4, 120), (8, 1, 90)): px[x, y] = (255, 255, 255, a)  # steam
for x, y in ((6, 9), (7, 9)): px[x, y] = (255, 255, 255, 255)
im.save(f"{out}/fairy_tea.png")
im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); px = im.load()
crust, crustd, fill = (230, 180, 100), (170, 115, 55), (245, 150, 190)
for y in range(6, 13):
    for x in range(1, 15):
        if abs(x - 7.5) <= 6.5 - max(0, 8 - y) * 0.6:
            px[x, y] = (*(crustd if y == 12 or abs(x - 7.5) > 5.6 - max(0, 8 - y) * 0.6 else (fill if y < 9 else crust)), 255)
for x in range(3, 13, 2): px[x, 9] = (*crustd, 255)                  # crimped edge
for x, y in ((5, 7), (8, 6), (10, 7), (7, 8)): px[x, y] = (200, 40, 90, 255)  # berries
for x, y, a in ((12, 2, 255), (11, 2, 150), (13, 2, 150), (12, 1, 150), (12, 3, 150)): px[x, y] = (255, 250, 200, a)
im.save(f"{out}/fairy_pie.png")
