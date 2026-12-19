#!/usr/bin/env python3
"""Genera icone, splash e immagini dello store dagli originali in store/originals.

Uso: python3 scripts/prepare-art.py [--preview percorso_anteprima]   (richiede Pillow, numpy, opencv)

- icona Play: 512x512 PNG, quadrato pieno opaco (Google Play arrotonda gli angoli da solo)
- grafica in evidenza: 1024x500 PNG senza trasparenza
- icona adattiva: 108 dp con 72 dp visibili; il titolo viene tolto perché la maschera lo taglierebbe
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


def without_title(icon: Image.Image) -> Image.Image:
    """Sostituisce il titolo con lo sfondo sfumato, stimato dai pixel liberi attorno, e richiude il rombo."""
    a = np.asarray(icon).astype(np.float64)
    mask = np.zeros(a.shape[:2], np.uint8)
    for x0, y0, x1, y1 in [(655, 1490, 1345, 1740), (435, 1700, 1560, 1940)]:
        mask[y0:y1, x0:x1] = 1
    # il rombo non deve influenzare il colore dello sfondo ricostruito
    diamond = (a[..., 0] > 220) & (a[..., 0] - a[..., 2] > 120)
    diamond[:1380] = False
    unknown = cv2.dilate(((mask > 0) | diamond).astype(np.uint8), np.ones((17, 17), np.uint8)) > 0
    # interpolazione armonica a 1/8 della risoluzione: il riempimento si raccorda ai bordi senza scalini
    q = 8
    u = unknown.reshape(2000 // q, q, 2000 // q, q).max((1, 3))
    low = cv2.resize(a, (2000 // q,) * 2, interpolation=cv2.INTER_AREA)
    low[u] = low[~u & (np.arange(2000 // q)[:, None] > 180)].mean(0)
    for _ in range(12000):
        n = np.pad(low, ((1, 1), (1, 1), (0, 0)), mode="edge")
        low[u] = ((n[:-2, 1:-1] + n[2:, 1:-1] + n[1:-1, :-2] + n[1:-1, 2:]) / 4)[u]
    fill = cv2.resize(low, (2000, 2000), interpolation=cv2.INTER_CUBIC)
    m = cv2.GaussianBlur(mask.astype(np.float32), (0, 0), 4)[..., None]
    img = Image.fromarray(np.clip(a * (1 - m) + fill * m, 0, 255).astype(np.uint8))
    s = 4
    # punta inferiore del rombo, coperta in origine dal titolo
    tip = Image.new("L", (400 * s, 200 * s), 0)
    t = np.linspace(0, 1, 40)
    p0, p1, p2 = np.array([940, 1508]), np.array([1002, 1539]), np.array([1064, 1508])
    curve = [tuple(((1 - k) ** 2 * p0 + 2 * k * (1 - k) * p1 + k * k * p2 - [800, 1400]) * s) for k in t]
    top = [((1064 + 50 - 800) * s, (1483 - 1400) * s), ((940 - 50 - 800) * s, (1483 - 1400) * s)]
    ImageDraw.Draw(tip).polygon(curve + top, fill=255)
    img.paste((254, 214, 45), (800, 1400), tip.resize((400, 200), Image.LANCZOS))
    return img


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
    icon = Image.open(SRC / "icon.jpg").convert("RGB")
    banner = Image.open(SRC / "banner.jpg").convert("RGB")
    art = Image.open(SRC / "splash.jpg").convert("RGB")

    icon.resize((512, 512), Image.LANCZOS).save(ROOT / "store/icon-512.png", optimize=True)
    icon.resize((512, 512), Image.LANCZOS).save(ROOT / "app/src/main/ic_launcher-playstore.png", optimize=True)
    feature = banner.resize((1024, 500), Image.LANCZOS)
    feature.save(ROOT / "store/feature-graphic-1024x500.png", optimize=True)

    layer = adaptive_layer(without_title(icon))
    for name, px in DENSITIES.items():
        d = RES / f"mipmap-{name}"
        d.mkdir(exist_ok=True)
        layer.resize((px, px), Image.LANCZOS).save(d / "ic_launcher_foreground.webp", quality=92, method=6)
    nodpi = RES / "drawable-nodpi"
    nodpi.mkdir(exist_ok=True)
    splash(art).save(nodpi / "splash_art.webp", quality=86, method=6)
    feature.save(nodpi / "menu_banner.webp", quality=88, method=6)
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
