#!/usr/bin/env python3
"""
Genera l'icona per Google Play (512x512 PNG, sRGB, quadrata, senza ombre esterne né angoli
arrotondati: Google Play applica da sé maschera e ombra) con la stessa geometria dei vettoriali
app/src/main/res/drawable/ic_launcher_{background,foreground}.xml (canvas 108x108 dp).

Uso: python3 scripts/render-play-icon.py [percorso_output] [--preview percorso_anteprima]
Richiede Pillow.
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ASPHALT = (0x1C, 0x18, 0x24)
DARK_A = (0x3B, 0x34, 0x49)
DARK_B = (0x34, 0x2F, 0x42)
CENTER = (0xF2, 0x87, 0x7E)
CENTER_RING = (0xF6, 0xB4, 0x8A)
POLE = (0x16, 0x13, 0x1C)
OUTLINE = (0x16, 0x13, 0x1C)
CLOTH = (0x9F, 0xC3, 0xCF)
KNOB = (0xF4, 0xEF, 0xEA)
SHADOW = (0x12, 0x0F, 0x18, 0x80)

SIZE = 512
SUPERSAMPLE = 4


def cubic(p0, p1, p2, p3, steps=24):
    """Punti di una curva di Bézier cubica (per la bandiera mossa)."""
    pts = []
    for i in range(steps + 1):
        t = i / steps
        mt = 1 - t
        x = mt**3 * p0[0] + 3 * mt**2 * t * p1[0] + 3 * mt * t**2 * p2[0] + t**3 * p3[0]
        y = mt**3 * p0[1] + 3 * mt**2 * t * p1[1] + 3 * mt * t**2 * p2[1] + t**3 * p3[1]
        pts.append((x, y))
    return pts


def render(size: int, crop_min: float, crop_max: float) -> Image.Image:
    big = size * SUPERSAMPLE
    scale = big / (crop_max - crop_min)

    def p(v: float) -> float:
        return (v - crop_min) * scale

    img = Image.new("RGBA", (big, big), ASPHALT + (255,))

    # isolati su un livello a parte, poi ruotati di 45 gradi attorno al centro del canvas
    blocks = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    bd = ImageDraw.Draw(blocks)
    colors = [DARK_A, DARK_B, DARK_A, DARK_B, None, DARK_B, DARK_A, DARK_B, DARK_A]
    for k, color in enumerate(colors):
        x0 = 15 + (k % 3) * 28
        y0 = 15 + (k // 3) * 28
        if color is None:
            bd.rounded_rectangle([p(x0 - 2), p(y0 - 2), p(x0 + 24), p(y0 + 24)], radius=4 * scale, fill=CENTER_RING)
            color = CENTER
        bd.rounded_rectangle([p(x0), p(y0), p(x0 + 22), p(y0 + 22)], radius=3 * scale, fill=color)
    blocks = blocks.rotate(-45, resample=Image.BICUBIC, center=(p(54), p(54)))
    img = Image.alpha_composite(img, blocks)

    # ombra della bandiera (semitrasparente)
    overlay = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(overlay).ellipse([p(45), p(68 - 2.6), p(63), p(68 + 2.6)], fill=SHADOW)
    img = Image.alpha_composite(img, overlay)
    d = ImageDraw.Draw(img)

    # asta, bandiera con contorno scuro, pomello
    d.rectangle([p(50.5), p(25), p(53.9), p(68)], fill=POLE)
    top = cubic((53.9, 27.5), (61, 23.5), (67, 32), (79, 27.5))
    bottom = cubic((79, 47.5), (67, 52), (61, 43.5), (53.9, 47.5))
    cloth = [(p(x), p(y)) for x, y in top + bottom]
    d.polygon(cloth, fill=CLOTH)
    # contorno come tratto continuo con giunzioni arrotondate (niente bordi sfilacciati)
    d.line(cloth + [cloth[0]], fill=OUTLINE, width=max(1, int(1.8 * scale)), joint="curve")
    d.ellipse([p(52.2 - 3), p(24.6 - 3), p(52.2 + 3), p(24.6 + 3)], fill=KNOB, outline=OUTLINE, width=max(1, int(1.0 * scale)))

    return img.convert("RGB").resize((size, size), Image.LANCZOS)


def preview(icon: Image.Image, path: Path) -> None:
    """Anteprima con maschera circolare a varie dimensioni (come un launcher)."""
    sizes = [192, 96, 48]
    sheet = Image.new("RGB", (sum(sizes) + 40 * len(sizes), max(sizes) + 40), (0xEE, 0xEE, 0xEE))
    x = 20
    for s in sizes:
        im = icon.resize((s, s), Image.LANCZOS)
        mask = Image.new("L", (s * 4, s * 4), 0)
        ImageDraw.Draw(mask).ellipse([0, 0, s * 4 - 1, s * 4 - 1], fill=255)
        mask = mask.resize((s, s), Image.LANCZOS)
        sheet.paste(im, (x, 20), mask)
        x += s + 40
    sheet.save(path)


def main() -> None:
    args = sys.argv[1:]
    out = Path(args[0]) if args and not args[0].startswith("--") else Path("app/src/main/ic_launcher-playstore.png")
    # Per Play il disegno può occupare più spazio: inquadriamo la zona 12..96 del canvas da 108.
    icon = render(SIZE, 12.0, 96.0)
    icon.save(out, format="PNG")
    print(f"Icona Play: {out} ({icon.size[0]}x{icon.size[1]}, {out.stat().st_size} byte)")
    if "--preview" in args:
        prev = Path(args[args.index("--preview") + 1])
        # l'anteprima del launcher usa la zona visibile dell'icona adattiva (72 dp centrali)
        preview(render(SIZE, 18.0, 90.0), prev)
        print(f"Anteprima: {prev}")


if __name__ == "__main__":
    main()
