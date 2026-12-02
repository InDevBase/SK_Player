#!/usr/bin/env bash
# Cross-compiles fribidi + freetype + harfbuzz + libass for one Android ABI.
#
# libass is ISC-licensed; freetype (FTL/GPLv2 dual), fribidi (LGPL-2.1+) and harfbuzz
# (MIT) are all compatible with the approved policy in docs/LICENSE_COMPATIBILITY.md,
# but the LGPL parts impose the obligations listed there (dynamic linking, licence text,
# written offer of source). That is why this script builds *shared* libraries and why
# nothing is bundled into the APK until a device test proves the renderer.
#
# Usage: ./native/libass/build.sh <abi> <ndk-path>
set -euo pipefail

ABI="${1:?abi required: arm64-v8a | armeabi-v7a | x86_64}"
NDK="${2:?ndk path required}"
VERSIONS_FILE="$(dirname "$0")/versions.env"
# shellcheck disable=SC1090
source "$VERSIONS_FILE"

case "$ABI" in
  arm64-v8a)  TRIPLE=aarch64-linux-android;  API=21 ;;
  armeabi-v7a) TRIPLE=armv7a-linux-androideabi; API=21 ;;
  x86_64)     TRIPLE=x86_64-linux-android;   API=21 ;;
  *) echo "unsupported abi: $ABI" >&2; exit 2 ;;
esac

TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/linux-x86_64"
export CC="$TOOLCHAIN/bin/${TRIPLE}${API}-clang"
export CXX="$TOOLCHAIN/bin/${TRIPLE}${API}-clang++"
export AR="$TOOLCHAIN/bin/llvm-ar"
export RANLIB="$TOOLCHAIN/bin/llvm-ranlib"
export STRIP="$TOOLCHAIN/bin/llvm-strip"
export CFLAGS="-O2 -fPIC -DANDROID -D__ANDROID_API__=${API}"
export LDFLAGS="-Wl,-z,max-page-size=16384"

# Bounded parallelism: meson/ninja default to `nproc`, which OOMs a 4 GB CI runner
# during the harfbuzz unit; 4 keeps the build deterministic and inside its budget.
JOBS="${JOBS:-4}"
# A stable work directory lets CI cache the pinned tarballs and the extracted trees.
WORK="${SK_LIBASS_CACHE:-$(mktemp -d)}"
mkdir -p "$WORK"
# The cross file must carry absolute compiler paths: the NDK toolchain is not on PATH.
CROSS_FILE="$WORK/meson-$ABI.ini"
cat > "$CROSS_FILE" <<INI
[binaries]
c = '$CC'
cpp = '$CXX'
ar = '$AR'
strip = '$STRIP'
pkgconfig = 'pkg-config'

[host_machine]
system = 'android'
cpu_family = '$( [ "$ABI" = "arm64-v8a" ] && echo aarch64 || ([ "$ABI" = "x86_64" ] && echo x86_64 || echo arm) )'
cpu = '$( [ "$ABI" = "arm64-v8a" ] && echo aarch64 || ([ "$ABI" = "x86_64" ] && echo x86_64 || echo armv7a) )'
endian = 'little'
INI
OUT="$(dirname "$0")/out/$ABI"
mkdir -p "$OUT"
PREFIX="$WORK/prefix"

fetch() {
  local name="$1" url="$2" sha="$3" dir="$4"
  local archive="$WORK/$name.tar.${url##*.}"
  curl -fsSL "$url" -o "$archive"
  # `-c` prints "<file>: OK" on stdout; keep it off the captured return value.
  echo "$sha  $archive" | sha256sum -c - >&2
  tar -C "$WORK" -xf "$archive"
  echo "$WORK/$dir"
}

# --- fribidi (LGPL-2.1+) ---
FRIBIDI_DIR=$(fetch "fribidi" "$FRIBIDI_URL" "$FRIBIDI_SHA256" "fribidi-$FRIBIDI_VERSION")
meson setup "$FRIBIDI_DIR/build-$ABI" "$FRIBIDI_DIR" \
  --cross-file "$CROSS_FILE" \
  --prefix "$PREFIX" -Ddefault_library=shared -Ddocs=false -Dtests=false
