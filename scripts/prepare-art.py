#!/usr/bin/env python3
"""Genera icone, splash e immagini dello store dagli originali in store/originals.

Uso: python3 scripts/prepare-art.py [--preview percorso_anteprima]   (richiede Pillow, numpy, opencv)

- icona Play: 512x512 PNG, quadrato pieno opaco (Google Play arrotonda gli angoli da solo)
- grafica in evidenza: 1024x500 PNG senza trasparenza
- icona adattiva: 108 dp con 72 dp visibili, senza titolo perché la maschera lo taglierebbe

Le illustrazioni in store/originals sono senza titolo: lo aggiunge questo script da title.png
(disegnato da scripts/draw-title.py), alla grandezza finale di ogni immagine.
"""
import sys
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "store/originals"
RES = ROOT / "app/src/main/res"
DENSITIES = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}
# quadrato dell'icona (pixel dell'originale 2000x2000) che corrisponde ai 72 dp visibili
VIEW_CENTER, VIEW_SIZE = (1000, 840), 1900


# Riquadro del contorno al neon del titolo in ogni illustrazione, in pixel dell'originale.
TITLE_BOX = {
    "splash": (111, 174, 1017, 583),
    "banner": (642, 65, 1359, 382),
    "key-art": (366, 1418, 1636, 1908),
    "icon": (445, 1493, 1553, 1932),
}


def titled(name: str, width: int) -> Image.Image:
    """Illustrazione larga [width] con il titolo montato direttamente a quella grandezza, così resta nitido."""
    plate = Image.open(SRC / f"{name}.jpg").convert("RGB")
    title = Image.open(SRC / "title.png")
    k = width / plate.width
    out = plate.resize((width, round(plate.height * k)), Image.LANCZOS)
    ys, xs = np.where(np.asarray(title)[..., 3] > 250)
    x0, y0, x1, y1 = TITLE_BOX[name]
    sx, sy = (x1 - x0) * k / (xs.max() - xs.min()), (y1 - y0) * k / (ys.max() - ys.min())
    layer = title.resize((round(title.width * sx), round(title.height * sy)), Image.LANCZOS)
    out.paste(layer, (round(x0 * k - xs.min() * sx), round(y0 * k - ys.min() * sy)), layer)
    return out


def adaptive_layer(icon: Image.Image) -> Image.Image:
    full = VIEW_SIZE * 108 // 72
    x0, y0 = VIEW_CENTER[0] - full // 2, VIEW_CENTER[1] - full // 2
    pads = (max(0, -y0), max(0, y0 + full - 2000), max(0, -x0), max(0, x0 + full - 2000))
    a = np.asarray(icon)
    big = cv2.copyMakeBorder(a, *pads, cv2.BORDER_REPLICATE)
    soft = cv2.GaussianBlur(big, (0, 0), 45)
    inside = np.zeros(big.shape[:2], np.float32)
    inside[pads[0]:pads[0] + 2000, pads[2]:pads[2] + 2000] = 1
    return Image.fromarray(np.where(inside[..., None] > 0, big, soft)).crop((0, 0, full, full))


def splash(art: Image.Image) -> Image.Image:
    """Illustrazione 9:16 con il cielo allungato in alto: sui telefoni 19.5:9 e 20:9 il titolo resta intero."""
    extra = art.height * 3 // 20
    a = np.asarray(art)
    out = cv2.copyMakeBorder(a, extra, 0, 0, 0, cv2.BORDER_REPLICATE)
    soft = cv2.GaussianBlur(out, (0, 0), 40)
    out[:extra] = soft[:extra]
    return Image.fromarray(out)


def main() -> None:
    art = titled("splash", 1440)

    icon = titled("icon", 512)
    icon.save(ROOT / "store/icon-512.png", optimize=True)
    icon.save(ROOT / "app/src/main/ic_launcher-playstore.png", optimize=True)
    titled("key-art", 2000).save(ROOT / "store/key-art.jpg", quality=95, subsampling=0)
    feature = titled("banner", 1024).resize((1024, 500), Image.LANCZOS)
    feature.save(ROOT / "store/feature-graphic-1024x500.png", optimize=True)

    layer = adaptive_layer(Image.open(SRC / "icon.jpg").convert("RGB"))
    for name, px in DENSITIES.items():
        d = RES / f"mipmap-{name}"
        d.mkdir(exist_ok=True)
        layer.resize((px, px), Image.LANCZOS).save(d / "ic_launcher_foreground.webp", quality=92, method=6)
    nodpi = RES / "drawable-nodpi"
    nodpi.mkdir(exist_ok=True)
    splash(art).save(nodpi / "splash_art.webp", quality=90, method=6)
    titled("banner", 1440).save(nodpi / "menu_banner.webp", quality=88, method=6)
    for page in ("goal", "fight", "loot", "police", "special", "controls"):
        guide = Image.open(SRC / f"guide-{page}.jpg").convert("RGB").resize((1000, 1000), Image.LANCZOS)
        guide.save(nodpi / f"guide_{page}.webp", quality=84, method=6)

    if "--preview" in sys.argv:
        sheet = Image.new("RGB", (1240, 480), (238, 238, 238))
        x = 20
        for size in (432, 144, 72):
            vis = layer.resize((size * 3 // 2,) * 2, Image.LANCZOS).crop((size // 4, size // 4, size // 4 + size, size // 4 + size))
            mask = Image.new("L", (size * 4,) * 2, 0)
            ImageDraw.Draw(mask).ellipse([0, 0, size * 4, size * 4], fill=255)
            sheet.paste(vis, (x, 24), mask.resize((size, size), Image.LANCZOS))
            x += size + 20
        s = splash(art).resize((215, 440), Image.LANCZOS)
        sheet.paste(s, (1000, 20))
        sheet.save(sys.argv[sys.argv.index("--preview") + 1])


if __name__ == "__main__":
    main()
