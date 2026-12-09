#!/usr/bin/env python3
"""Draws nemesis-package/icon.png, Tilepad's icon in NEMESIS (its shortcut, My Packages, Package
Manager): four tiles on the launcher's dark tile, purple and green over red and blue. The geometry
is the app's ic_launcher.xml at 144 px, drawn four times larger and scaled down for smooth corners."""
from pathlib import Path
from PIL import Image, ImageDraw

SIZE, SCALE = 144, 4
UNIT = SIZE * SCALE / 64  # ic_launcher.xml is 64 dp across
TILE = (0x18, 0x1C, 0x24)
COLORS = {(14, 14): (0x8B, 0x6C, 0xFF), (35, 14): (0x34, 0xD2, 0x7B),   # purple, green
          (14, 35): (0xFF, 0x5A, 0x4F), (35, 35): (0x4C, 0x8D, 0xFF)}   # red, blue

def main():
    big = Image.new("RGBA", (SIZE * SCALE,) * 2, (0, 0, 0, 0))
    draw = ImageDraw.Draw(big)
    draw.rounded_rectangle((0, 0, SIZE * SCALE - 1, SIZE * SCALE - 1), radius=16 * UNIT, fill=TILE)
    for (x, y), color in COLORS.items():
        draw.rounded_rectangle((x * UNIT, y * UNIT, (x + 15) * UNIT, (y + 15) * UNIT), radius=4 * UNIT, fill=color)
    out = Path(__file__).resolve().parent.parent / "nemesis-package/icon.png"
    big.resize((SIZE, SIZE), Image.LANCZOS).save(out, optimize=True)
    print(out, out.stat().st_size, "bytes")

if __name__ == "__main__":
    main()
