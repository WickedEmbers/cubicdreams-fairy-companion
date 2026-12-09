#!/usr/bin/env python3
"""Checks that every page of the in-game fairy guide fits the vanilla book (114 px wide, 14 lines).

Usage: check_guide_pages.py <en_us.json> <minecraft-resources.jar>
The jar is build/moddev/artifacts/neoforge-*-client-extra-aka-minecraft-resources.jar (after a build).
Widths come from the real ascii.png, wrapping follows Minecraft's StringSplitter (greedy, breaks at spaces).
Only plain ASCII and section-sign formatting codes are allowed, so every glyph width is known.
Prints nothing to disk; exit 1 if a page is too long or uses another character."""
import io, json, re, sys, zipfile
from PIL import Image

WIDTH, LINES, PREFIX = 114, 14, "book.cubicdreams_fairy_companion.guide.page."

def widths(jar):
    with zipfile.ZipFile(jar) as z:
        img = Image.open(io.BytesIO(z.read("assets/minecraft/textures/font/ascii.png"))).convert("RGBA")
    w = {}
    for code in range(33, 127):
        x0, y0 = (code % 16) * 8, (code // 16) * 8
        right = max((x for x in range(8) for y in range(8) if img.getpixel((x0 + x, y0 + y))[3]), default=-1)
        w[chr(code)] = right + 2  # glyph width + 1 px spacing
    w[" "] = 4
    return w

def runs(text):
    """(char, bold) for each visible character; '\n' kept as a break."""
    bold, out, i = False, [], 0
    while i < len(text):
        c = text[i]
        if c == "§" and i + 1 < len(text):
            f = text[i + 1].lower()
            bold = True if f == "l" else (bold if f in "mnok" else False)
            i += 2; continue
        out.append((c, bold)); i += 1
    return out

def lines(text, w):
    result = []
    for para in text.split("\n"):
        chars, line, width, last_space = runs(para), [], 0, -1
        for c, b in chars:
            cw = w[c] + (1 if b and c != " " else 0)
            if width + cw > WIDTH and line:
                if c == " ":  # the space is eaten by the break
                    result.append(line); line, width, last_space = [], 0, -1; continue
                if last_space >= 0:
                    result.append(line[:last_space]); line = line[last_space + 1:]
                else:
                    result.append(line); line = []
                width = sum(w[x] + (1 if bb and x != " " else 0) for x, bb in line); last_space = -1
                for k, (x, _) in enumerate(line):
                    if x == " ": last_space = k
            if c == " ": last_space = len(line)
            line.append((c, b)); width += cw
        result.append(line)
    return ["".join(c for c, _ in l) for l in result]

def main(lang, jar):
    w, data = widths(jar), json.load(open(lang, encoding="utf-8"))
    pages = sorted((int(k[len(PREFIX):]), v) for k, v in data.items() if k.startswith(PREFIX))
    bad = 0
    if [n for n, _ in pages] != list(range(1, len(pages) + 1)):
        print("page numbers have a gap"); bad += 1
    for n, text in pages:
        odd = sorted({c for c in text if c != "\n" and c != "§" and c not in w})
        if odd: print(f"page {n}: characters with unknown width: {odd!r}"); bad += 1; continue
        ls = lines(text, w)
        if len(ls) > LINES:
            print(f"page {n}: {len(ls)} lines (max {LINES}), cut after: {ls[LINES-1]!r}"); bad += 1
    print(f"{len(pages)} pages checked, {bad} problem(s)")
    return 1 if bad else 0

if __name__ == "__main__":
    sys.exit(main(*sys.argv[1:3]))
