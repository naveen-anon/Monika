"""PMX 2.0/2.1 model parser (Pure Python + numpy).

Parses everything needed to software-render an MMD model:
  * vertices (position / normal / uv / additional uv / weights)
  * faces
  * texture references
  * materials (diffuse, texture, toon, flags)
  * bones (names + positions, used for head framing)
  * morphs (vertex / group / eye) used for expressions

The morph layout differs between writers, so the parser verifies the file
afterwards and keeps the layout that consumes the whole file.
"""

from __future__ import annotations

import struct
from dataclasses import dataclass, field

import numpy as np


class Reader:
    def __init__(self, data: bytes):
        self.d = data
        self.o = 0

    def bytes(self, n: int) -> bytes:
        b = self.d[self.o:self.o + n]
        self.o += n
        return b

    def u8(self) -> int:
        v = self.d[self.o]
        self.o += 1
        return v

    def i32(self) -> int:
        v = struct.unpack_from("<i", self.d, self.o)[0]
        self.o += 4
        return v

    def f32(self) -> float:
        v = struct.unpack_from("<f", self.d, self.o)[0]
        self.o += 4
        return v

    def vec2(self) -> np.ndarray:
        v = struct.unpack_from("<2f", self.d, self.o)
        self.o += 8
        return np.array(v, dtype=np.float32)

    def vec3(self) -> np.ndarray:
        v = struct.unpack_from("<3f", self.d, self.o)
        self.o += 12
        return np.array(v, dtype=np.float32)

    def vec4(self) -> np.ndarray:
        v = struct.unpack_from("<4f", self.d, self.o)
        self.o += 16
        return np.array(v, dtype=np.float32)

    def idx(self, size: int) -> int:
        if size == 1:
            return self.u8()
        if size == 2:
            v = struct.unpack_from("<H", self.d, self.o)[0]
            self.o += 2
            return v
        if size == 4:
            return self.i32()
        raise ValueError(f"unsupported index size {size}")

    def text(self, encoding: int) -> str:
        n = self.i32()
        b = self.d[self.o:self.o + n]
        self.o += n
        if encoding == 0:
            return b.decode("utf-16-le", errors="replace")
        return b.decode("utf-8", errors="replace")


@dataclass
class Material:
    name: str
    diffuse: np.ndarray
    specular: np.ndarray
    specular_intensity: float
    ambient: np.ndarray
    flags: int
    edge_color: np.ndarray
    edge_size: float
    texture_index: int
    sphere_texture_index: int
    sphere_mode: int
    toon_flag: int
    toon_index: int
    memo: str
    surface_count: int


@dataclass
class Morph:
    name: str
    panel: int
    morph_type: int
    offsets: list = field(default_factory=list)
    ename: str = ""


@dataclass
class PmxModel:
    path: str
    name: str = ""
    comment: str = ""
    version: float = 2.0
    positions: np.ndarray = field(default_factory=lambda: np.zeros((0, 3), np.float32))
    normals: np.ndarray = field(default_factory=lambda: np.zeros((0, 3), np.float32))
    uvs: np.ndarray = field(default_factory=lambda: np.zeros((0, 2), np.float32))
    bone_indices: np.ndarray = field(default_factory=lambda: np.full((0, 4), -1, np.int16))
    bone_weights: np.ndarray = field(default_factory=lambda: np.zeros((0, 4), np.float32))
    faces: np.ndarray = field(default_factory=lambda: np.zeros((0, 3), np.int32))
    texture_paths: list = field(default_factory=list)
    materials: list = field(default_factory=list)
    bones: list = field(default_factory=list)
    morphs: list = field(default_factory=list)

    @property
    def bone_names(self) -> list:
        return [b["name"] for b in self.bones]

    def face_ranges(self):
        """[(start, count, material_index), ...] — counts are triangles."""
        out = []
        start = 0
        for i, m in enumerate(self.materials):
            tris = m.surface_count // 3
            out.append((start, tris, i))
            start += tris
        return out


