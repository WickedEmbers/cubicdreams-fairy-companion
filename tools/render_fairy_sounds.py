# Renders the fairy-only listening samples (0.33.1, rule: she always sounds like a fairy; chime, bell and amethyst
# sounds only; pitch only ever upward). Option A, B and C per sound; none is today's sound.
# Usage: python3 -I tools/render_fairy_sounds.py OUTDIR   (needs ffmpeg with libvorbis). For listening only: never ship the output.
import json, os, subprocess, sys
A = __import__("os").path.expanduser("~/.gradle/caches/neoformruntime/assets")
idx = json.load(open(f"{A}/indexes/17.json"))["objects"]
def obj(name):
    h = idx[name]["hash"]; return f"{A}/objects/{h[:2]}/{h}"
SJ = json.load(open(obj("minecraft/sounds.json")))
ALLOWED = ("block.note_block.chime", "block.note_block.bell", "block.amethyst_block.chime", "block.amethyst_block.resonate",
           "block.amethyst_block.hit", "block.amethyst_cluster.hit", "block.amethyst_cluster.break", "block.small_amethyst_bud.break")
def files(ev):
    out = []
    for x in SJ[ev]["sounds"]:
        n = x if isinstance(x, str) else x["name"]
        if not isinstance(x, str) and x.get("type") == "event": out += files(n); continue
        out.append(obj(f"minecraft/sounds/{n}.ogg"))
    return out
def render(path, events, tail=0.5):
    """events: (event, pitch, volume, start seconds, variant). Pitch 1.0 to 2.0 only (never deeper)."""
    args, filt, labels = [], [], []
    for i, (ev, pitch, vol, at, var) in enumerate(events):
        assert ev in ALLOWED, ev
        assert 1.0 <= pitch <= 2.0, (ev, pitch)
        fs = files(ev); args += ["-i", fs[var % len(fs)]]
        filt.append(f"[{i}:a]aformat=channel_layouts=mono,asetrate=48000*{pitch:.4f},aresample=48000,volume={min(1.0, vol):.3f},adelay={int(at*1000)}:all=1[a{i}]")
        labels.append(f"[a{i}]")
    filt.append("".join(labels) + f"amix=inputs={len(events)}:normalize=0:dropout_transition=0,apad=pad_dur={tail}[out]")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", *args, "-filter_complex", ";".join(filt), "-map", "[out]", "-ac", "1", "-c:a", "libvorbis", "-q:a", "5", path], check=True)
