# Renders the 0.29.0 sound listening samples (S1 to S5) from the vanilla assets in the Gradle cache.
# Usage: python3 -I tools/render_listening.py OUTDIR   (needs ffmpeg with libvorbis). For listening only: never ship the output.
import json, os, subprocess, sys, random
A = __import__("os").path.expanduser("~/.gradle/caches/neoformruntime/assets")
idx = json.load(open(f"{A}/indexes/17.json"))["objects"]
def obj(name):
    h = idx[name]["hash"]; return f"{A}/objects/{h[:2]}/{h}"
SJ = json.load(open(obj("minecraft/sounds.json")))
def files(ev):
    out = []
    for x in SJ[ev]["sounds"]:
        n = x if isinstance(x, str) else x["name"]
        if not isinstance(x, str) and x.get("type") == "event": out += files(n); continue
        out.append(obj(f"minecraft/sounds/{n}.ogg"))
    return out
def render(path, events, tail=0.6):
    """events: list of (event, pitch, volume, start_seconds, variant)"""
    args, filt, labels = [], [], []
    for i, (ev, pitch, vol, at, var) in enumerate(events):
        fs = files(ev); f = fs[var % len(fs)]
        args += ["-i", f]
        pitch = max(0.5, min(2.0, pitch)); vol = min(1.0, vol)
        filt.append(f"[{i}:a]aformat=channel_layouts=mono,asetrate=48000*{pitch:.4f},aresample=48000,volume={vol:.3f},adelay={int(at*1000)}:all=1[a{i}]")
        labels.append(f"[a{i}]")
    filt.append("".join(labels) + f"amix=inputs={len(events)}:normalize=0:dropout_transition=0,apad=pad_dur={tail}[out]")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", *args, "-filter_complex", ";".join(filt), "-map", "[out]", "-ac", "1", "-c:a", "libvorbis", "-q:a", "5", path], check=True)
def note(n): return 2 ** ((n - 12) / 12)
OUT = sys.argv[1]
def two(ev, p1, p2, v):  # the sound twice, at two pitches she uses
    return [(ev, p1, v, 0.0, 0), (ev, p2, v, 0.9, 1)]
def burst(ev, pitches, v, gap=0.18):
    return [(ev, p, v, i * gap, i) for i, p in enumerate(pitches)]
