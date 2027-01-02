"""Draws O'clock's launcher icon: a dot-matrix clock face that is also the "O",
with a red dot for the apostrophe. Writes app/src/main/res/drawable/ic_launcher_fg.xml
(108 x 108 adaptive-icon foreground; everything sits inside the 66 dp safe circle).

    python3 tools/make_icon.py [preview.png]
"""
import math
import sys
from pathlib import Path

WHITE, RED = "#FFFFFFFF", "#FFD71921"
CX, CY, R = 50.0, 58.0, 19.0  # the face, a little left and down to make room for the '

dots = []  # (x, y, radius, colour)
# The rim: 12 dots, one per hour, the quarter hours a little bigger.
for h in range(12):
    a = math.radians(h * 30 - 90)
    dots.append((CX + R * math.cos(a), CY + R * math.sin(a), 3.8 if h % 3 == 0 else 2.9, WHITE))
# Hands at 10:10, the classic clock-face smile: minute hand to 2, hour hand to 10.
for i in (1, 2):
    a = math.radians(2 * 30 - 90)
    dots.append((CX + 5.4 * i * math.cos(a), CY + 5.4 * i * math.sin(a), 2.8, WHITE))
a = math.radians(10 * 30 - 90)
dots.append((CX + 6.0 * math.cos(a), CY + 6.0 * math.sin(a), 2.8, WHITE))
dots.append((CX, CY, 3.3, WHITE))  # the pin
# The apostrophe: a red dot with a short tail, up and to the right of the O.
dots.append((69.0, 30.5, 4.4, RED))
dots.append((67.4, 38.4, 2.2, RED))


def circle(x, y, r):
    return f"M{x - r:.2f},{y:.2f} a{r:.2f},{r:.2f} 0 1,0 {2 * r:.2f},0 a{r:.2f},{r:.2f} 0 1,0 {-2 * r:.2f},0"


def main():
    for x, y, r, _ in dots:  # adaptive icons are cropped to a 66 dp circle, centre 54,54
        assert math.hypot(x - 54, y - 54) + r <= 33, (x, y)
    lines = ['<?xml version="1.0" encoding="utf-8"?>',
             "<!-- Made by tools/make_icon.py: O'clock's clock-face O and red apostrophe. -->",
             '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" '
             'android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">']
    for x, y, r, c in dots:
        lines.append(f'    <path android:fillColor="{c}" android:pathData="{circle(x, y, r)}" />')
    lines.append("</vector>")
    out = Path(__file__).resolve().parent.parent / "app/src/main/res/drawable/ic_launcher_fg.xml"
    out.write_text("\n".join(lines) + "\n")
    print("wrote", out)
    if len(sys.argv) > 1:  # a preview: the icon on black, in a circle and a squircle-ish mask
        from PIL import Image, ImageDraw
        s = 8
        img = Image.new("RGB", (108 * s * 2 + 40, 108 * s), "white")
        for k in range(2):
            tile = Image.new("RGB", (108 * s, 108 * s), "black")
            d = ImageDraw.Draw(tile)
            for x, y, r, c in dots:
                d.ellipse([(x - r) * s, (y - r) * s, (x + r) * s, (y + r) * s], fill="#" + c[3:])
            mask = Image.new("L", tile.size, 0)
            md = ImageDraw.Draw(mask)
            if k == 0:
                md.ellipse([21 * s, 21 * s, 87 * s, 87 * s], fill=255)
            else:
                md.rounded_rectangle([18 * s, 18 * s, 90 * s, 90 * s], radius=22 * s, fill=255)
            img.paste(tile, (k * (108 * s + 40), 0), mask)
        img.resize((img.width // 4, img.height // 4), Image.LANCZOS).save(sys.argv[1])


main()
