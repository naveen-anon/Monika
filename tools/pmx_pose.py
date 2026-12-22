"""Lightweight PMX bone posing used to build Monika's animated sprite frames.

The project intentionally avoids a 3D engine.  This module adds just enough
PMX skinning to pose the model's arms, wrists, torso and head, then the numpy
renderer in :mod:`pmx_render` turns those poses into transparent PNG frames.
"""

from __future__ import annotations

import math
from dataclasses import dataclass

import numpy as np

from pmx import PmxModel, apply_morphs


@dataclass(frozen=True)
class BonePose:
    """Euler rotation in degrees around the bone's local/world model axes."""

    x: float = 0.0
    y: float = 0.0
    z: float = 0.0


@dataclass(frozen=True)
class CompanionPose:
    """A natural upper-body pose for Monika's expression frames."""

    left_upper_arm: float = -52.0
    right_upper_arm: float = 52.0
    left_elbow: float = -8.0
    right_elbow: float = 8.0
    left_wrist: float = -4.0
    right_wrist: float = 4.0
    torso_roll: float = 0.0
    head_yaw: float = 0.0
    head_roll: float = 0.0


IDLE_POSE = CompanionPose()

LISTENING_POSE = CompanionPose(
    left_upper_arm=-48.0,
    right_upper_arm=48.0,
    left_elbow=-12.0,
    right_elbow=12.0,
    left_wrist=-7.0,
    right_wrist=7.0,
    torso_roll=1.5,
    head_yaw=-2.0,
    head_roll=1.0,
)

TALKING_POSE = CompanionPose(
    left_upper_arm=18.0,
    right_upper_arm=-57.0,
    left_elbow=-48.0,
    right_elbow=13.0,
    left_wrist=-10.0,
    right_wrist=8.0,
    torso_roll=-1.2,
    head_yaw=3.5,
    head_roll=-1.0,
)

HAPPY_POSE = CompanionPose(
    left_upper_arm=55.0,
    right_upper_arm=52.0,
    left_elbow=25.0,
    right_elbow=9.0,
    left_wrist=-12.0,
    right_wrist=6.0,
    torso_roll=2.5,
    head_yaw=-4.0,
    head_roll=-3.0,
)

SURPRISED_POSE = CompanionPose(
    left_upper_arm=-62.0,
    right_upper_arm=62.0,
    left_elbow=-17.0,
    right_elbow=17.0,
    left_wrist=-5.0,
    right_wrist=5.0,
    torso_roll=0.0,
    head_yaw=0.0,
    head_roll=0.0,
)


def _rotation(x_deg: float, y_deg: float, z_deg: float) -> np.ndarray:
    x = math.radians(x_deg)
    y = math.radians(y_deg)
    z = math.radians(z_deg)
    rx = np.array(
        [[1.0, 0.0, 0.0], [0.0, math.cos(x), -math.sin(x)], [0.0, math.sin(x), math.cos(x)]],
        np.float32,
    )
    ry = np.array(
        [[math.cos(y), 0.0, math.sin(y)], [0.0, 1.0, 0.0], [-math.sin(y), 0.0, math.cos(y)]],
        np.float32,
    )
    rz = np.array(
        [[math.cos(z), -math.sin(z), 0.0], [math.sin(z), math.cos(z), 0.0], [0.0, 0.0, 1.0]],
        np.float32,
    )
    out = np.eye(4, dtype=np.float32)
    out[:3, :3] = rz @ ry @ rx
    return out


def _translation(vec: np.ndarray) -> np.ndarray:
    out = np.eye(4, dtype=np.float32)
    out[:3, 3] = vec
    return out


