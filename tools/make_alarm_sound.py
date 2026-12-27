"""Generates app/src/main/res/raw/alarm.wav: a harsh, looping two-tone square-wave alarm."""
import struct, wave, os

RATE = 22050
out = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw", "alarm.wav")

def square(freq, secs, amp=0.85):
    n = int(RATE * secs)
    period = RATE / freq
    return [amp if (i % period) < period / 2 else -amp for i in range(n)]

def silence(secs):
    return [0.0] * int(RATE * secs)

pattern = []
for _ in range(4):  # fast beep-beep-beep pairs
    pattern += square(1760, 0.07) + silence(0.03) + square(2350, 0.07) + silence(0.03)
pattern += silence(0.15)
pattern = pattern * 2  # ~1.9 s loop

with wave.open(out, "wb") as w:
    w.setnchannels(1)
    w.setsampwidth(2)
    w.setframerate(RATE)
    w.writeframes(b"".join(struct.pack("<h", int(s * 32767)) for s in pattern))
print("wrote", os.path.abspath(out), len(pattern) / RATE, "s")
