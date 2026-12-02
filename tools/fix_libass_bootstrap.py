import io

p = 'native/libass/build.sh'
s = io.open(p, encoding='utf-8').read()

old = '''# --- libass (ISC) ---
LIBASS_DIR=$(fetch "libass" "$LIBASS_URL" "$LIBASS_SHA256" "libass-$LIBASS_VERSION")
"$LIBASS_DIR/autogen.sh"
PKG_CONFIG_PATH="$PREFIX/lib/pkgconfig" \\
  "$LIBASS_DIR/configure" --host="$TRIPLE" --prefix="$PREFIX" \\
  --enable-shared --disable-static --disable-asm
make -C "$LIBASS_DIR" -j"$(nproc)"
make -C "$LIBASS_DIR" install'''

new = '''# --- libass (ISC) ---
LIBASS_DIR=$(fetch "libass" "$LIBASS_URL" "$LIBASS_SHA256" "libass-$LIBASS_VERSION")
# The release tarball does not ship a generated configure script, and older tags carry no
# autogen.sh either (CI died on exactly that: `.../autogen.sh: No such file`). Bootstrap with
# whatever the tag actually provides, in order of preference, and fail loudly if none works.
if [ -f "$LIBASS_DIR/meson.build" ] && [ "${USE_MESON_LIBASS:-0}" = "1" ]; then
  meson setup "$LIBASS_DIR/build-$ABI" "$LIBASS_DIR" \\
    --cross-file "$CROSS_FILE" --prefix "$PREFIX" \\
    -Ddefault_library=shared -Dbuildtype=release \\
    -Dasm=disabled -Dfontconfig=disabled -Dharfbuzz=enabled -Dfreetype=enabled \\
    -Dcoretext=disabled -Ddirectwrite=disabled -Dcompiler=disabled -Dtest=disabled
  ninja -j "$JOBS" -C "$LIBASS_DIR/build-$ABI" install
else
  if [ -x "$LIBASS_DIR/autogen.sh" ]; then
    ( cd "$LIBASS_DIR" && ./autogen.sh )
  elif [ ! -f "$LIBASS_DIR/configure" ]; then
    ( cd "$LIBASS_DIR" && autoreconf -fiv )
  fi
  PKG_CONFIG_PATH="$PREFIX/lib/pkgconfig" \\
    "$LIBASS_DIR/configure" --host="$TRIPLE" --prefix="$PREFIX" \\
    --enable-shared --disable-static --disable-asm
  make -C "$LIBASS_DIR" -j"$JOBS"
  make -C "$LIBASS_DIR" install
fi'''

assert old in s, "libass build block changed; refusing to patch"
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print("libass bootstrap now handles a missing autogen.sh and a missing configure")