def _bone_transforms(model: PmxModel, rotations: dict[int, BonePose]) -> list[np.ndarray]:
    count = len(model.bones)
    transforms: list[np.ndarray | None] = [None] * count
    identity = np.eye(4, dtype=np.float32)

    def resolve(index: int) -> np.ndarray:
        cached = transforms[index]
        if cached is not None:
            return cached
        bone = model.bones[index]
        parent = bone.get("parent", -1)
        parent_transform = identity
        if isinstance(parent, int) and 0 <= parent < count and parent != index:
            parent_transform = resolve(parent)

        pose = rotations.get(index)
        if pose is None or (pose.x == 0.0 and pose.y == 0.0 and pose.z == 0.0):
            local = identity
        else:
            pivot = np.asarray(bone["position"], np.float32)
            local = (
                _translation(pivot)
                @ _rotation(pose.x, pose.y, pose.z)
                @ _translation(-pivot)
            )
        result = parent_transform @ local
        transforms[index] = result
        return result

    for index in range(count):
        resolve(index)
    return [transform if transform is not None else identity for transform in transforms]


def _find_bone(model: PmxModel, *names: str) -> int:
    for name in names:
        for index, bone in enumerate(model.bones):
            if bone.get("name") == name or bone.get("ename", "").lower() == name.lower():
                return index
    raise KeyError(f"PMX bone not found: {', '.join(names)}")


def pose_rotations(model: PmxModel, pose: CompanionPose) -> dict[int, BonePose]:
    """Translate a high-level companion pose into PMX bone rotations."""

    left_arm = _find_bone(model, "左腕", "arm_L")
    right_arm = _find_bone(model, "右腕", "arm_R")
    left_elbow = _find_bone(model, "左ひじ", "elbow_L")
    right_elbow = _find_bone(model, "右ひじ", "elbow_R")
    left_wrist = _find_bone(model, "左手首", "wrist_L")
    right_wrist = _find_bone(model, "右手首", "wrist_R")
    torso = _find_bone(model, "上半身2", "upper_body_2")
    head = _find_bone(model, "頭", "head")

    return {
        left_arm: BonePose(z=pose.left_upper_arm),
        right_arm: BonePose(z=pose.right_upper_arm),
        left_elbow: BonePose(z=pose.left_elbow),
        right_elbow: BonePose(z=pose.right_elbow),
        left_wrist: BonePose(z=pose.left_wrist),
        right_wrist: BonePose(z=pose.right_wrist),
        torso: BonePose(z=pose.torso_roll),
        head: BonePose(y=pose.head_yaw, z=pose.head_roll),
    }


def apply_pose(
    model: PmxModel,
    pose: CompanionPose,
    morphs: dict | None = None,
) -> tuple[np.ndarray, np.ndarray]:
    """Apply facial morphs and a companion pose.

    Returns transformed vertex positions and normals suitable for
    :meth:`pmx_render.Renderer.render`.
    """

    positions = apply_morphs(model, morphs or {})
    bone_transforms = np.asarray(_bone_transforms(model, pose_rotations(model, pose)), np.float32)
    indices = model.bone_indices
    weights = model.bone_weights

    blended = np.zeros((len(model.positions), 4, 4), np.float32)
    for slot in range(4):
        bone_index = indices[:, slot]
        valid = (bone_index >= 0) & (bone_index < len(bone_transforms))
        weight = weights[:, slot]
        valid &= weight > 0.0
        if valid.any():
            valid_indices = bone_index[valid]
            valid_weights = weight[valid]
            blended[valid] += bone_transforms[valid_indices] * valid_weights[:, None, None]

    homogeneous = np.concatenate(
        [positions.astype(np.float32), np.ones((len(positions), 1), np.float32)], axis=1
    )
    posed_positions = np.einsum("vij,vj->vi", blended, homogeneous)[:, :3]
    posed_normals = np.einsum("vij,vj->vi", blended[:, :3, :3], model.normals)
    lengths = np.linalg.norm(posed_normals, axis=1, keepdims=True)
    posed_normals = posed_normals / np.maximum(lengths, 1e-8)
    return posed_positions.astype(np.float32), posed_normals.astype(np.float32)
