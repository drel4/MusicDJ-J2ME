#!/usr/bin/env python3
"""Regenerate res/ic_*32.png and res/ic_*16.png from the BMP sources in icons/.

Requires Pillow (pip install pillow). The gray background (#C0C0C0) is keyed out
to transparency. 24x24 variants are intentionally not generated.
"""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "icons"
OUT = ROOT / "res"
NAMES = ["drums", "bass", "piano", "trumpet"]


def keyed(path: Path, size: int) -> Image.Image:
    im = Image.open(path).convert("RGBA")
    if im.size != (size, size):
        raise SystemExit(f"unexpected size for {path}: {im.size}")
    px = im.load()
    for y in range(size):
        for x in range(size):
            r, g, b, _ = px[x, y]
            if (r, g, b) == (192, 192, 192):
                px[x, y] = (0, 0, 0, 0)
    return im


def main() -> None:
    OUT.mkdir(exist_ok=True)
    for name in NAMES:
        keyed(SRC / f"{name}.bmp", 32).save(OUT / f"ic_{name}32.png")
        keyed(SRC / f"{name}_16.bmp", 16).save(OUT / f"ic_{name}16.png")
        old24 = OUT / f"ic_{name}24.png"
        if old24.exists():
            old24.unlink()
        print(f"{name}: 32px + 16px")


if __name__ == "__main__":
    main()