S1 = {
 # name: [(option label, events)] ; option A is always today's sound
 "01-chime (idle, now and then)": [
   ("A-today-allay-idle", two("entity.allay.ambient_with_item", 1.4, 1.9, 0.5)),
   ("B-amethyst-shimmer", two("block.amethyst_block.chime", 1.4, 1.9, 0.7)),
   ("C-note-chime", [("block.note_block.chime", note(18), 0.5, 0.0, 0), ("block.note_block.chime", note(22), 0.5, 0.25, 0)])],
 "02-boop (poke, push)": [
   ("A-today-allay-taken", two("entity.allay.item_taken", 1.4, 1.9, 0.6)),
   ("B-pop", two("entity.item.pickup", 1.4, 1.9, 0.5)),
   ("C-amethyst-tap", two("block.amethyst_cluster.hit", 1.4, 1.9, 0.7))],
 "03-giggle": [
   ("A-today-allay-idle", two("entity.allay.ambient_without_item", 1.5, 1.7, 0.6)),
   ("B-allay-given-high", two("entity.allay.item_given", 1.7, 1.9, 0.6)),
   ("C-allay-idle-item-high", two("entity.allay.ambient_with_item", 1.8, 2.0, 0.6))],
 "04-happy (cheer, chatter chirp)": [
   ("A-today-allay-given", two("entity.allay.item_given", 1.2, 1.6, 0.7)),
   ("B-allay-idle-item", two("entity.allay.ambient_with_item", 1.2, 1.6, 0.7)),
   ("C-orb-sparkle", two("entity.experience_orb.pickup", 1.2, 1.6, 0.4))],
 "05-startle": [
   ("A-today-allay-hurt", two("entity.allay.hurt", 1.5, 1.8, 0.5)),
   ("B-allay-thrown", two("entity.allay.item_thrown", 1.6, 1.9, 0.5)),
   ("C-amethyst-place", two("block.amethyst_cluster.place", 1.5, 1.8, 0.6))],
 "06-alert (DANGER: warnings, in bursts)": [
   ("A-today-allay-thrown", burst("entity.allay.item_thrown", [1.5, 1.65, 1.8, 1.95], 0.9)),
   ("B-bell-alarm", burst("block.bell.use", [1.5, 1.65, 1.8, 1.95], 0.6, 0.22)),
   ("C-bit-alarm", burst("block.note_block.bit", [note(18), note(22), note(18), note(22)], 0.7, 0.15))],
 "07-discover (treasure, good finds)": [
   ("A-today-allay-given", burst("entity.allay.item_given", [1.6, 1.7, 1.8], 0.7, 0.75)),
   ("B-amethyst-shimmer-run", burst("block.amethyst_block.chime", [1.4, 1.6, 1.8], 0.8, 0.3)),
   ("C-orb-run", burst("entity.experience_orb.pickup", [1.2, 1.4, 1.6, 1.8], 0.4, 0.12))],
 "08-eat (treats)": [
   ("A-today-allay-taken", two("entity.allay.item_taken", 1.3, 1.6, 0.6)),
   ("B-tiny-munch", two("entity.generic.eat", 1.7, 1.9, 0.5)),
   ("C-fox-nibble", two("entity.fox.eat", 1.5, 1.7, 0.6))],
 "09-heal (dewdrop, balm, heartsong)": [
   ("A-today-allay-thrown-same-as-alert", two("entity.allay.item_thrown", 1.3, 1.3, 0.9)),
   ("B-amethyst-resonate", two("block.amethyst_block.resonate", 1.3, 1.5, 0.8)),
   ("C-enchanted-shelf", two("block.chiseled_bookshelf.insert.enchanted", 1.3, 1.5, 0.9))],
 "10-zap (her spark in a fight)": [
   ("A-today-firework-twinkle", two("entity.firework_rocket.twinkle", 1.6, 1.9, 0.6)),
   ("B-amethyst-crack", two("block.amethyst_cluster.break", 1.6, 1.9, 0.7)),
   ("C-bit-zap", two("block.note_block.bit", note(22), note(24), 0.5))],
 "11-shield (petal ward)": [
   ("A-today-beacon-on", two("block.beacon.activate", 1.4, 1.8, 0.5)),
   ("B-beacon-power", two("block.beacon.power_select", 1.4, 1.8, 0.5)),
   ("C-enchanting", two("block.enchantment_table.use", 1.4, 1.8, 0.7))],
 "12-revive (Rekindle)": [
   ("A-today-totem", [("item.totem.use", 1.3, 1.0, 0.0, 0)]),
   ("B-anchor-charge", [("block.respawn_anchor.charge", 1.3, 1.0, 0.0, 0)]),
   ("C-conduit-awake", [("block.conduit.activate", 1.3, 1.0, 0.0, 0)])],
 "13-fizzle (a spell fails)": [
   ("A-today-fizz", two("block.fire.extinguish", 1.3, 1.6, 0.5)),
   ("B-candle-puff", two("block.candle.extinguish", 1.3, 1.6, 0.8)),
   ("C-bubble-pop", two("block.bubble_column.bubble_pop", 1.3, 1.6, 0.8))],
 "14-sad (unhappy, shunned)": [
   ("A-today-allay-hurt", two("entity.allay.hurt", 0.85, 1.1, 0.6)),
   ("B-allay-taken-slow", two("entity.allay.item_taken", 0.85, 1.1, 0.6)),
   ("C-falling-chime", [("block.note_block.chime", note(13), 0.5, 0.0, 0), ("block.note_block.chime", note(10), 0.5, 0.35, 0), ("block.note_block.chime", note(6), 0.5, 0.7, 0)])],
 "15-wee (whee! flying, swooping)": [
   ("A-today-allay-idle-same-as-chime", two("entity.allay.ambient_with_item", 1.3, 1.7, 0.6)),
   ("B-breeze-whoosh", two("entity.breeze.idle_air", 1.5, 1.8, 0.5)),
   ("C-allay-thrown", two("entity.allay.item_thrown", 1.5, 1.8, 0.6))],
}
for name, opts in S1.items():
    for label, ev in opts:
        render(f"{OUT}/S1-sound-palette/{name.split(' ')[0]}_{label}.ogg", ev)
