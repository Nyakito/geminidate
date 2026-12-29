"""Generates GeminiDate's reminder sounds into geminidate/src/main/res/raw/.

Each category gets a short, distinct motif made of soft sine tones (with a
little second harmonic for a glassy edge) and smooth envelopes, so they are
easy to tell apart without looking. All synthesised here, so we own them.

    python3 tools/make_reminder_sounds.py
"""
import math, os, struct, wave

RATE = 22050
OUT = os.path.join(os.path.dirname(__file__), "..", "geminidate", "src", "main", "res", "raw")

def note(freq, secs, amp=0.5, attack=0.006, decay=None):
    """A sine note with a fast attack and an exponential fade (decay = time to ~4%)."""
    n = int(RATE * secs)
    decay = decay or secs
    out = []
    for i in range(n):
        t = i / RATE
        env = min(1.0, t / attack) * math.exp(-3.2 * t / decay)
        s = math.sin(2 * math.pi * freq * t) + 0.18 * math.sin(4 * math.pi * freq * t)
        out.append(amp * env * s / 1.18)
    return out

def rest(secs):
    return [0.0] * int(RATE * secs)

def mix(*parts):
    n = max(len(p) for p in parts)
    return [sum(p[i] for p in parts if i < len(p)) for i in range(n)]

def seq(*items):
    out = []
    for it in items:
        out += it
    return out

# Note frequencies (equal temperament).
def hz(name):
    names = {"C": -9, "D": -7, "E": -5, "F": -4, "G": -2, "A": 0, "B": 2}
    base = names[name[0]]
    acc = 1 if "#" in name else (-1 if "b" in name[1:] else 0)
    octave = int(name[-1])
    return 440.0 * 2 ** ((base + acc + 12 * (octave - 4)) / 12)

SOUNDS = {
    # General: two-note chime, up a fifth.
    "rem_general": seq(note(hz("E5"), 0.22), note(hz("B5"), 0.55)),
    # Work: three quick level blips, businesslike.
    "rem_work": seq(note(hz("A5"), 0.09, decay=0.08), rest(0.05), note(hz("A5"), 0.09, decay=0.08),
                    rest(0.05), note(hz("D6"), 0.35, decay=0.3)),
    # Health: soft, low triple pulse, gentle on the ear.
    "rem_health": seq(*(seq(note(hz("G4"), 0.16, amp=0.45, decay=0.14), rest(0.06)) for _ in range(3)),
                      note(hz("D5"), 0.5, amp=0.4)),
    # Social: bright arpeggio up and back.
    "rem_social": seq(note(hz("C5"), 0.1), note(hz("E5"), 0.1), note(hz("G5"), 0.1),
                      note(hz("C6"), 0.18), note(hz("G5"), 0.4)),
    # Errand: two falling notes, like a shop bell.
    "rem_errand": seq(note(hz("G5"), 0.18), note(hz("D5"), 0.5)),
    # Event: a bell with a long tail (two detuned partials).
    "rem_event": mix(note(hz("F5"), 1.1, amp=0.45, decay=1.0), note(hz("F5") * 2.01, 1.1, amp=0.12, decay=0.6),
                     rest(0.0)),
    # Walk: a marching left-right loop (~2 s), meant to repeat until you walk.
    "rem_walk": seq(*(seq(note(hz("D5"), 0.12, decay=0.1), rest(0.13), note(hz("A5"), 0.12, decay=0.1), rest(0.13))
                      for _ in range(3)), note(hz("D6"), 0.25, decay=0.2), rest(0.25)),
}

os.makedirs(OUT, exist_ok=True)
for name, samples in SOUNDS.items():
    peak = max(1e-9, max(abs(s) for s in samples))
    gain = 0.9 / peak
    path = os.path.join(OUT, name + ".wav")
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, s * gain)) * 32767)) for s in samples))
    print(f"wrote {os.path.relpath(path)}  {len(samples) / RATE:.2f} s")