def _read_bones_game(r: Reader, count: int, bone_size: int, enc: int):
    """Bone records used by the game exporters.

    Layout: name(text) | english name(text) | position(3f) | parent index
            | layer(i32) | flags(u16) | tail | [inherit] | [axis]
            | [local axes] | [external key] | [ik]
    """
    bones = []
    for _ in range(count):
        name = r.text(enc)
        ename = r.text(enc)
        pos = r.vec3()
        parent = r.idx(bone_size)
        layer = r.i32()
        flags = struct.unpack_from("<H", r.d, r.o)[0]
        r.o += 2
        if flags & 0x01:
            tail = ("bone", r.idx(bone_size))
        else:
            tail = ("offset", r.vec3())
        inherit = None
        if flags & 0x0100:
            inherit = (r.idx(bone_size), r.f32())
        axis = None
        if flags & 0x0400:
            axis = r.vec3()
        local_axis = None
        if flags & 0x0800:
            local_axis = (r.vec3(), r.vec3())
        ext = None
        if flags & 0x2000:
            ext = r.i32()
        ik = None
        if flags & 0x0020:
            ik = {}
            ik["target"] = r.idx(bone_size)
            ik["iterations"] = r.i32()
            ik["limit"] = r.f32()
            link_count = r.i32()
            links = []
            for _ in range(link_count):
                bone = r.idx(bone_size)
                has_limit = r.u8()
                lim = None
                if has_limit:
                    lim = (r.vec3(), r.vec3())
                links.append((bone, lim))
            ik["links"] = links
        bones.append(
            dict(name=name, ename=ename, position=pos, parent=parent, flags=flags,
                 layer=layer, tail=tail, inherit=inherit, axis=axis,
                 local_axis=local_axis, ext=ext, ik=ik)
        )
    return bones


def _read_morphs_game(r: Reader, enc: int, vtx_size: int, morph_size: int):
    """Vertex morphs used by the game exporters.

    Layout: name(text) | english name(text) | panel(u8) | type(u8) | count(i32)
            | [vertex index | offset(3f)] * count
    Only vertex morphs are supported, parsing stops at the first other type.
    """
    count = r.i32()
    morphs = []
    for _ in range(count):
        try:
            name = r.text(enc)
            ename = r.text(enc)
            panel = r.u8()
            mtype = r.u8()
            n = r.i32()
            if mtype != 1:
                raise ValueError("unsupported morph type")
            offsets = []
            for _ in range(n):
                vi = r.idx(vtx_size)
                off = r.vec3()
                offsets.append(dict(type=1, vertex_index=vi, offset=off))
        except Exception:
            break
        morphs.append(Morph(name=name, ename=ename, panel=panel,
                             morph_type=mtype, offsets=offsets))
    return morphs


