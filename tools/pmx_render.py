"""Software renderer for PMX models -> anime-styled PNG portraits.

Pure numpy rasterizer with:
  * perspective projection + z-buffer
  * cel (2-tone) shading for an anime look
  * rim light + specular highlight
  * bilinear texture sampling, diffuse material colour
  * transparent material support (alpha blend, depth-write off)
"""

from __future__ import annotations

import math
import os
import struct

import numpy as np
from PIL import Image

from pmx import PmxModel, apply_morphs

TAU = math.pi * 2


# --------------------------------------------------------------------------- #
# texture cache
# --------------------------------------------------------------------------- #
def _load_tga(path: str):
    """Minimal TGA reader (uncompressed / RLE, 24 or 32 bpp)."""
    with open(path, "rb") as fh:
        data = fh.read()
    if len(data) < 18:
        return None
    id_len = data[0]
    cmap_type = data[1]
    img_type = data[2]
    width = struct.unpack_from("<H", data, 12)[0]
    height = struct.unpack_from("<H", data, 14)[0]
    bpp = data[16]
    desc = data[17]
    if img_type not in (2, 10) or bpp not in (24, 32) or cmap_type != 0:
        return None
    offset = 18 + id_len
    bytes_per_pixel = bpp // 8
    pixels = bytearray(width * height * 4)
    if img_type == 2:
        raw = data[offset:offset + width * height * bytes_per_pixel]
        if len(raw) < width * height * bytes_per_pixel:
            return None
        src = raw
        count = width * height
    else:
        src = bytearray()
        pos = offset
        while pos < len(data) and len(src) < width * height * bytes_per_pixel:
            hdr = data[pos]
            pos += 1
            n = (hdr & 0x7F) + 1
            if hdr & 0x80:
                chunk = data[pos:pos + bytes_per_pixel]
                pos += bytes_per_pixel
                src.extend(chunk * n)
            else:
                chunk = data[pos:pos + bytes_per_pixel * n]
                pos += bytes_per_pixel * n
                src.extend(chunk)
        count = min(width * height, len(src) // bytes_per_pixel)
    out = np.zeros((height, width, 4), np.float32)
    for y in range(height):
        row = y if not (desc & 0x20) else height - 1 - y
        base = y * width * bytes_per_pixel
        for x in range(width):
            o = base + x * bytes_per_pixel
            if o + bytes_per_pixel > len(src):
                break
            b, g, r = src[o], src[o + 1], src[o + 2]
            a = src[o + 3] if bytes_per_pixel == 4 else 255
            out[row, x] = (r / 255.0, g / 255.0, b / 255.0, a / 255.0)
    return out


class TextureCache:
    def __init__(self, base_dir: str):
        self.base_dir = base_dir
        self.cache: dict = {}

    def load(self, rel_path: str):
        if rel_path in self.cache:
            return self.cache[rel_path]
        path = rel_path
        if not os.path.isabs(path):
            path = os.path.join(self.base_dir, rel_path)
        path = path.replace("\\", "/")
        arr = None
        if os.path.isfile(path):
            try:
                im = Image.open(path).convert("RGBA")
                arr = np.asarray(im, dtype=np.float32) / 255.0
            except Exception:
                arr = None
            if arr is None and path.lower().endswith(".tga"):
                try:
                    arr = _load_tga(path)
                except Exception:
                    arr = None
        if arr is None:
            arr = np.ones((4, 4, 4), np.float32)
        self.cache[rel_path] = arr
        return arr


def _sample_bilinear(tex: np.ndarray, u: np.ndarray, v: np.ndarray) -> np.ndarray:
    """tex: (h,w,4) float32, u/v: (n,) float32 in [0,1]."""
    h, w = tex.shape[:2]
    x = np.clip(u, 0.0, 1.0) * w - 0.5
    y = np.clip(1.0 - v, 0.0, 1.0) * h - 0.5
    x0 = np.floor(x).astype(np.int32)
    y0 = np.floor(y).astype(np.int32)
    x1 = x0 + 1
    y1 = y0 + 1
    fx = (x - x0)[..., None]
    fy = (y - y0)[..., None]
    x0c = np.clip(x0, 0, w - 1)
    x1c = np.clip(x1, 0, w - 1)
    y0c = np.clip(y0, 0, h - 1)
    y1c = np.clip(y1, 0, h - 1)
    c00 = tex[y0c, x0c]
    c10 = tex[y0c, x1c]
    c01 = tex[y1c, x0c]
    c11 = tex[y1c, x1c]
    top = c00 * (1 - fx) + c10 * fx
    bot = c01 * (1 - fx) + c11 * fx
    return top * (1 - fy) + bot * fy


# --------------------------------------------------------------------------- #
# renderer
# --------------------------------------------------------------------------- #
class Renderer:
    def __init__(self, model: PmxModel, width: int = 900, height: int = 1200,
                 bg: tuple = (0.0, 0.0, 0.0, 0.0),
                 hidden_material_names: set[str] | None = None):
        self.model = model
        self.width = width
        self.height = height
        self.bg = np.array(bg, np.float32)
        self.hidden_material_names = hidden_material_names or set()
        self.tex = TextureCache(os.path.dirname(os.path.abspath(model.path)))
        self._mats = self._build_materials()

    # -------------------------------------------------- material preparation
    def _build_materials(self):
        mats = []
        for m in self.model.materials:
            tex = None
            if m.texture_index >= 0 and m.texture_index < len(self.model.texture_paths):
                tex = self.tex.load(self.model.texture_paths[m.texture_index])
            sphere = None
            if m.sphere_texture_index >= 0 and m.sphere_texture_index < len(self.model.texture_paths):
                sphere = self.tex.load(self.model.texture_paths[m.sphere_texture_index])
            mats.append(dict(
                name=m.name,
                diffuse=m.diffuse.astype(np.float32),
                specular=m.specular.astype(np.float32),
                spec_int=m.specular_intensity,
                ambient=m.ambient.astype(np.float32),
                no_cull=bool(m.flags & 0x01),
                texture=tex,
                sphere=sphere,
                sphere_mode=m.sphere_mode,
                alpha=float(m.diffuse[3]),
            ))
        return mats

    # -------------------------------------------------- transforms
    @staticmethod
    def _rotation(yaw_deg: float, pitch_deg: float, roll_deg: float = 0.0) -> np.ndarray:
        yaw = math.radians(yaw_deg)
        pitch = math.radians(pitch_deg)
        roll = math.radians(roll_deg)
        ry = np.array([[math.cos(yaw), 0, math.sin(yaw)],
                       [0, 1, 0],
                       [-math.sin(yaw), 0, math.cos(yaw)]], np.float32)
        rx = np.array([[1, 0, 0],
                       [0, math.cos(pitch), -math.sin(pitch)],
                       [0, math.sin(pitch), math.cos(pitch)]], np.float32)
        rz = np.array([[math.cos(roll), -math.sin(roll), 0],
                       [math.sin(roll), math.cos(roll), 0],
                       [0, 0, 1]], np.float32)
        return rz @ rx @ ry

    # -------------------------------------------------- main render
    def render(self, positions: np.ndarray, yaw: float = 0.0, pitch: float = 0.0,
               roll: float = 0.0, target: np.ndarray | None = None,
               distance: float | None = None, fov: float = 26.0,
               scale: float = 1.0, ambient: float = 0.46,
               key_dir: tuple = (-0.45, 0.62, 0.65), rim: float = 0.55,
               spec_power: float = 42.0, spec_strength: float = 0.55,
               band1: float = 0.58, band2: float = 0.16, band_soft: float = 0.12,
               transparent_bg: bool = True,
               normals: np.ndarray | None = None) -> Image.Image:
        model = self.model
        W, H = self.width, self.height

        pos = positions.astype(np.float32).copy()
        nrm = (model.normals if normals is None else normals).astype(np.float32).copy()

        rot = self._rotation(yaw, pitch, roll)
        pos = pos @ rot.T
        nrm = nrm @ rot.T

        if target is None:
            target = pos.mean(axis=0)
        target = np.asarray(target, np.float32)

        if distance is None:
            radius = float(np.linalg.norm(pos - target, axis=1).max()) * 0.25
            distance = radius / math.tan(math.radians(fov) * 0.5)
        distance = max(distance, 1e-3)

        # camera at +z looking towards -z
        cam = target + np.array([0.0, 0.0, distance], np.float32)
        rel = pos - cam
        f = (H * 0.5) / math.tan(math.radians(fov) * 0.5)
        zs = -rel[:, 2]
        zs = np.where(zs < 1e-4, 1e-4, zs)
        xs = (rel[:, 0] / zs) * f + W * 0.5
        ys = -(rel[:, 1] / zs) * f + H * 0.5
        sx = xs * scale + W * 0.5 * (1 - scale)
        sy = ys * scale + H * 0.5 * (1 - scale)
        invz = 1.0 / zs

        screen = np.stack([sx, sy], axis=1)
        depth = zs

        color = np.zeros((H, W, 4), np.float32)
        color[:, :, :3] = self.bg[:3]
        color[:, :, 3] = self.bg[3] if not transparent_bg else 0.0
        zbuf = np.full((H, W), np.inf, np.float32)

        key = np.array(key_dir, np.float32)
        key /= np.linalg.norm(key)
        fill = np.array([0.55, 0.25, -0.75], np.float32)
        fill /= np.linalg.norm(fill)
        view = np.array([0.0, 0.0, 1.0], np.float32)

        # sort opaque first, transparent back-to-front
        ranges = model.face_ranges()
        jobs = []
        for start, count, mi in ranges:
            if count <= 0:
                continue
            mat = self._mats[mi]
            if mat["name"] in self.hidden_material_names:
                continue
            transparent = mat["alpha"] < 0.999 or (
                mat["texture"] is not None and mat["texture"].shape[2] == 4
                and float(mat["texture"][..., 3].min()) < 0.999)
            jobs.append((start, count, mi, transparent))
        opaque_jobs = [j for j in jobs if not j[3]]
        trans_jobs = [j for j in jobs if j[3]]
        trans_jobs.sort(key=lambda j: -float(np.mean(depth[model.faces[j[0]:j[0] + j[1]]].ravel())))

        for start, count, mi, _ in opaque_jobs:
            self._draw(model, material=self._mats[mi], tri_idx=model.faces[start:start + count],
                       screen=screen, depth=depth, invz=invz, nrm=nrm,
                       color=color, zbuf=zbuf, key=key, fill=fill, view=view,
                       ambient=ambient, rim=rim, spec_power=spec_power,
                       spec_strength=spec_strength, band1=band1, band2=band2,
                       band_soft=band_soft,
                       write_depth=True)
        for start, count, mi, _ in trans_jobs:
            self._draw(model, material=self._mats[mi], tri_idx=model.faces[start:start + count],
                       screen=screen, depth=depth, invz=invz, nrm=nrm,
                       color=color, zbuf=zbuf, key=key, fill=fill, view=view,
                       ambient=ambient, rim=rim, spec_power=spec_power,
                       spec_strength=spec_strength, band1=band1, band2=band2,
                       band_soft=band_soft,
                       write_depth=False)

        out = np.clip(color * 255.0, 0, 255).astype(np.uint8)
        return Image.fromarray(out, "RGBA")

    # -------------------------------------------------- triangle rasterizer
    def _draw(self, model, material, tri_idx, screen, depth, invz, nrm,
              color, zbuf, key, fill, view, ambient, rim, spec_power,
              spec_strength, band1, band2, band_soft, write_depth: bool):
        W, H = self.width, self.height
        if len(tri_idx) == 0:
            return
        p0 = screen[tri_idx[:, 0]]
        p1 = screen[tri_idx[:, 1]]
        p2 = screen[tri_idx[:, 2]]
        area = (p1[:, 0] - p0[:, 0]) * (p2[:, 1] - p0[:, 1]) - \
               (p2[:, 0] - p0[:, 0]) * (p1[:, 1] - p0[:, 1])
        keep = np.abs(area) > 1e-9
        if not material["no_cull"]:
            keep &= area < 0  # screen y is flipped -> front faces have negative area
        if not keep.any():
            return
        tri_idx = tri_idx[keep]
        p0 = p0[keep]
        p1 = p1[keep]
        p2 = p2[keep]
        area = area[keep]

        iz0 = invz[tri_idx[:, 0]]
        iz1 = invz[tri_idx[:, 1]]
        iz2 = invz[tri_idx[:, 2]]
        z0 = depth[tri_idx[:, 0]]
        z1 = depth[tri_idx[:, 1]]
        z2 = depth[tri_idx[:, 2]]

        uv0 = model.uvs[tri_idx[:, 0]]
        uv1 = model.uvs[tri_idx[:, 1]]
        uv2 = model.uvs[tri_idx[:, 2]]

        n0 = nrm[tri_idx[:, 0]]
        n1 = nrm[tri_idx[:, 1]]
        n2 = nrm[tri_idx[:, 2]]

        min_x = np.floor(np.minimum(np.minimum(p0[:, 0], p1[:, 0]), p2[:, 0])).astype(np.int32)
        max_x = np.ceil(np.maximum(np.maximum(p0[:, 0], p1[:, 0]), p2[:, 0])).astype(np.int32)
        min_y = np.floor(np.minimum(np.minimum(p0[:, 1], p1[:, 1]), p2[:, 1])).astype(np.int32)
        max_y = np.ceil(np.maximum(np.maximum(p0[:, 1], p1[:, 1]), p2[:, 1])).astype(np.int32)
        np.clip(min_x, 0, W - 1, out=min_x)
        np.clip(max_x, 0, W - 1, out=max_x)
        np.clip(min_y, 0, H - 1, out=min_y)
        np.clip(max_y, 0, H - 1, out=max_y)

        diff = material["diffuse"]
        tex = material["texture"]
        sphere = material["sphere"]
        sphere_mode = material["sphere_mode"]

        for i in range(len(tri_idx)):
            x0, x1 = min_x[i], max_x[i]
            y0, y1 = min_y[i], max_y[i]
            if x1 < x0 or y1 < y0:
                continue
            xs = np.arange(x0, x1 + 1, dtype=np.float32) + 0.5
            ys = np.arange(y0, y1 + 1, dtype=np.float32) + 0.5
            gx = xs[None, :]
            gy = ys[:, None]
            a0, b0 = p0[i]
            a1, b1 = p1[i]
            a2, b2 = p2[i]
            inv_area = 1.0 / area[i]
            # barycentric weights (l0 -> p0, l1 -> p1, l2 -> p2)
            w0 = ((a1 - gx) * (b2 - gy) + (gx - a2) * (b1 - gy)) * inv_area
            w1 = ((a2 - gx) * (b0 - gy) + (gx - a0) * (b2 - gy)) * inv_area
            w2 = 1.0 - w0 - w1
            inside = (w0 >= 0) & (w1 >= 0) & (w2 >= 0)
            if not inside.any():
                continue
            idx = np.nonzero(inside)
            bw0 = w0[idx]
            bw1 = w1[idx]
            bw2 = w2[idx]
            iz = bw0 * iz0[i] + bw1 * iz1[i] + bw2 * iz2[i]
            z = 1.0 / np.maximum(iz, 1e-9)
            px = idx[1] + x0
            py = idx[0] + y0
            zb = zbuf[py, px]
            visible = z < zb
            px = px[visible]
            py = py[visible]
            bw0 = bw0[visible]
            bw1 = bw1[visible]
            bw2 = bw2[visible]
            iz = iz[visible]
            z = z[visible]

            u = (bw0 * uv0[i, 0] * iz0[i] + bw1 * uv1[i, 0] * iz1[i] + bw2 * uv2[i, 0] * iz2[i]) / iz
            v = (bw0 * uv0[i, 1] * iz0[i] + bw1 * uv1[i, 1] * iz1[i] + bw2 * uv2[i, 1] * iz2[i]) / iz
            nx = bw0 * n0[i, 0] + bw1 * n1[i, 0] + bw2 * n2[i, 0]
            ny = bw0 * n0[i, 1] + bw1 * n1[i, 1] + bw2 * n2[i, 1]
            nz = bw0 * n0[i, 2] + bw1 * n1[i, 2] + bw2 * n2[i, 2]
            nl = np.sqrt(nx * nx + ny * ny + nz * nz) + 1e-8
            nx, ny, nz = nx / nl, ny / nl, nz / nl

            rgb = np.ones((len(px), 3), np.float32)
            if tex is not None:
                texel = _sample_bilinear(tex, u, v)
                rgb = rgb * texel[:, :3]
            alpha = np.full(len(px), diff[3], np.float32)
            if tex is not None:
                alpha = alpha * _sample_bilinear(tex, u, v)[:, 3]

            # cel shading (soft-edged bands keep the anime look without the
            # hard triangular facets of a fully quantised ramp)
            ndl = nx * key[0] + ny * key[1] + nz * key[2]
            ndl_f = nx * fill[0] + ny * fill[1] + nz * fill[2]
            if band_soft > 0.0:
                t = np.clip((ndl - band2) / max(band1 - band2, 1e-6), 0.0, 1.0)
                t = t * t * (3.0 - 2.0 * t)
                t = np.clip(
                    (t - (0.5 - band_soft)) / max(2.0 * band_soft, 1e-6), 0.0, 1.0)
                tone = (0.52 + (0.74 - 0.52) * t + (1.0 - 0.74) * t * t
                        ).astype(np.float32)
            else:
                tone = np.where(ndl > band1, 1.0,
                                np.where(ndl > band2, 0.74, 0.52)).astype(np.float32)
            fill_tone = np.clip(ndl_f, 0.0, 1.0) * 0.30
            shade = (ambient + tone * (1.0 - ambient) * 1.05 + fill_tone).astype(np.float32)

            # specular (anime highlight)
            hvec = key + view
            hvec = hvec / np.linalg.norm(hvec)
            ndh = np.clip(nx * hvec[0] + ny * hvec[1] + nz * hvec[2], 0.0, 1.0)
            spec = np.power(ndh, spec_power) * spec_strength
            spec = np.where(ndl > 0.0, spec, 0.0)

            # rim light
            ndv = np.clip(nx * view[0] + ny * view[1] + nz * view[2], 0.0, 1.0)
            rimf = np.power(1.0 - ndv, 3.0) * rim * np.clip(ndl + 0.35, 0.0, 1.0)

            out_rgb = rgb * diff[:3][None, :] * shade[:, None]
            out_rgb = out_rgb + spec[:, None] * material["specular"][None, :] * material["spec_int"]
            out_rgb = out_rgb + rimf[:, None] * np.array([0.55, 0.75, 1.0], np.float32)

            if sphere is not None and sphere_mode in (1, 2, 3):
                sph = _sample_bilinear(sphere, u, v)
                s = sph[:, :3].mean(axis=1)
                if sphere_mode == 1:
                    out_rgb = out_rgb * (1.0 - 0.5 * s)[:, None] + 0.5 * s[:, None] * out_rgb
                elif sphere_mode == 2:
                    out_rgb = out_rgb + s[:, None] * np.array([0.9, 0.95, 1.0], np.float32) * 0.35
                else:
                    out_rgb = out_rgb * (1.0 - 0.6 * s)[:, None]

            if write_depth:
                color[py, px, :3] = out_rgb
                color[py, px, 3] = np.maximum(color[py, px, 3], alpha)
                zbuf[py, px] = z
            else:
                a = np.clip(alpha, 0.0, 1.0)[:, None]
                color[py, px, :3] = out_rgb * a + color[py, px, :3] * (1 - a)
                color[py, px, 3] = np.clip(a[:, 0] + color[py, px, 3] * (1 - a[:, 0]), 0, 1)


def render_portrait(model, width: int = 512, height: int = 512, yaw: float = 0.0,
                    pitch: float = 0.0, out_path: str | None = None,
                    morphs: dict | None = None, zoom: float = 1.0,
                    fov: float = 26.0, bg=(0, 0, 0, 0), **kwargs):
    """Render a head-and-shoulders portrait framed on the head bone."""
    from pmx import load_pmx, head_position, apply_morphs
    positions = apply_morphs(model, morphs or {})
    pos = model.positions
    lo = pos.min(axis=0)
    hi = pos.max(axis=0)
    body_h = float(hi[1] - lo[1]) or 1.0
    head = head_position(model)
    # anime proportions: the head is roughly a seventh of the body height
    head_h = body_h / 7.0
    visible = head_h * 2.1 / max(zoom, 0.05)
    distance = (visible * 0.5) / math.tan(math.radians(fov) * 0.5)
    r = Renderer(model, width=width, height=height, bg=bg)
    img = r.render(positions, yaw=yaw, pitch=pitch, target=head,
                   distance=distance, fov=fov, **kwargs)
    if out_path:
        os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
        img.save(out_path)
    return img


def render_model(path: str, out_path: str, width: int = 900, height: int = 1200,
                 yaw: float = 0.0, pitch: float = 0.0, roll: float = 0.0,
                 fov: float = 26.0, morphs: dict | None = None,
                 head_zoom: bool = False, bg=(0, 0, 0, 0), **kwargs) -> Image.Image:
    from pmx import load_pmx, find_head_bone
    model = load_pmx(path)
    positions = apply_morphs(model, morphs or {})
    target = None
    distance = None
    if head_zoom:
        hi = find_head_bone(model)
        if hi is not None:
            hb = model.bones[hi]["position"]
            target = np.asarray(hb, np.float32)
    r = Renderer(model, width=width, height=height, bg=bg)
    img = r.render(positions, yaw=yaw, pitch=pitch, roll=roll, target=target,
                   distance=distance, fov=fov, **kwargs)
    if out_path:
        os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
        img.save(out_path)
    return img
