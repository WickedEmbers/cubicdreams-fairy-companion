"""Generates the Fairy Treat item texture (0.24.0): a little pink macaron with a cream filling and a sparkle. Original pixel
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