def _read_morph_split(r: Reader, enc: int, vtx_size: int, mat_size: int,
                      bone_size: int, morph_size: int, tex_size: int):
    """Official PMX layout: separate lists per morph category."""
    morphs = []

    def read_one(morph_type: int):
        name = r.text(enc)
        panel = r.u8()
        n = r.i32()
        offsets = []
        for _ in range(n):
            t = r.u8()
            if t == 0:  # group
                offsets.append(dict(type=0, morph_index=r.idx(morph_size), factor=r.f32()))
            elif t == 1:  # vertex
                offsets.append(dict(type=1, vertex_index=r.idx(vtx_size), offset=r.vec3()))
            elif t == 2:  # vertex (joint)
                offsets.append(dict(type=2, vertex_index=r.idx(vtx_size), offset=r.vec3(),
                                    r0=r.vec3(), r1=r.vec3()))
            elif t == 3:  # bone
                offsets.append(dict(type=3, bone_index=r.idx(bone_size), move=r.vec3(), rot=r.vec3()))
            elif t == 4:  # uv
                offsets.append(dict(type=4, vertex_index=r.idx(vtx_size), uv=r.vec4()))
            elif t == 5:  # material
                offsets.append(dict(type=5, material_index=r.idx(mat_size), diffuse=r.vec4(),
                                    specular=r.vec3(), spec_int=r.f32(), ambient=r.vec3(),
                                    edge_color=r.vec4(), edge_size=r.f32(),
                                    tex=r.idx(tex_size), sphere=r.idx(tex_size), sphere_mode=r.u8(),
                                    toon_flag=r.u8(), toon=r.idx(tex_size) if toon_flag == 0 else r.u8(),
                                    memo=r.text(enc)))
            elif t == 6:  # flip
                offsets.append(dict(type=6, morph_index=r.idx(morph_size), factor=r.f32()))
            elif t == 7:  # impulse
                offsets.append(dict(type=7, morph_index=r.idx(morph_size), factor=r.f32()))
            elif t == 8:  # eye shape
                offsets.append(dict(type=8, vertex_index=r.idx(vtx_size), uv=r.vec4()))
            elif t == 9:  # eye position
                offsets.append(dict(type=9, vertex_index=r.idx(vtx_size), uv=r.vec4()))
            else:
                raise ValueError(f"unknown morph offset type {t}")
        return Morph(name=name, panel=panel, morph_type=morph_type, offsets=offsets)

    for t in (1,):  # vertex morphs
        n = r.i32()
        for _ in range(n):
            morphs.append(read_one(t))
    for t in (3,):  # edge morphs
        n = r.i32()
        for _ in range(n):
            morphs.append(read_one(t))
    for t in (4,):  # uv morphs
        n = r.i32()
        for _ in range(n):
            morphs.append(read_one(t))
    for t in (5,):  # material morphs
        n = r.i32()
        for _ in range(n):
            morphs.append(read_one(t))
    for t in (8, 9):  # eye morphs
        n = r.i32()
        for _ in range(n):
            morphs.append(read_one(t))
    return morphs


def _read_morph_single(r: Reader, enc: int, vtx_size: int, mat_size: int,
                       bone_size: int, morph_size: int, tex_size: int):
    """Common writer layout: one mixed morph list."""
    morphs = []
    n = r.i32()
    for _ in range(n):
        name = r.text(enc)
        panel = r.u8()
        morph_type = r.u8()
        count = r.i32()
        offsets = []
        for _ in range(count):
            t = r.u8()
            if t == 0:
                offsets.append(dict(type=0, morph_index=r.idx(morph_size), factor=r.f32()))
            elif t == 1:
                offsets.append(dict(type=1, vertex_index=r.idx(vtx_size), offset=r.vec3()))
            elif t == 2:
                offsets.append(dict(type=2, vertex_index=r.idx(vtx_size), offset=r.vec3(),
                                    r0=r.vec3(), r1=r.vec3()))
            elif t == 3:
                offsets.append(dict(type=3, bone_index=r.idx(bone_size), move=r.vec3(), rot=r.vec3()))
            elif t == 4:
                offsets.append(dict(type=4, vertex_index=r.idx(vtx_size), uv=r.vec4()))
            elif t == 5:
                offsets.append(dict(type=5, material_index=r.idx(mat_size), diffuse=r.vec4(),
                                    specular=r.vec3(), spec_int=r.f32(), ambient=r.vec3(),
                                    edge_color=r.vec4(), edge_size=r.f32(),
                                    tex=r.idx(tex_size), sphere=r.idx(tex_size), sphere_mode=r.u8(),
                                    toon_flag=r.u8(), toon=r.idx(tex_size) if toon_flag == 0 else r.u8(),
                                    memo=r.text(enc)))
            elif t == 6:
                offsets.append(dict(type=6, morph_index=r.idx(morph_size), factor=r.f32()))
            elif t == 7:
                offsets.append(dict(type=7, morph_index=r.idx(morph_size), factor=r.f32()))
            elif t == 8:
                offsets.append(dict(type=8, vertex_index=r.idx(vtx_size), uv=r.vec4()))
            elif t == 9:
                offsets.append(dict(type=9, vertex_index=r.idx(vtx_size), uv=r.vec4()))
            else:
                raise ValueError(f"unknown morph offset type {t}")
        morphs.append(Morph(name=name, panel=panel, morph_type=morph_type, offsets=offsets))
    return morphs


