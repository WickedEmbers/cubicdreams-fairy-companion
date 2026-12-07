"""Generates the 16x16 block textures: the fairy heart stone (a glowing pink crystal with a heart-shaped core) and the
fairy house (mossy little walls with a round door and window, and a toadstool-red roof with white spots).
Original pixel art, deterministic (fixed seed).
Usage: python3 -I tools/make_block_textures.py src/main/resources/assets/cubicdreams_fairy_companion/textures/block"""
import math, random, sys
from PIL import Image
out = sys.argv[1]
rnd = random.Random(16)
S = 16

def heart_stone():
    im = Image.new("RGBA", (S, S)); px = im.load()
    for y in range(S):
        for x in range(S):
            # crystal facets: diagonal bands of pink and lilac, lighter towards the top
            band = ((x + y) // 3) % 3
            base = [(242, 150, 205), (220, 160, 240), (250, 190, 225)][band]
            k = 1.0 - 0.25 * (y / (S - 1)) + rnd.uniform(-0.05, 0.05)
            px[x, y] = tuple(max(0, min(255, int(c * k))) for c in base) + (255,)
    # a small bright heart in the middle
    heart = ["01100110", "11111111", "11111111", "01111110", "00111100", "00011000"]
    for j, row in enumerate(heart):
        for i, ch in enumerate(row):
            if ch == "1": px[4 + i, 5 + j] = (255, 240, 250, 255)
    im.save(f"{out}/heart_stone.png")

def house_wall():
    im = Image.new("RGBA", (S, S)); px = im.load()
    for y in range(S):
        for x in range(S):
            v = rnd.uniform(-12, 12)
            px[x, y] = (int(150 + v), int(110 + v), int(70 + v), 255)  # wooden planks
            if y % 4 == 0: px[x, y] = (110, 80, 50, 255)
            if rnd.random() < 0.12: px[x, y] = (90, 150, 70, 255)     # moss
    for y in range(8, 16):  # round door
        for x in range(5, 11):
            if (x - 7.5) ** 2 / 9 + max(0, 10 - y) ** 2 / 9 <= 1.0: px[x, y] = (90, 55, 30, 255)
    px[9, 12] = (230, 200, 80, 255)
    for y in range(3, 6):  # a little glowing window
        for x in range(2, 5): px[x, y] = (255, 230, 150, 255)
    im.save(f"{out}/fairy_house_wall.png")

def house_roof():
    im = Image.new("RGBA", (S, S)); px = im.load()
    for y in range(S):
        for x in range(S):
            v = rnd.uniform(-10, 10)
            px[x, y] = (int(200 + v), int(50 + v / 2), int(50 + v / 2), 255)
    for _ in range(7):  # white spots
        cx, cy, r = rnd.randint(2, 13), rnd.randint(2, 13), rnd.choice([1, 1.5])
        for y in range(S):
            for x in range(S):
                if (x - cx) ** 2 + (y - cy) ** 2 <= r * r: px[x, y] = (245, 240, 235, 255)
    im.save(f"{out}/fairy_house_roof.png")

heart_stone(); house_wall(); house_roof()
