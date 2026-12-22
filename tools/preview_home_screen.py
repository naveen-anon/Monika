"""Composite a mock-up of the Monika home screen so the new hero can be
previewed without installing the APK.

Usage: python3 tools/preview_home_screen.py
"""

from __future__ import annotations

import os

from PIL import Image, ImageDraw, ImageFilter

RES = "/home/kali/Monika/app/src/main/res/drawable-nodpi"
OUT = "/tmp/opencode/mmd_renders/home_preview.png"

W, H = 1080, 1500
BG_TOP = (0x07, 0x0B, 0x14)
BG_BOTTOM = (0x0A, 0x10, 0x20)
CYAN = (0x00, 0xD4, 0xFF)
PURPLE = (0x8B, 0x5C, 0xFF)
TEXT_MAIN = (0xE8, 0xF4, 0xFF)
TEXT_DIM = (0x8B, 0xA3, 0xC7)


def vertical_gradient(w: int, h: int, top, bottom) -> Image.Image:
    grad = Image.new("RGB", (1, h))
    px = grad.load()
    for y in range(h):
        t = y / max(h - 1, 1)
        px[0, y] = tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3))
    return grad.resize((w, h))


def glow(size: int, strength: float = 1.0) -> Image.Image:
    """Radial purple/cyan aura, mirroring the Compose radial gradient."""
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = layer.load()
    c = size / 2.0
    for y in range(size):
        for x in range(size):
            d = ((x - c) ** 2 + (y - c) ** 2) ** 0.5 / c
            if d > 1.0:
                continue
            inner = max(0.0, 1.0 - d / 0.55)
            outer = max(0.0, 1.0 - d)
            a = int((0.38 * inner + 0.16 * outer) * 255 * strength)
            r = int(PURPLE[0] * inner + CYAN[0] * outer)
            g = int(PURPLE[1] * inner + CYAN[1] * outer)
            b = int(PURPLE[2] * inner + CYAN[2] * outer)
            px[x, y] = (r, g, b, a)
    return layer.filter(ImageFilter.GaussianBlur(size / 60))


def rounded(base: Image.Image, box, radius, fill, outline=None, width=1):
    d = ImageDraw.Draw(base)
    d.rounded_rectangle(box, radius=radius, fill=fill,
                        outline=outline, width=width)


def main() -> None:
    screen = vertical_gradient(W, H, BG_TOP, BG_BOTTOM).convert("RGBA")

    # greeting card
    rounded(screen, (32, 48, W - 32, 210), 40, (0x12, 0x1A, 0x2E, 0xE6),
            (CYAN[0], CYAN[1], CYAN[2], 56), 2)
    d = ImageDraw.Draw(screen)
    d.text((72, 78), "Hello, there", fill=TEXT_MAIN)
    d.text((72, 130), "What would you like to accomplish today?", fill=TEXT_DIM)

    # "AI ASSISTANT" badge
    badge_w, badge_h = 300, 62
    bx = (W - badge_w) // 2
    rounded(screen, (bx, 268, bx + badge_w, 268 + badge_h), 30,
            (CYAN[0], CYAN[1], CYAN[2], 30))
    d.text((bx + 88, 288), "AI ASSISTANT", fill=CYAN)

    # avatar + aura
    avatar_size = 660
    ax = (W - avatar_size) // 2
    ay = 360
    aura = glow(avatar_size)
    screen.alpha_composite(aura, (ax, ay))
    avatar = Image.open(os.path.join(RES, "monika_neutral.png")).convert("RGBA")
    avatar = avatar.resize((avatar_size, avatar_size), Image.LANCZOS)
    screen.alpha_composite(avatar, (ax, ay))

    # status card
    rounded(screen, (32, 1060, W - 32, 1190), 40, (0x12, 0x1A, 0x2E, 0xE6),
            (CYAN[0], CYAN[1], CYAN[2], 56), 2)
    d.text((72, 1110), "Good evening, there. Say Hey Moni or Monika,", fill=TEXT_MAIN)

    # mic orb
    orb = 180
    ox = (W - orb) // 2
    oy = 1240
    glow_layer = Image.new("RGBA", (orb, orb), (0, 0, 0, 0))
    gp = glow_layer.load()
    c = orb / 2
    for y in range(orb):
        for x in range(orb):
            dist = ((x - c) ** 2 + (y - c) ** 2) ** 0.5 / c
            if dist <= 1:
                a = int(255 * (1 - dist) ** 2)
                gp[x, y] = (CYAN[0], CYAN[1], CYAN[2], a)
    screen.alpha_composite(glow_layer, (ox, oy))
    d.ellipse((ox, oy, ox + orb, oy + orb), outline=CYAN, width=4)

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    screen.convert("RGB").save(OUT)
    print("wrote", OUT)


if __name__ == "__main__":
    main()
