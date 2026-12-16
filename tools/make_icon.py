#!/usr/bin/env python3
"""Icone do Escudo Flanto: escudo com F em gradiente ciano e magenta
sobre fundo azul marinho bem escuro, identidade do Flanto."""
import math
import os

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res")
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
CYAN = (0, 229, 255)
MAGENTA = (255, 0, 200)
NAVY = (7, 3, 31)
NAVY2 = (26, 6, 58)
S = 1024  # canvas de trabalho, reduzido depois


def gradient(size, c1, c2, diagonal=True):
    w, h = size
    img = Image.new("RGB", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            t = (0.3 * x + 0.7 * y) / max(1, w) if diagonal else y / max(1, h)
            t = min(1.0, max(0.0, (t - 0.12) / 0.76))
            px[x, y] = tuple(int(c1[i] + (c2[i] - c1[i]) * t) for i in range(3))
    return img


def shield_points(cx, cy, w, h):
    """Contorno de escudo classico com curvas suaves."""
    pts = []
    top = cy - h / 2
    # topo esquerdo -> centro topo levemente arqueado -> topo direito
    for i in range(41):
        t = i / 40
        x = cx - w / 2 + w * t
        y = top + (h * 0.06) * math.sin(math.pi * t) * -1 + h * 0.03
        pts.append((x, y))
    # lado direito descendo e curvando para a ponta inferior
    for i in range(1, 61):
        t = i / 60
        x = cx + (w / 2) * math.cos(t * math.pi / 2) ** 0.65
        y = top + h * 0.03 + (h * 0.97) * (t ** 1.25)
        pts.append((x, y))
    # lado esquerdo subindo
    for i in range(59, 0, -1):
        t = i / 60
        x = cx - (w / 2) * math.cos(t * math.pi / 2) ** 0.65
        y = top + h * 0.03 + (h * 0.97) * (t ** 1.25)
        pts.append((x, y))
    return pts


def draw_shield(base, cx, cy, w, h):
    grad = gradient((S, S), CYAN, MAGENTA)
    # brilho atras do escudo
    glow = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.polygon(shield_points(cx, cy, w * 1.06, h * 1.05), fill=(150, 0, 255, 110))
    base.alpha_composite(glow.filter(ImageFilter.GaussianBlur(28)))
    # corpo do escudo em gradiente (contorno grosso) com miolo escuro
    outer = Image.new("L", (S, S), 0)
    ImageDraw.Draw(outer).polygon(shield_points(cx, cy, w, h), fill=255)
    base.paste(grad, (0, 0), outer)
    inner = Image.new("L", (S, S), 0)
    ImageDraw.Draw(inner).polygon(
        shield_points(cx, cy + h * 0.012, w * 0.86, h * 0.885), fill=255)
    dark = gradient((S, S), (18, 7, 48), (6, 2, 24))
    base.paste(dark, (0, 0), inner)
    # F em gradiente no centro
    font = ImageFont.truetype(FONT, int(h * 0.52))
    mask = Image.new("L", (S, S), 0)
    md = ImageDraw.Draw(mask)
    bbox = md.textbbox((0, 0), "F", font=font)
    tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
    md.text((cx - tw / 2 - bbox[0], cy - th / 2 - bbox[1] - h * 0.03),
            "F", font=font, fill=255)
    base.paste(grad, (0, 0), mask)
    return base


def full_icon():
    img = gradient((S, S), NAVY2, NAVY).convert("RGBA")
    return draw_shield(img, S / 2, S / 2, S * 0.62, S * 0.72)


def foreground():
    # Zona segura do icone adaptativo: conteudo no centro, sem fundo.
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    return draw_shield(img, S / 2, S / 2, S * 0.50, S * 0.58)


def save(img, rel, size):
    path = os.path.join(ROOT, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.resize((size, size), Image.LANCZOS).save(path)
    print(rel, size)


if __name__ == "__main__":
    full = full_icon()
    fg = foreground()
    save(fg, "drawable-nodpi/ic_launcher_foreground.png", 432)
    save(full, "drawable-nodpi/logo.png", 512)
    for folder, size in [("mipmap-mdpi", 48), ("mipmap-hdpi", 72),
                         ("mipmap-xhdpi", 96), ("mipmap-xxhdpi", 144),
                         ("mipmap-xxxhdpi", 192)]:
        save(full, folder + "/ic_launcher.png", size)
        save(full, folder + "/ic_launcher_round.png", size)
    full.resize((512, 512), Image.LANCZOS).save(
        os.path.join(os.path.dirname(__file__), "..", "logo-preview.png"))
    print("ok")