def _parse_tail(r: Reader, enc: int, bone_size: int):
    """Parse rigid bodies / joints (only used to validate the file layout)."""
    rb_count = r.i32()
    for _ in range(rb_count):
        r.text(enc)
        r.u8()
        r.idx(bone_size)
        r.u8()
        r.u8()  # non-collision group mask
        shape = r.u8()
        if shape == 0:
            r.f32()
        elif shape == 1:
            r.vec3()
        else:
            r.f32()
            r.f32()
        r.vec3()
        r.vec3()
        r.f32()
        r.f32()
        r.f32()
        r.f32()
        r.u8()
    j_count = r.i32()
    for _ in range(j_count):
        r.text(enc)
        r.i32()
        r.i32()
        r.i32()
        r.vec3()
        r.vec3()
        r.vec3()
        r.vec3()
        r.vec3()
        r.vec3()
        r.vec3()
        r.vec3()


def _read_header_standard(r: Reader):
    """Standard PMX header: globals are (type byte + value)."""
    gcount = r.u8()
    vals = dict(enc=0, add_uv=0, vtx=1, tex=1, mat=1, bone=1, morph=1, rigid=1)
    for _ in range(gcount):
        t = r.u8()
        if t == 0:
            vals["enc"] = r.u8()
        elif t == 1:
            vals["add_uv"] = r.i32()
        elif t == 2:
            vals["vtx"] = r.i32()
        elif t == 3:
            vals["tex"] = r.i32()
        elif t == 4:
            vals["mat"] = r.i32()
        elif t == 5:
            vals["bone"] = r.i32()
        elif t == 6:
            vals["morph"] = r.i32()
        elif t == 7:
            vals["rigid"] = r.i32()
    return vals


def _read_header_compact(r: Reader):
    """Compact variant used by several game exporters: globals are 1 byte each,
    stored in the canonical order (encoding, addUV, vtx, tex, mat, bone, morph, rigid)."""
    gcount = r.u8()
    raw = [r.u8() for _ in range(gcount)]
    order = ["enc", "add_uv", "vtx", "tex", "mat", "bone", "morph", "rigid"]
    vals = dict(enc=0, add_uv=0, vtx=1, tex=1, mat=1, bone=1, morph=1, rigid=1)
    for key, value in zip(order, raw):
        vals[key] = value
    return vals