# S2: per-fairy pitch, only higher. Today: one pitch for everyone. Proposed: x1.00 to x1.16 from her id, +0.02 to +0.04 by trait.
mults = [1.00, 1.04, 1.08, 1.12, 1.16]
for snd, base, v in [("giggle", 1.55, 0.6), ("chatter-chirp", 1.4, 0.7), ("sad", 0.85, 0.6)]:
    ev = {"giggle": "entity.allay.ambient_without_item", "chatter-chirp": "entity.allay.item_given", "sad": "entity.allay.hurt"}[snd]
    seq = [(ev, base * m, v, i * 1.1, 0) for i, m in enumerate(mults)]
    render(f"{OUT}/S2-per-fairy-pitch/{snd}_five-fairies_x1.00-to-x1.16.ogg", seq)
    seq = [(ev, base * m, v, i * 1.1, 0) for i, m in enumerate([1.00, 1.08, 1.16, 1.24, 1.32])]
    render(f"{OUT}/S2-per-fairy-pitch/{snd}_five-fairies_x1.00-to-x1.32-wider.ogg", seq)
# S3: note-block tunes
def tune(inst, notes, step, v=0.7, start=0.0):
    return [(f"block.note_block.{inst}", note(n), v, start + i * step, 0) for i, n in enumerate(notes) if n is not None]
S3 = {
 "befriended": [("A-bell", tune("bell", [6, 10, 13, 18], 0.16)), ("B-chime", tune("chime", [6, 10, 13, 18, 22], 0.13))],
 "new-tier": [("A-bell-fanfare", tune("bell", [13, 13, 18, None, 22], 0.14) + tune("bell", [18], 0, 0.7, 0.84)),
              ("B-pling-fanfare", tune("pling", [10, 13, 18, 13, 18, 22], 0.11))],
 "moon-gift": [("A-flute-lullaby", tune("flute", [13, 10, 13, 17, 15], 0.32, 0.6)), ("B-chime-lullaby", tune("chime", [18, 15, 13, 10, 13], 0.3, 0.6))],
 "swarm": [("A-pling-rush", tune("pling", [6, 8, 10, 11, 13, 15, 17, 18, 22], 0.06, 0.6)), ("B-bell-and-bit", tune("bell", [6, 13, 18], 0.12) + tune("bit", [10, 13, 15, 18, 22], 0.07, 0.4, 0.36))],
}
for name, opts in S3.items():
    for label, ev in opts: render(f"{OUT}/S3-tunes/{name}_{label}.ogg", ev, 0.8)
# S4: idle hum on note-block flute, alone and with a second fairy a third higher
mel = {"A": [10, 13, 15, 13, 10, 8, 6, None, 8, 10, 13, 10], "B": [13, 15, 17, 18, 17, 15, 13, None, 10, 13, 15, 13]}
third = {6: 10, 8: 11, 10: 13, 11: 15, 13: 17, 15: 18, 17: 20, 18: 22, 20: 24, 22: 25}
for k, m in mel.items():
    render(f"{OUT}/S4-hum/melody-{k}_one-fairy.ogg", tune("flute", m, 0.28, 0.45), 0.8)
    render(f"{OUT}/S4-hum/melody-{k}_two-fairies-harmony.ogg", tune("flute", m, 0.28, 0.45) + tune("flute", [third.get(n) if n is not None and third.get(n, 99) <= 24 else None for n in m], 0.28, 0.32), 0.8)
# S5: landing
S5 = [("A-amethyst-shimmer", two("block.amethyst_block.chime", 1.6, 1.8, 0.25)),
      ("B-amethyst-crack", two("block.small_amethyst_bud.break", 1.8, 2.0, 0.3)),
      ("C-amethyst-tap", two("block.amethyst_block.hit", 1.5, 1.7, 0.35))]
for label, ev in S5: render(f"{OUT}/S5-landing/landing_{label}.ogg", ev)
