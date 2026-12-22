#!/usr/bin/env bash
# Make an x86_64 `aapt2` usable on this aarch64 machine.
#
# Google only publishes x86_64 Linux builds of aapt2, so on ARM hosts the
# Android resource compiler fails with "AAPT2 Daemon startup failed".
# This script installs qemu-user plus a Debian amd64 sysroot and writes a
# small wrapper that AGP can use through `android.aapt2FromMavenOverride`.
set -euo pipefail

PREFIX="${PREFIX:-/tmp/opencode}"
SYSROOT="$PREFIX/x86sysroot"
QEMU_DIR="$PREFIX/qemu"
AAPT_DIR="$PREFIX/aapt2"
AAPT_VERSION="${AAPT_VERSION:-8.2.2-10154469}"

mkdir -p "$PREFIX"

# 1. qemu-user (host arch) -----------------------------------------------
if [ ! -x "$QEMU_DIR/usr/bin/qemu-x86_64" ]; then
    echo "==> downloading qemu-user"
    cd "$PREFIX"
    apt-get download qemu-user
    mkdir -p "$QEMU_DIR"
    dpkg-deb -x qemu-user_*.deb "$QEMU_DIR"
    rm -f qemu-user_*.deb
fi

# 2. Debian amd64 glibc for the guest ------------------------------------
if [ ! -f "$SYSROOT/lib64/ld-linux-x86-64.so.2" ]; then
    echo "==> fetching amd64 sysroot"
    python3 "$(dirname "$0")/fetch_x86_sysroot.py" "$SYSROOT"
    # dpkg-deb preserves absolute symlinks, which escape the sysroot.
    rm -f "$SYSROOT/lib64/ld-linux-x86-64.so.2"
    ln -s ../lib/x86_64-linux-gnu/ld-linux-x86-64.so.2 \
          "$SYSROOT/lib64/ld-linux-x86-64.so.2"
fi

# 3. wrapper --------------------------------------------------------------
echo "==> installing wrapper in $AAPT_DIR"
mkdir -p "$AAPT_DIR"
if [ ! -f "$AAPT_DIR/aapt2.real" ]; then
    find "$HOME/.gradle/caches" -path "*aapt2-$AAPT_VERSION-linux*/aapt2" -type f \
        -exec cp {} "$AAPT_DIR/aapt2.real" \; 2>/dev/null || true
fi
if [ ! -f "$AAPT_DIR/aapt2.real" ]; then
    echo "!! could not locate aapt2-$AAPT_VERSION-linux in the gradle cache" >&2
    exit 1
fi
chmod +x "$AAPT_DIR/aapt2.real"

cat > "$AAPT_DIR/aapt2" <<EOF
#!/bin/sh
exec "$QEMU_DIR/usr/bin/qemu-x86_64" -L "$SYSROOT" "$AAPT_DIR/aapt2.real" "\$@"
EOF
chmod +x "$AAPT_DIR/aapt2"

# 4. point AGP at the wrapper --------------------------------------------
GRADLE_PROPS="$HOME/.gradle/gradle.properties"
mkdir -p "$(dirname "$GRADLE_PROPS")"
touch "$GRADLE_PROPS"
if ! grep -q '^android.aapt2FromMavenOverride=' "$GRADLE_PROPS"; then
    echo "android.aapt2FromMavenOverride=$AAPT_DIR/aapt2" >> "$GRADLE_PROPS"
fi

echo "==> aapt2 wrapper ready:"
"$AAPT_DIR/aapt2" version
echo "==> $GRADLE_PROPS now contains:"
grep '^android.aapt2FromMavenOverride=' "$GRADLE_PROPS"
