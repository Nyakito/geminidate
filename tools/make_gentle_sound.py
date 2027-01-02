"""Generates app/src/main/res/raw/gentle.wav: the Gentle alarm's soft, looping chime.

Three rising bell notes (soft sines with a touch of second harmonic) and a long
rest, so it reads as a morning chime rather than a siren. The app fades it in.

    python3 tools/make_gentle_sound.py
"""
import math, os, struct, wave

RATE = 22050
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw", "gentle.wav")
LOOP = 4.8  # seconds


def bell(freq, secs, amp):
    n = int(RATE * secs)
    out = []
    for i in range(n):
        t = i / RATE
        env = min(1.0, t / 0.012) * math.exp(-2.6 * t / secs)
        s = math.sin(2 * math.pi * freq * t) + 0.22 * math.sin(4 * math.pi * freq * t) + 0.06 * math.sin(6 * math.pi * freq * t)
        out.append(amp * env * s / 1.28)
    return out


buf = [0.0] * int(RATE * LOOP)
# C major, rising, then the top note again softer: do-mi-sol ... sol.
for start, freq, amp in [(0.0, 523.25, 0.55), (0.42, 659.25, 0.55), (0.84, 783.99, 0.6), (2.1, 783.99, 0.35)]:
    tone = bell(freq, 1.9, amp)
    at = int(RATE * start)
    for i, s in enumerate(tone):
        if at + i < len(buf):
            buf[at + i] += s

peak = max(abs(s) for s in buf)
buf = [s / peak * 0.8 for s in buf]
# Ease the last 20 ms to zero so the loop joins without a click.
fade = int(RATE * 0.02)
for i in range(fade):
    buf[-1 - i] *= i / fade

with wave.open(OUT, "wb") as w:
    w.setnchannels(1)
    w.setsampwidth(2)
    w.setframerate(RATE)
    w.writeframes(b"".join(struct.pack("<h", int(s * 32767)) for s in buf))
print("wrote", os.path.abspath(OUT), LOOP, "s")
