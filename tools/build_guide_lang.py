#!/usr/bin/env python3
"""Lays out the in-game fairy guide on book pages and writes them into a language file (0.34.0).

Usage: build_guide_lang.py <guide_en.txt> <en_us.json> <minecraft-resources.jar>
The text file is the source (its header explains the format). Pages are filled the way the vanilla book wraps text
(tools/check_guide_pages.py): a paragraph that doesn't fit is split between sentences, and the rest goes on the next page. Every old book.cubicdreams_fairy_companion.guide.page.N key is replaced; other keys keep their order.
Writes only the language file; exit 1 (and nothing written) if a piece can't fit on any page."""
import json, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_guide_pages as chk

PREFIX = chk.PREFIX

def blocks(src):
    out, para = [], []
    def flush():
        if para:
            verbatim = all(l.startswith("|") for l in para)
            text = "\n".join(l[1:] for l in para) if verbatim else " ".join(l.strip() for l in para)
            out.append(("para", "\n".join(l + "§r" if "§" in l else l for l in text.split("\n"))))
            para.clear()
    for line in open(src, encoding="utf-8").read().split("\n"):
        if line.startswith("#") and not line.startswith("##"): continue
        if line.startswith("## "): flush(); out.append(("heading", "§5§l" + line[3:] + "§r"))
        elif line.strip() == "===": flush(); out.append(("page", None))
        elif not line.strip(): flush()
        else: para.append(line)
    flush()
    return out

def layout(items, w):
    pages, cur = [], []
    count = lambda parts: len(chk.lines("\n".join(parts), w)) if parts else 0
    def new_page():
        if cur: pages.append("\n".join(cur)); cur.clear()
    for kind, text in items:
        if kind == "page": new_page(); continue
        if kind == "heading": new_page(); cur.append(text); continue
        pieces = [text]
        while pieces:
            piece = pieces.pop(0)
            trial = cur + ([""] if cur else []) + [piece]
            if count(trial) <= chk.LINES: cur[:] = trial; continue
            # fill this page with as many whole sentences as fit, and carry the rest over
            parts = re.split(r"(?<=[.!?]) ", piece)
            for k in range(len(parts) - 1, 0, -1):
                t = cur + ([""] if cur else []) + [" ".join(parts[:k])]
                if count(t) <= chk.LINES: cur[:] = t; new_page(); pieces.insert(0, " ".join(parts[k:])); break
            else:
                if not cur: sys.exit(f"can't fit on a page: {piece[:60]!r}")
                new_page(); pieces.insert(0, piece)
    new_page()
    return pages

def main(src, lang, jar):
    w = chk.widths(jar)
    pages = layout(blocks(src), w)
    data = {k: v for k, v in json.load(open(lang, encoding="utf-8")).items() if not k.startswith(PREFIX)}
    data.update({f"{PREFIX}{i}": p for i, p in enumerate(pages, 1)})
    with open(lang, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2); f.write("\n")
    print(f"{len(pages)} pages written")

if __name__ == "__main__":
    main(*sys.argv[1:4])
