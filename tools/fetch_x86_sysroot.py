"""Fetch Debian amd64 runtime libraries into a sysroot for qemu-user.

The Android SDK ships x86_64-only `aapt2` binaries, but this machine is
aarch64.  Running aapt2 under qemu-x86_64 needs the guest's glibc, which is
what this script downloads.
"""
from __future__ import annotations

import lzma
import os
import re
import subprocess
import sys
import urllib.request

MIRROR = "https://deb.debian.org/debian"
DIST = "bookworm"
ARCH = "amd64"
WANT = {"libc6", "libgcc-s1"}
DEST = sys.argv[1] if len(sys.argv) > 1 else "/tmp/opencode/x86sysroot"

PKGS = f"{MIRROR}/dists/{DIST}/main/binary-{ARCH}/Packages.xz"


def fetch(url: str) -> bytes:
    with urllib.request.urlopen(url, timeout=120) as resp:
        return resp.read()


def main() -> None:
    os.makedirs(DEST, exist_ok=True)
    raw = lzma.decompress(fetch(PKGS)).decode("utf-8", "replace")
    found = {}
    for block in raw.split("\n\n"):
        name = re.search(r"^Package: (.+)$", block, re.M)
        fname = re.search(r"^Filename: (.+)$", block, re.M)
        if name and fname and name.group(1) in WANT:
            found[name.group(1)] = fname.group(1)

    missing = WANT - set(found)
    if missing:
        raise SystemExit(f"not found in index: {missing}")

    for pkg, path in found.items():
        deb = os.path.join(DEST, os.path.basename(path))
        print("downloading", pkg, "->", deb)
        with open(deb, "wb") as fh:
            fh.write(fetch(f"{MIRROR}/{path}"))
        subprocess.run(["dpkg-deb", "-x", deb, DEST], check=True)

    for root, _dirs, files in os.walk(DEST):
        for f in files:
            if f in ("ld-linux-x86-64.so.2", "libc.so.6", "libm.so.6",
                     "libdl.so.2", "libpthread.so.0", "librt.so.1",
                     "libgcc_s.so.1"):
                print("  found", os.path.join(root, f))


if __name__ == "__main__":
    main()
