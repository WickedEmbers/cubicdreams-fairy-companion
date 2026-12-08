# Checks that every message wording uses only placeholders the old single wording had.
# Usage: python3 -I tools/check_lang.py OLD_en_us.json NEW_en_us.json
import json, re, sys
old = json.load(open(sys.argv[1])); new = json.load(open(sys.argv[2]))
def idx(s):
    used = set(); j = 0
    for m in re.finditer(r"%(?:(\d+)\$)?([sd%])", s):
        if m.group(2) == "%": continue
        if m.group(1): used.add(int(m.group(1)) - 1)
        else: used.add(j); j += 1
    return used
def base(k):
    k = re.sub(r"\.(\d+)$", "", k)
    k = re.sub(r"\.(cheeky|shy|bold|dreamy|diligent)$", "", k)
    k = re.sub(r"\.(calm|urgent)$", "", k)
    return k
ref = {}
for k, v in old.items():
    if k.startswith("message."): ref.setdefault(base(k), set()).update(idx(v))
bad = 0
for k, v in new.items():
    if not k.startswith("message."): continue
    b = base(k)
    if b in ref:
        u = idx(v)
        if not u <= ref[b] or (ref[b] and 0 in ref[b] and v.count("%") == 0):
            print("ARGS", k, sorted(u), sorted(ref[b]), v); bad += 1
        if len(u) < len(ref[b]): print("drops arg:", k, sorted(u), sorted(ref[b]), "|", v)
for k, v in new.items():
    if k.startswith("chatter."):
        u = idx(v)
        if max(u, default=-1) > 6: print("ARGS chatter", k, v); bad += 1
print("bad", bad)
