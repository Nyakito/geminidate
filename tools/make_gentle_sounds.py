"""Generates the Gentle alarm's five looping sounds into app/src/main/res/raw/gentle_*.ogg.

All of them are synthesised here, so we own them: soft sines, a marimba, a music
box, birdsong and a plucked harp. Each is a few seconds long and loops cleanly;
the app fades them in from a whisper. Needs ffmpeg (with libvorbis) on the PATH.

    python3 tools/make_gentle_sounds.py
"""
import math, os, random, struct, subprocess, tempfile, wave

RATE = 22050
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res", "raw")


def tone(freq, secs, amp, partials, decay, attack=0.008):
    """A note made of (ratio, level) partials with an exponential fade (decay = seconds to ~7%)."""
    n = int(RATE * secs)
    total = sum(l for _, l in partials)
    out = []
    for i in range(n):
        t = i / RATE
        env = min(1.0, t / attack) * math.exp(-2.6 * t / decay)
        s = sum(l * math.sin(2 * math.pi * freq * r * t) for r, l in partials)
        out.append(amp * env * s / total)
    return out


def pluck(freq, secs, amp, seed):
    """Karplus-Strong string: a burst of noise through a short, gently damped delay line."""
    rnd = random.Random(seed)
    period = max(2, int(RATE / freq))
    buf = [rnd.uniform(-1, 1) for _ in range(period)]
    out = []
    for i in range(int(RATE * secs)):
        a = buf[i % period]
        b = buf[(i + 1) % period]
        buf[i % period] = 0.4985 * (a + b)
        out.append(amp * a)
    # Soften the attack a touch.
    for i in range(min(60, len(out))):
        out[i] *= i / 60
    return out


def chirp(f0, f1, secs, amp):
    """A bird chirp: a quick pitch sweep with a smooth swell and fade."""
    n = int(RATE * secs)
    out, phase = [], 0.0
    for i in range(n):
        x = i / n
        f = f0 + (f1 - f0) * (x * x * (3 - 2 * x))
        phase += 2 * math.pi * f / RATE
        env = math.sin(math.pi * x) ** 2
        out.append(amp * env * math.sin(phase))
    return out


def place(buf, part, at):
    start = int(RATE * at)
    for i, s in enumerate(part):
        j = (start + i) % len(buf)  # wrap, so a long tail carries into the loop's start
        buf[j] += s


def blank(secs):
    return [0.0] * int(RATE * secs)


def chime():
    buf = blank(4.8)
    bell = [(1, 1.0), (2, 0.22), (3, 0.06)]
    for at, f, a in [(0.0, 523.25, 0.55), (0.42, 659.25, 0.55), (0.84, 783.99, 0.6), (2.1, 783.99, 0.35)]:
        place(buf, tone(f, 1.9, a, bell, 1.9, 0.012), at)
    return buf


def marimba():
    buf = blank(5.2)
    bar = [(1, 1.0), (3.93, 0.28), (9.2, 0.06)]
    # A rising and falling pentatonic figure, then a pause.
    notes = [392.0, 523.25, 587.33, 659.25, 783.99, 659.25, 587.33, 523.25]
    for k, f in enumerate(notes):
        place(buf, tone(f, 1.2, 0.5, bar, 0.7, 0.004), k * 0.24)
    place(buf, tone(392.0, 1.4, 0.4, bar, 0.9, 0.004), 2.6)
    place(buf, tone(523.25, 1.4, 0.45, bar, 0.9, 0.004), 2.84)
    return buf


def music_box():
    buf = blank(6.4)
    tine = [(1, 1.0), (5.4, 0.18), (2.0, 0.08)]
    melody = [(0.0, 1318.5), (0.4, 1568.0), (0.8, 2093.0), (1.2, 1975.5), (1.6, 1568.0), (2.0, 1318.5),
              (2.4, 1174.7), (2.8, 1318.5), (3.6, 1568.0), (4.0, 1318.5), (4.4, 1046.5)]
    for at, f in melody:
        place(buf, tone(f, 1.8, 0.45, tine, 1.4, 0.003), at)
    # A soft low note under the phrase.
    place(buf, tone(523.25, 2.4, 0.25, [(1, 1.0), (2, 0.1)], 2.2, 0.01), 0.0)
    place(buf, tone(392.0, 2.4, 0.22, [(1, 1.0), (2, 0.1)], 2.2, 0.01), 3.6)
    return buf


def birdsong():
    rnd = random.Random(7)
    buf = blank(6.0)
    t = 0.15
    while t < 5.4:
        kind = rnd.random()
        if kind < 0.5:  # two or three rising chirps
            for _ in range(rnd.randint(2, 3)):
                f0 = rnd.uniform(2600, 3200)
                place(buf, chirp(f0, f0 + rnd.uniform(700, 1300), 0.09, 0.5), t)
                t += 0.13
        elif kind < 0.8:  # a falling whistle
            f0 = rnd.uniform(3400, 3900)
            place(buf, chirp(f0, f0 - rnd.uniform(900, 1400), 0.22, 0.45), t)
            t += 0.3
        else:  # a quick trill
            for _ in range(6):
                place(buf, chirp(4100, 4500, 0.035, 0.35), t)
                t += 0.05
        t += rnd.uniform(0.35, 0.8)
    return buf


def harp():
    buf = blank(5.6)
    notes = [130.81, 164.81, 196.0, 261.63, 329.63, 392.0, 523.25, 659.25]
    for k, f in enumerate(notes):
        place(buf, pluck(f, 2.6, 0.45, k), k * 0.17)
    for k, f in enumerate([523.25, 392.0, 329.63]):
        place(buf, pluck(f, 2.2, 0.35, 20 + k), 2.9 + k * 0.3)
    return buf


SOUNDS = {"gentle_chime": chime, "gentle_marimba": marimba, "gentle_music_box": music_box,
          "gentle_birds": birdsong, "gentle_harp": harp}

with tempfile.TemporaryDirectory() as tmp:
    for name, make in SOUNDS.items():
        buf = make()
        peak = max(abs(s) for s in buf) or 1.0
        buf = [s / peak * 0.8 for s in buf]
        fade = int(RATE * 0.02)  # ease the loop's seam so it doesn't click
        for i in range(fade):
            buf[-1 - i] *= i / fade
            buf[i] *= i / fade
        wav = os.path.join(tmp, name + ".wav")
        with wave.open(wav, "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(RATE)
            w.writeframes(b"".join(struct.pack("<h", int(s * 32767)) for s in buf))
        ogg = os.path.abspath(os.path.join(OUT, name + ".ogg"))
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", wav, "-c:a", "libvorbis", "-q:a", "4", ogg], check=True)
        print("wrote", ogg, round(len(buf) / RATE, 1), "s", os.path.getsize(ogg) // 1024, "KB")
