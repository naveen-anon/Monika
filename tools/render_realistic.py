"""Render Monika into realistic (non-cel) PNG assets.

Changes vs the anime pipeline:
  * No toon banding (band_soft = 0) -> smooth gradients
  * Low rim light -> natural edge, not an anime glow
  * Higher ambient / fill -> soft, realistic lighting
  * Subtle specular highlight
"""
from __future__ import annotations

import argparse
import math
import os
import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from pmx import load_pmx
from pmx_pose import (  # noqa: E402
    HAPPY_POSE,
    IDLE_POSE,
    LISTENING_POSE,
    SURPRISED_POSE,
    TALKING_POSE,
    apply_pose,
)
from pmx_render import Renderer  # noqa: E402

REPO_ROOT = Path(__file__).resolve().parent.parent
MODEL = os.environ.get(
    "MONIKA_MODEL",
    str(REPO_ROOT / "mmd_models" / "1745385427487" / "薇薇安.pmx"),
)
RES = str(REPO_ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi")
PREVIEW = "/tmp/opencode/mmd_renders"

# No gem/hidden materials.
HIDDEN_MATERIALS = set()

# Realistic lighting: smooth shading, low rim, soft key light.
REALISTIC_KWARGS = dict(
    ambient=0.72,
    key_dir=(-0.35, 0.55, 0.76),
    rim=0.18,
    spec_power=90.0,
    spec_strength=0.22,
    band1=0.0,
    band2=0.0,
    band_soft=0.0,
    transparent_bg=True,
)


# Render at SUPERSAMPLE x the target size, then downsample. This removes the
# jagged hair/skirt edges that a single-pass rasteriser leaves behind.
SUPERSAMPLE = max(1, int(os.environ.get("MONIKA_SUPERSAMPLE", "2")))


def render_frame(model, width: int, height: int, pose, morphs: dict):
    positions, normals = apply_pose(model, pose, morphs)
    lo = model.positions.min(axis=0)
    hi = model.positions.max(axis=0)
    center = (lo + hi) * 0.5
    radius = float(np.linalg.norm(hi - lo)) * 0.5
    distance = radius / math.tan(math.radians(24) * 0.5)

    big_w = width * SUPERSAMPLE
    big_h = height * SUPERSAMPLE
    renderer = Renderer(
        model,
        width=big_w,
        height=big_h,
        hidden_material_names=HIDDEN_MATERIALS,
    )
    image = renderer.render(
        positions,
        normals=normals,
        yaw=180.0,
        pitch=0.0,
        target=center,
        distance=distance,
        fov=24.0,
        **REALISTIC_KWARGS,
    )
    if SUPERSAMPLE == 1:
        return image
    # Downsample in premultiplied space so transparent pixels cannot bleed
    # dark colour into the silhouette edge.
    return image.convert("RGBa").resize((width, height), Image.LANCZOS).convert("RGBA")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--preview", action="store_true",
                        help="also write a contact sheet to /tmp/opencode/mmd_renders")
    parser.add_argument("--width", type=int, default=900)
    parser.add_argument("--height", type=int, default=1350)
    args = parser.parse_args()

    model = load_pmx(MODEL)
    os.makedirs(RES, exist_ok=True)
    os.makedirs(PREVIEW, exist_ok=True)

    frames = [
        ("monika_neutral", "monika_neutral.png", IDLE_POSE, {}),
        ("monika_blink", "monika_blink.png", IDLE_POSE, {"まばたき": 1.0}),
        ("monika_smile", "monika_smile.png", IDLE_POSE, {"笑い": 1.0}),
        ("monika_wink", "monika_wink.png", HAPPY_POSE, {"ウィンク": 1.0}),
        ("monika_talk", "monika_talk.png", TALKING_POSE, {"ワ": 0.55}),
        ("monika_happy", "monika_happy.png", HAPPY_POSE,
         {"にやり": 1.0, "ウィンク右": 0.6}),
        ("monika_surprise", "monika_surprise.png", SURPRISED_POSE,
         {"びっくり": 1.0, "あ": 0.35}),
        ("monika_listen", "monika_listen.png", LISTENING_POSE, {}),
    ]

    for label, filename, pose, morphs in frames:
        image = render_frame(model, args.width, args.height, pose, morphs)
        output = os.path.join(RES, filename)
        image.save(output, optimize=True)
        print(f"{label:16s} -> {output} ({os.path.getsize(output) // 1024} KB)")

    if args.preview:
        from PIL import Image, ImageDraw

        thumbs = []
        for _, filename, *_ in frames:
            image = Image.open(os.path.join(RES, filename)).convert("RGBA")
            background = Image.new("RGBA", image.size, (10, 14, 26, 255))
            background.alpha_composite(image)
            thumbs.append(background.convert("RGB"))

        thumb_width = 220
        thumb_height = 330
        sheet = Image.new("RGB", (len(thumbs) * thumb_width, thumb_height + 34), (6, 8, 16))
        draw = ImageDraw.Draw(sheet)
        for index, (label, filename, *_) in enumerate(frames):
            thumb = thumbs[index].copy()
            thumb.thumbnail((thumb_width - 8, thumb_height - 8))
            x = index * thumb_width + 4
            sheet.paste(thumb, (x, 30))
            draw.text((x + 6, 7), label, fill=(200, 220, 255))
        sheet_path = os.path.join(PREVIEW, "monika_realistic_sheet.png")
        sheet.save(sheet_path)
        print("sheet:", sheet_path)


if __name__ == "__main__":
    main()