def n(semi): return 2 ** (semi / 12)          # semitones above the sound's own pitch (0 to 12)
CH, BE, AM, AR, AH, CL = "block.note_block.chime", "block.note_block.bell", "block.amethyst_block.chime", "block.amethyst_block.resonate", "block.amethyst_block.hit", "block.amethyst_cluster.hit"
def run(ev, semis, gap, v=0.6, start=0.0): return [(ev, n(s), v, start + i * gap, i) for i, s in enumerate(semis)]
def one(ev, semi, v=0.6, at=0.0, var=0): return [(ev, n(semi), v, at, var)]
SOUNDS = {
 "01-idle-chime (now and then)": [("A-amethyst-shimmer", run(AM, [5, 9], 0.5, 0.6)), ("B-two-chimes", run(CH, [7, 12], 0.25, 0.45)), ("C-bell-and-shimmer", one(BE, 7, 0.35) + one(AM, 12, 0.5, 0.3))],
 "02-boop (poke, push)": [("A-chime-tap", one(CH, 12, 0.5)), ("B-amethyst-tap", one(AH, 9, 0.6)), ("C-cluster-tick", one(CL, 7, 0.6))],
 "03-giggle": [("A-chime-trill-up", run(CH, [7, 9, 11, 12], 0.07, 0.4)), ("B-amethyst-trill", run(AM, [4, 7, 9, 12], 0.09, 0.5)), ("C-bell-twinkle", run(BE, [12, 9, 12, 9], 0.08, 0.3))],
 "04-happy": [("A-chime-up-third", run(CH, [4, 7, 12], 0.12, 0.45)), ("B-bell-up", run(BE, [5, 9, 12], 0.12, 0.35)), ("C-amethyst-bright", run(AM, [7, 12], 0.18, 0.6))],
 "05-startle (Y pressed, surprised)": [("A-high-bell-ping", one(BE, 12, 0.45)), ("B-quick-chime-pair", run(CH, [12, 11], 0.05, 0.5)), ("C-cluster-snap", one(CL, 12, 0.7))],
 "06-alert (warning)": [("A-bell-twice", run(BE, [7, 7], 0.18, 0.5)), ("B-chime-three-fast", run(CH, [9, 9, 9], 0.12, 0.5)), ("C-bell-up-pair", run(BE, [5, 10], 0.15, 0.5))],
 "07-alert-urgent (creeper, lava)": [("A-bell-four-fast", run(BE, [9, 9, 9, 9], 0.09, 0.55)), ("B-chime-and-bell-clash", run(CH, [11, 11, 11], 0.1, 0.5) + run(BE, [10, 10, 10], 0.1, 0.4, 0.05)), ("C-bell-climb", run(BE, [5, 8, 11, 12], 0.08, 0.55))],
 "08-discover (a find, treasure)": [("A-amethyst-sparkle-run", run(AM, [0, 4, 7, 12], 0.1, 0.55)), ("B-chime-arpeggio", run(CH, [0, 4, 7, 12], 0.09, 0.45)), ("C-bell-then-shimmer", one(BE, 7, 0.4) + run(AM, [7, 12], 0.12, 0.5, 0.2))],
 "09-eat (treat, snack)": [("A-tiny-chime-nibbles", run(CH, [12, 12, 11], 0.09, 0.3)), ("B-cluster-crunch", run(CL, [9, 11], 0.1, 0.55)), ("C-amethyst-hits", run(AH, [10, 12], 0.12, 0.55))],
 "10-heal": [("A-amethyst-resonance-up", one(AR, 5, 0.6) + one(AM, 12, 0.5, 0.35)), ("B-soft-chime-chord", one(CH, 0, 0.35) + one(CH, 4, 0.35) + one(CH, 7, 0.35)), ("C-bell-chord", one(BE, 0, 0.3) + one(BE, 7, 0.3, 0.12) + one(BE, 12, 0.3, 0.24))],
 "11-zap (spark shot)": [("A-cluster-zing", one(CL, 12, 0.7) + one(CH, 12, 0.3, 0.03)), ("B-chime-flick", run(CH, [12, 7], 0.04, 0.5)), ("C-amethyst-flick", run(AH, [12, 12], 0.04, 0.6))],
 "12-shield (ward)": [("A-amethyst-resonate", one(AR, 3, 0.7)), ("B-bell-hum", one(BE, 0, 0.4) + one(BE, 0, 0.3, 0.25)), ("C-resonate-and-chime", one(AR, 0, 0.6) + one(CH, 7, 0.35, 0.2))],
 "13-revive (Rekindle)": [("A-long-bell-rise", run(BE, [0, 4, 7, 12], 0.2, 0.45)), ("B-amethyst-rise-chord", run(AM, [0, 4, 7, 12], 0.18, 0.55) + one(AR, 7, 0.5, 0.7)), ("C-chime-cascade", run(CH, [0, 2, 4, 7, 9, 12], 0.11, 0.4))],
 "14-fizzle (spell fails)": [("A-chime-slide-down", run(CH, [12, 9, 6, 3], 0.07, 0.4)), ("B-amethyst-drop", run(AM, [9, 4], 0.12, 0.5)), ("C-bell-wobble", run(BE, [8, 7, 8, 6], 0.07, 0.35))],
 "15-sad (high, never deep)": [("A-slow-chime-fall", run(CH, [9, 7, 4], 0.35, 0.35)), ("B-bell-sigh", run(BE, [7, 3], 0.45, 0.35)), ("C-amethyst-fall", run(AM, [7, 2], 0.4, 0.55))],
 "16-wee (hop, whee)": [("A-chime-zip-up", run(CH, [0, 3, 7, 10, 12], 0.05, 0.4)), ("B-amethyst-zip", run(AM, [2, 7, 12], 0.06, 0.55)), ("C-bell-zip", run(BE, [3, 8, 12], 0.06, 0.35))],
 "17-swarm-call (replaces the allay sound)": [("A-amethyst-chorus", run(AM, [0, 4, 7], 0.05, 0.5) + one(AR, 7, 0.6, 0.2) + run(CH, [12, 12], 0.15, 0.35, 0.4)), ("B-bell-fanfare", run(BE, [0, 4, 7, 12], 0.1, 0.45) + run(BE, [12, 12], 0.12, 0.4, 0.5)), ("C-many-chimes", [(CH, n(s), 0.3, 0.06 * i, i) for i, s in enumerate([0, 7, 4, 12, 9, 7, 12, 11])])],
 "18-angry-puff (replaces the cat hiss)": [("A-bell-stamp", run(BE, [6, 6, 6], 0.07, 0.45)), ("B-cluster-grumble", run(CL, [3, 2, 3, 2], 0.06, 0.55)), ("C-chime-huff", run(CH, [8, 6], 0.06, 0.45) + run(CH, [8, 6], 0.06, 0.45, 0.3))],
}
OUT = sys.argv[1]
for name, opts in SOUNDS.items():
    for label, ev in opts: render(f"{OUT}/{name}/{label}.ogg", ev)
# per-fairy pitch, only upward: five fairies saying the same happy sound, x1.00 to x1.16 and the wider x1.00 to x1.32
for top, tag in ((0.16, "x1.00-to-x1.16"), (0.32, "x1.00-to-x1.32-wider")):
    seq = []
    for f in range(5):
        k = 1 + top * f / 4
        seq += [(CH, min(2.0, k * n(s)), 0.45, f * 0.7 + i * 0.12, i) for i, s in enumerate([4, 7, 12 - 4])]
    render(f"{OUT}/19-per-fairy-pitch/five-fairies_{tag}.ogg", seq)
