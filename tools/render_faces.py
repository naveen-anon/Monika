"""Render head portraits of every character and build a contact sheet."""

from __future__ import annotations

import os
import sys
import time

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from pmx import load_pmx  # noqa: E402
from pmx_render import render_portrait  # noqa: E402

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
    ("托特白", "/home/kali/Monika/mmd_models/深空之眼—苍鹭·托特「扉页之吻」_by_神帝宇_62dd666ffc4af98db5a8a6bbc6186209/深空之眼—苍鹭·托特「扉页之吻」/苍鹭·托特「扉页之吻」白衣1.0.pmx"),
    ("托特黑", "/home/kali/Monika/mmd_models/深空之眼—苍鹭·托特「扉页之吻」_by_神帝宇_62dd666ffc4af98db5a8a6bbc6186209/深空之眼—苍鹭·托特「扉页之吻」/苍鹭·托特「扉页之吻」黑衣1.0.pmx"),
]


def main():
    os.makedirs(OUT, exist_ok=True)
    only = sys.argv[1] if len(sys.argv) > 1 else None
    thumbs = []
    for label, path in CHARACTERS:
        if only and only not in label:
            continue
        model = load_pmx(path)
        t0 = time.time()
        img = render_portrait(model, width=320, height=320, yaw=180.0, pitch=0.0,
                              zoom=0.85,
                              out_path=os.path.join(OUT, f"face_{label}.png"))
        print(f"{label}: {time.time()-t0:.1f}s")
        bg = Image.new("RGBA", img.size, (12, 16, 28, 255))
        bg.alpha_composite(img)
        thumbs.append((label, bg.convert("RGB")))
    if thumbs:
        cols = min(5, len(thumbs))
        rows = (len(thumbs) + cols - 1) // cols
        tw, th = 250, 250
        sheet = Image.new("RGB", (cols * tw, rows * th), (8, 10, 20))
        for i, (label, im) in enumerate(thumbs):
            t = im.copy()
            t.thumbnail((tw - 10, th - 10))
            sheet.paste(t, ((i % cols) * tw + 5, (i // cols) * th + 5))
        sheet.save(os.path.join(OUT, "face_sheet.png"))
        print("sheet:", os.path.join(OUT, "face_sheet.png"))


if __name__ == "__main__":
    main()
