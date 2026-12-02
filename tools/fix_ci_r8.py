import io

# ---- 1. libass: print the failing command and keep bash failures loud ----
p = '.github/workflows/native-libass.yml'
s = io.open(p, encoding='utf-8').read()
old = '''          SK_LIBASS_CACHE="$HOME/.cache/sk-libass" ./native/libass/build.sh "${{ matrix.abi }}" "$NDK"'''
new = '''          # `bash -x` so the next failure names the exact command instead of only exit 127.
          SK_LIBASS_CACHE="$HOME/.cache/sk-libass" \\
            bash -x ./native/libass/build.sh "${{ matrix.abi }}" "$NDK"'''
assert old in s
s = s.replace(old, new, 1)

# add the real 16 KB ELF verifier to the native job, on the artifact it just built
old = '''      - name: Verify the shared object
        run: |
          SO="native/libass/out/${{ matrix.abi }}/libass.so"
          test -f "$SO"'''
new = '''      - name: Verify 16 KB ELF segment alignment (real verifier)
        run: |
          SO="native/libass/out/${{ matrix.abi }}/libass.so"
          python3 tools/check_16kb.py "$SO"

      - name: Verify the shared object
        run: |
          SO="native/libass/out/${{ matrix.abi }}/libass.so"
          test -f "$SO"'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---- 2. check_16kb.py must also accept a bare .so path ----
p = 'tools/check_16kb.py'
s = io.open(p, encoding='utf-8').read()
if 'def read_library' not in s:
    s = s.replace('''def main(paths) -> int:
    bad = 0
    for path in paths:
        print(f"=== {path}")
        with zipfile.ZipFile(path) as z:''', '''def read_library(path):
    """Return [(name, bytes)] for a .so file or for every .so inside an APK/AAB."""
    if not zipfile.is_zipfile(path):
        with open(path, "rb") as f:
            return [(path, f.read())]
    with zipfile.ZipFile(path) as z:
        return [(n, z.read(n)) for n in z.namelist() if n.endswith(".so")]


def main(paths) -> int:
    bad = 0
    for path in paths:
        print(f"=== {path}")
        libs = read_library(path)
        if not libs:
            print("  no native libraries in this artifact -> 16 KB requirement N/A")
            continue
        for n, blob in libs:
            problems = check_library(n, blob)
            if problems:
                bad += 1
                print(f"  FAIL {n}")
                for pr in problems:
                    print(f"       - {pr}")
            else:
                print(f"  OK   {n} (all PT_LOAD aligned to >= {PAGE:#x})")
        continue
        with zipfile.ZipFile(path) as z:''')
io.open(p, 'w', encoding='utf-8').write(s)

# ---- 3. android-verify: run the ELF + packaging alignment checks on the built APK ----
p = '.github/workflows/android-verify.yml'
s = io.open(p, encoding='utf-8').read()
if 'check_16kb.py' not in s:
    s = s.replace('''      - name: Unit tests, lint and debug APK
        run: ./gradlew --no-daemon testDebugUnitTest lintDebug assembleDebug''',
'''      - name: Unit tests, lint and debug APK
        run: ./gradlew --no-daemon testDebugUnitTest lintDebug assembleDebug

      - name: Verify 16 KB ELF segments and APK packaging alignment
        run: |
          APK=app/build/outputs/apk/debug/app-debug.apk
          python3 tools/check_16kb.py "$APK"
          BT="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)"
          "$BT/zipalign" -c -P 16 -v 4 "$APK" | tail -3''')
io.open(p, 'w', encoding='utf-8').write(s)

print("native CI: bash -x + 16 KB verifier; android-verify: ELF + zipalign -P 16")
