"""Batch-render the character models and build a contact sheet."""

from __future__ import annotations

import glob
import os
import sys
import time

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from pmx import load_pmx  # noqa: E402
from pmx_render import Renderer  # noqa: E402

OUT = "/tmp/opencode/mmd_renders"

CHARACTERS = [
    ("耀嘉音A", "/home/kali/Monika/mmd_models/1737477261288 (1)/耀嘉音.pmx"),
    ("耀嘉音B", "/home/kali/Monika/mmd_models/1737513796662/耀嘉音.pmx"),
    ("薇薇安", "/home/kali/Monika/mmd_models/1745385427487/薇薇安.pmx"),
    ("艾莲", "/home/kali/Monika/mmd_models/9y5Huh14gN/艾莲.pmx"),
    ("简", "/home/kali/Monika/mmd_models/RoL6mVzkCH/简.pmx"),
    ("凯撒", "/home/kali/Monika/mmd_models/ZSHCchUKIw/凯撒.pmx"),
    ("柏妮思", "/home/kali/Monika/mmd_models/xPIr9pYwoU/柏妮思.pmx"),
    ("里希", "/home/kali/Monika/mmd_models/无限大_里希（修复）_by_特级面包人_dde3919131b5e14bb9cf4ea794229cc7/8.pmx"),
    ("星临者", "/home/kali/Monika/mmd_models/星临者女仆装皮肤v1_2_by_晓光忆时_765375b6936f55fca8c55ba6fd281a3b/星临者女仆装v1.2.pmx"),
    ("托特白", "/home/kali/Monika/mmd_models/深空之眼—苍鹭·托特「扉页之吻」_by_神帝宇_62dd666ffc4af98db5a8a6bbc6186209/深空之眼—苍鹭·托特「扉页之吻」/苍鹭·托特「扉页之吻」白衣1.0.pmx"),
    ("托特黑", "/home/kali/Monika/mmd_models/深空之眼—苍鹭·托特「扉页之吻」_by_神帝宇_62dd666ffc4af98db5a8a6bbc6186209/深空之眼—苍鹭·托特「扉页之吻」/苍鹭·托特「扉页之吻」黑衣1.0.pmx"),
]


def render_full(model, width=360, height=540, yaw=0.0, pitch=0.0, out=None, **kw):
    pos = model.positions
    lo, hi = pos.min(axis=0), pos.max(axis=0)
    center = (lo + hi) * 0.5
    radius = float(np.linalg.norm(hi - lo)) * 0.5
    r = Renderer(model, width=width, height=height)
    img = r.render(pos, yaw=yaw, pitch=pitch,
                   target=center, distance=radius / np.tan(np.radians(24) * 0.5),
                   fov=24, **kw)
    if out:
        os.makedirs(os.path.dirname(out), exist_ok=True)
        img.save(out)
    return img


def main():
    os.makedirs(OUT, exist_ok=True)
    only = sys.argv[1] if len(sys.argv) > 1 else None
    thumbs = []
    for label, path in CHARACTERS:
        if only and only not in label:
            continue
        if not os.path.isfile(path):
            print(f"{label}: missing {path}")
            continue
        try:
            t0 = time.time()
            model = load_pmx(path)
            out = os.path.join(OUT, f"char_{label}.png")
            img = render_full(model, out=out)
            print(f"{label}: rendered ({time.time()-t0:.1f}s)")
            bg = Image.new("RGBA", img.size, (12, 16, 28, 255))
            bg.alpha_composite(img)
            thumbs.append((label, bg.convert("RGB")))
        except Exception as exc:
            import traceback
            print(f"{label}: FAIL {type(exc).__name__}: {exc}")
            traceback.print_exc()

    if thumbs:
        cols = min(6, len(thumbs))
        rows = (len(thumbs) + cols - 1) // cols
        tw, th = 260, 390
        sheet = Image.new("RGB", (cols * tw, rows * th), (8, 10, 20))
        for i, (label, im) in enumerate(thumbs):
            t = im.copy()
            t.thumbnail((tw - 10, th - 30))
            x = (i % cols) * tw + 5
            y = (i // cols) * th + 25
            sheet.paste(t, (x, y))
        sheet.save(os.path.join(OUT, "contact_sheet.png"))
        print("sheet:", os.path.join(OUT, "contact_sheet.png"))


if __name__ == "__main__":
    main()