ninja -j "$JOBS" -C "$FRIBIDI_DIR/build-$ABI" install

# --- freetype (FTL / GPLv2) ---
FREETYPE_DIR=$(fetch "freetype" "$FREETYPE_URL" "$FREETYPE_SHA256" "freetype-$FREETYPE_VERSION")
cmake -S "$FREETYPE_DIR" -B "$FREETYPE_DIR/build-$ABI" \
  -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI="$ABI" -DANDROID_PLATFORM="android-$API" \
  -DCMAKE_INSTALL_PREFIX="$PREFIX" -DBUILD_SHARED_LIBS=ON \
  -DFT_DISABLE_BZIP2=TRUE -DFT_DISABLE_HARFBUZZ=TRUE -DFT_DISABLE_BROTLI=TRUE
cmake --build "$FREETYPE_DIR/build-$ABI" --target install -j"$(nproc)"

# --- harfbuzz (MIT), freetype shaper disabled to avoid a cycle ---
HARFBUZZ_DIR=$(fetch "harfbuzz" "$HARFBUZZ_URL" "$HARFBUZZ_SHA256" "harfbuzz-$HARFBUZZ_VERSION")
meson setup "$HARFBUZZ_DIR/build-$ABI" "$HARFBUZZ_DIR" \
  --cross-file "$CROSS_FILE" \
  --prefix "$PREFIX" -Ddefault_library=shared \
  -Dfreetype=disabled -Dglib=disabled -Dgobject=disabled \
  -Dicu=disabled -Dgraphite=disabled -Dtests=disabled -Ddocs=disabled
ninja -j "$JOBS" -C "$HARFBUZZ_DIR/build-$ABI" install

# --- libass (ISC) ---
LIBASS_DIR=$(fetch "libass" "$LIBASS_URL" "$LIBASS_SHA256" "libass-$LIBASS_VERSION")
# The release tarball does not ship a generated configure script, and older tags carry no
# autogen.sh either (CI died on exactly that: `.../autogen.sh: No such file`). Bootstrap with
# whatever the tag actually provides, in order of preference, and fail loudly if none works.
if [ -f "$LIBASS_DIR/meson.build" ] && [ "${USE_MESON_LIBASS:-0}" = "1" ]; then
  meson setup "$LIBASS_DIR/build-$ABI" "$LIBASS_DIR" \
    --cross-file "$CROSS_FILE" --prefix "$PREFIX" \
    -Ddefault_library=shared -Dbuildtype=release \
    -Dasm=disabled -Dfontconfig=disabled -Dharfbuzz=enabled -Dfreetype=enabled \
    -Dcoretext=disabled -Ddirectwrite=disabled -Dcompiler=disabled -Dtest=disabled
  ninja -j "$JOBS" -C "$LIBASS_DIR/build-$ABI" install
else
  if [ -x "$LIBASS_DIR/autogen.sh" ]; then
    ( cd "$LIBASS_DIR" && ./autogen.sh )
  elif [ ! -f "$LIBASS_DIR/configure" ]; then
    ( cd "$LIBASS_DIR" && autoreconf -fiv )
  fi
  # configure must run inside the source tree: launched from the repo root it makes the
  # build out-of-tree and writes the Makefile elsewhere, so `make -C <src>` then finds no
  # makefile at all (that was the CI failure immediately after the font-provider fix).
  ( cd "$LIBASS_DIR" && PKG_CONFIG_PATH="$PREFIX/lib/pkgconfig" \
    ./configure --host="$TRIPLE" --prefix="$PREFIX" \
      --enable-shared --disable-static --disable-asm \
      --disable-fontconfig --disable-require-system-font-provider && \
    make -j"$JOBS" && make install )
fi

cp "$PREFIX/lib/libass.so" "$OUT/libass.so"
"$STRIP" --strip-unneeded "$OUT/libass.so"
sha256sum "$OUT/libass.so" > "$OUT/libass.so.sha256"
echo "built $OUT/libass.so"