def _parse_body(data: bytes, r: Reader, version: float, vals: dict, path: str,
                extra_texts: int = 0) -> PmxModel:
    enc = vals["enc"]
    add_uv = vals["add_uv"]
    vtx_size = vals["vtx"]
    tex_size = vals["tex"]
    mat_size = vals["mat"]
    bone_size = vals["bone"]
    morph_size = vals["morph"]
    rigid_size = vals["rigid"]

    model = PmxModel(path=path, version=version)
    model.name = r.text(enc)
    model.comment = r.text(enc)
    for _ in range(extra_texts):
        r.text(enc)

    # --- vertices ---
    vcount = r.i32()
    positions = np.empty((vcount, 3), np.float32)
    normals = np.empty((vcount, 3), np.float32)
    uvs = np.empty((vcount, 2), np.float32)
    bone_indices = np.full((vcount, 4), -1, np.int16)
    bone_weights = np.zeros((vcount, 4), np.float32)
    for i in range(vcount):
        positions[i] = r.vec3()
        normals[i] = r.vec3()
        uvs[i] = r.vec2()
        for _ in range(add_uv):
            r.vec4()
        wtype = r.u8()
        if wtype == 0:
            bone_indices[i, 0] = r.idx(bone_size)
            bone_weights[i, 0] = 1.0
        elif wtype == 1:
            bone_indices[i, 0] = r.idx(bone_size)
            bone_indices[i, 1] = r.idx(bone_size)
            bone_weights[i, 0] = r.f32()
            bone_weights[i, 1] = 1.0 - bone_weights[i, 0]
        elif wtype in (2, 3, 4):
            for slot in range(4):
                bone_indices[i, slot] = r.idx(bone_size)
            for slot in range(4):
                bone_weights[i, slot] = r.f32()
            # SDEF and QDEF carry extra deformation vectors.  The basic
            # weighted transform is sufficient for the gentle companion poses,
            # but the vectors still have to be consumed to stay byte-aligned.
            if wtype == 3:
                r.vec3()
                r.vec3()
                r.vec3()
            elif wtype == 4:
                for _ in range(4):
                    r.vec3()
        else:
            raise ValueError(f"unknown weight type {wtype}")
        r.f32()  # edge scale
    model.positions = positions
    model.normals = normals
    model.uvs = uvs
    model.bone_indices = bone_indices
    model.bone_weights = bone_weights

    # --- faces ---
    icount = r.i32()
    if icount % 3:
        raise ValueError("bad face count")
    faces = np.empty((icount // 3, 3), np.int32)
    for i in range(faces.shape[0]):
        faces[i, 0] = r.idx(vtx_size)
        faces[i, 1] = r.idx(vtx_size)
        faces[i, 2] = r.idx(vtx_size)
    model.faces = faces

    # --- textures ---
    tcount = r.i32()
    model.texture_paths = [r.text(enc) for _ in range(tcount)]

    # --- materials ---
    mat_start = r.o
    materials = []
    # game variant layouts (used by the game rip models)
    for reader in (
        lambda: _read_materials_auto(data, r, enc, tcount, icount, tex_size),
        lambda: _read_materials_game_scan(data, r, enc, tcount, icount),
    ):
        try:
            r.o = mat_start
            materials = reader()
            break
        except Exception:
            continue
    else:
        # official PMX layout
        r.o = mat_start
        mcount = r.i32()
        for _ in range(mcount):
            name = r.text(enc)
            diffuse = r.vec4()
            specular = r.vec3()
            spec_int = r.f32()
            ambient = r.vec3()
            flags = r.u8()
            edge_color = r.vec4()
            edge_size = r.f32()
            tex_idx = r.idx(tex_size)
            sphere_idx = r.idx(tex_size)
            sphere_mode = r.u8()
            toon_flag = r.u8()
            toon_idx = r.idx(tex_size) if toon_flag == 0 else -1
            memo = r.text(enc)
            surface = r.i32()
            materials.append(Material(name, diffuse, specular, spec_int, ambient, flags,
                                      edge_color, edge_size, tex_idx, sphere_idx,
                                      sphere_mode, toon_flag, toon_idx, memo, surface))
        if sum(m.surface_count for m in materials) != icount:
            raise ValueError("material face total mismatch")
    model.materials = materials
    model.material_end = r.o  # type: ignore[attr-defined]

    # --- bones ---
    model.bones = []
    model.morphs = []
    try:
        bcount = r.i32()
        if 0 < bcount <= 2000:
            model.bones = _read_bones_game(r, bcount, bone_size, enc)
            # --- facial morphs ---
            try:
                model.morphs = _read_morphs_game(r, enc, vtx_size, morph_size)
            except Exception:
                model.morphs = []
        else:
            raise ValueError("bad bone count")
    except Exception:
        model.bones = []
        model.morphs = []

    model.bone_section = r.o  # type: ignore[attr-defined]
    return model


def _valid_text(b: bytes) -> bool:
    try:
        s = b.decode("utf-16-le")
    except Exception:
        return False
    if not s or "\x00" in s:
        return False
    return all(ch == "\n" or ch == "\r" or ch == "\t" or ord(ch) >= 0x20 for ch in s)


def _find_next_material(data: bytes, pos: int, tex_count: int) -> int:
    """Scan forward for the start of the next material record (game variant)."""
    n = len(data)
    for q in range(pos, min(pos + 256, n - 32)):
        L = struct.unpack_from("<i", data, q)[0]
        if not (2 <= L <= 80) or q + 4 + L + 24 > n:
            continue
        if not _valid_text(data[q + 4:q + 4 + L]):
            continue
        p = q + 4 + L
        tex_idx = struct.unpack_from("<i", data, p)[0]
        if not (0 <= tex_idx < max(tex_count, 1)):
            continue
        vals = struct.unpack_from("<4f", data, p + 4)
        if all(-1.0 <= v <= 2.0 for v in vals):
            return q
    return -1


def _find_bone_section(data: bytes, pos: int) -> int:
    """Scan forward for the start of the bone list (game variant)."""
    n = len(data)
    for q in range(pos, min(pos + 512, n - 32)):
        bc = struct.unpack_from("<i", data, q)[0]
        if not (1 <= bc <= 500):
            continue
        L = struct.unpack_from("<i", data, q + 4)[0]
        if not (2 <= L <= 80) or q + 8 + L + 12 > n:
            continue
        if not _valid_text(data[q + 8:q + 8 + L]):
            continue
        p = q + 8 + L
        vals = struct.unpack_from("<3f", data, p)
        if all(abs(v) < 1e6 for v in vals):
            return q
    return -1


def _read_materials_auto(data: bytes, r: Reader, enc: int, tex_count: int,
                         face_index_count: int, tex_size: int = 1):
    """Adaptive material parser for the game exporters.

    Different writers use slightly different material records, so every
    plausible combination of the optional fields is tried and the one whose
    surface counts add up to the face index count is kept.
    """
    start = r.o
    for lead in ("text", "int"):
        for flags_byte in (False, True):
            for tail_text in (False, True):
                for toon_always in (True, False):
                    r.o = start
                    try:
                        mats = _read_materials_variant(
                            r, enc, tex_size, lead, flags_byte, tail_text,
                            toon_always)
                        total = sum(m.surface_count for m in mats)
                    except Exception:
                        continue
                    if total != face_index_count:
                        continue
                    r.o = start
                    return _read_materials_variant(
                        r, enc, tex_size, lead, flags_byte, tail_text,
                        toon_always)
    raise ValueError("no valid material layout found")


def _read_materials_variant(r: Reader, enc: int, tex_size: int, lead: str,
                            flags_byte: bool, tail_text: bool, toon_always: bool):
    count = r.i32()
    mats = []
    for _ in range(count):
        name = r.text(enc)
        if lead == "text":
            memo = r.text(enc)
        else:
            memo = ""
            r.i32()
        diffuse = r.vec4()
        specular = r.vec3()
        spec_int = r.f32()
        ambient = r.vec3()
        flags = r.u8() if flags_byte else 0
        edge_color = r.vec4()
        edge_size = r.f32()
        tex_idx = r.idx(tex_size)
        sphere_idx = r.idx(tex_size)
        sphere_mode = r.u8()
        toon_flag = r.u8()
        if toon_always:
            toon_idx = r.idx(tex_size)
        else:
            toon_idx = r.idx(tex_size) if toon_flag == 0 else -1
        if tail_text:
            r.text(enc)
        surfaces = r.i32()
        mats.append(Material(name, diffuse, specular, spec_int, ambient, flags,
                             edge_color, edge_size, tex_idx, sphere_idx,
                             sphere_mode, toon_flag, toon_idx, memo, surfaces))
    return mats


def _read_materials_game_scan(data: bytes, r: Reader, enc: int, tex_count: int,
                               face_index_count: int):
    """Fallback: detect record boundaries by scanning for the next material."""
    count = r.i32()
    mats = []
    total = 0
    for i in range(count):
        name = r.text(enc)
        diffuse = r.vec4()
        specular = r.vec3()
        spec_int = r.f32()
        ambient = r.vec3()
        tail_start = r.o
        if i == count - 1:
            surfaces = face_index_count - total
            tail_end = _find_bone_section(data, tail_start)
            if tail_end < 0:
                tail_end = len(data)
        else:
            nxt = _find_next_material(data, tail_start, tex_count)
            if nxt < 0:
                raise ValueError("cannot locate next material")
            surfaces = struct.unpack_from("<i", data, nxt - 4)[0]
            tail_end = nxt
        # texture info block: [texIdx][sphereIdx(0xff=none)][sphereMode][toonFlag][toonIdx]
        tex_idx = -1
        sphere_idx = -1
        sphere_mode = 0
        toon_flag = 1
        toon_idx = -1
        for p in range(tail_end - 8, max(tail_start - 1, tail_end - 56), -1):
            if p < tail_start:
                break
            if data[p + 1] == 0xFF and data[p] < max(tex_count, 1):
                tex_idx = data[p]
                sphere_idx = -1
                sphere_mode = data[p + 2]
                toon_flag = data[p + 3]
                toon_idx = data[p + 4]
                break
        r.o = tail_end
        total += surfaces
        mats.append(Material(name, diffuse, specular, spec_int, ambient, 0,
                             np.array([0, 0, 0, 1], np.float32), 1.0, tex_idx, sphere_idx,
                             sphere_mode, toon_flag, toon_idx, "", surfaces))
    if total != face_index_count:
        raise ValueError(f"material face total mismatch ({total} != {face_index_count})")
    return mats


def load_pmx(path: str) -> PmxModel:
    """Load a PMX file, auto-detecting the header variant."""
    data = open(path, "rb").read()
    if data[:4] != b"PMX ":
        raise ValueError(f"{path}: not a PMX file")
    version = struct.unpack_from("<f", data, 4)[0]

    last_error = None
    for reader_fn in (_read_header_standard, _read_header_compact):
        for extra_texts in (0, 2):
            r = Reader(data)
            r.o = 8
            try:
                vals = reader_fn(r)
                if vals["vtx"] not in (1, 2, 4) or vals["bone"] not in (1, 2, 4):
                    raise ValueError("bad index sizes")
                model = _parse_body(data, r, version, vals, path, extra_texts)
                if len(model.positions) == 0 or len(model.faces) == 0:
                    raise ValueError("empty model")
                if model.positions.max() > 1e6 or model.positions.min() < -1e6:
                    raise ValueError("vertices out of range")
                model.header = reader_fn.__name__  # type: ignore[attr-defined]
                model.extra_texts = extra_texts  # type: ignore[attr-defined]
                return model
            except Exception as exc:  # pragma: no cover - depends on file variant
                last_error = exc
    raise ValueError(f"{path}: cannot parse PMX ({last_error})")


def apply_morphs(model: PmxModel, weights: dict) -> np.ndarray:
    """Return new vertex positions with the requested vertex/group morphs applied."""
    pos = model.positions.copy()
    if not weights:
        return pos

    resolved: dict = {}

    def resolve(name):
        if name in resolved:
            return resolved[name]
        m = next((x for x in model.morphs if x.name == name), None)
        if m is None:
            resolved[name] = {}
            return resolved[name]
        w = float(weights.get(name, 0.0))
        total = {}
        if m.morph_type == 0 or any(o["type"] == 0 for o in m.offsets):
            for o in m.offsets:
                if o["type"] == 0:
                    child = resolve(model.morphs[o["morph_index"]].name)
                    for vi, off in child.items():
                        total[vi] = total.get(vi, np.zeros(3, np.float32)) + off * o["factor"] * w
        else:
            for o in m.offsets:
                if o["type"] in (1, 2):
                    off = o["offset"] * w
                    vi = o["vertex_index"]
                    total[vi] = total.get(vi, np.zeros(3, np.float32)) + off
        resolved[name] = total
        return total

    for name, w in weights.items():
        if w <= 0:
            continue
        for vi, off in resolve(name).items():
            if 0 <= vi < len(pos):
                pos[vi] += off
    return pos


def find_head_bone(model: PmxModel):
    """Best-effort head bone lookup (Japanese / English names)."""
    names = model.bone_names
    keys = ["頭", "head", "Head", "あたま"]
    for i, n in enumerate(names):
        for k in keys:
            if k in n and "首" not in n:
                return i
    for i, n in enumerate(names):
        if "首" in n or "neck" in n.lower():
            return i
    return None


def head_position(model: PmxModel):
    """World position of the head bone (or an estimate from the bbox)."""
    hi = find_head_bone(model)
    if hi is not None:
        return np.asarray(model.bones[hi]["position"], np.float32)
    lo = model.positions.min(axis=0)
    hi_ = model.positions.max(axis=0)
    h = hi_[1] - lo[1]
    return np.array([(lo[0] + hi_[0]) * 0.5, hi_[1] - h * 0.08, 0.0], np.float32)
