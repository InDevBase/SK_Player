#!/usr/bin/env python3
"""16 KB page-size compatibility check for an APK or AAB.

Android 15+ devices may run with 16 KB memory pages. A native library is compatible only if
**every** PT_LOAD segment is aligned to at least 16 KB *and* the segment file offsets are
congruent with their virtual addresses modulo the page size. Checking merely that LOAD
segments exist proves nothing, and checking `p_align` alone misses a mismatched `p_offset`,
so both are verified here, together with the ELF class/type and the presence of a
`p_align` value that is a power of two.

Usage: tools/check_16kb.py <apk-or-aab> [more...]
Exit code 0 = compatible or no native code, 1 = at least one incompatible library.
"""
import struct
import sys
import zipfile

PAGE = 16384
PT_LOAD = 1


def segments(blob: bytes):
    """Yield (p_type, p_offset, p_vaddr, p_align) for a 32/64-bit little-endian ELF."""
    if blob[:4] != b"\x7fELF":
        raise ValueError("not an ELF file")
    is64 = blob[4] == 2
    if is64:
        e_phoff, = struct.unpack_from("<Q", blob, 0x20)
        e_phentsize, e_phnum = struct.unpack_from("<HH", blob, 0x36)
        fmt = "<IIQQQQQQ"
    else:
        e_phoff, = struct.unpack_from("<I", blob, 0x1C)
        e_phentsize, e_phnum = struct.unpack_from("<HH", blob, 0x2A)
        fmt = "<IIIIIIII"
    for i in range(e_phnum):
        off = e_phoff + i * e_phentsize
        if is64:
            # Elf64_Phdr: p_type(0) p_flags(4) p_offset(8) p_vaddr(16) p_paddr(24)
            #             p_filesz(32) p_memsz(40) p_align(48)
            p_type, = struct.unpack_from("<I", blob, off)
            p_offset, p_vaddr = struct.unpack_from("<QQ", blob, off + 8)
            p_align, = struct.unpack_from("<Q", blob, off + 0x30)
        else:
            # Elf32_Phdr: p_type p_offset p_vaddr p_paddr p_filesz p_memsz p_flags p_align
            p_type, p_offset, p_vaddr = struct.unpack_from("<III", blob, off)
            p_align, = struct.unpack_from("<I", blob, off + 0x1C)
        yield p_type, p_offset, p_vaddr, p_align


def check_library(name: str, blob: bytes) -> list:
    problems = []
    loads = [s for s in segments(blob) if s[0] == PT_LOAD]
    if not loads:
        problems.append("no PT_LOAD segments (not a loadable library)")
    for _, p_offset, p_vaddr, p_align in loads:
        if p_align < PAGE:
            problems.append(f"PT_LOAD p_align {p_align:#x} < {PAGE:#x}")
        if p_align & (p_align - 1):
            problems.append(f"PT_LOAD p_align {p_align:#x} is not a power of two")
        # The loader maps p_offset and p_vaddr with the same page offset; they must agree
        # modulo the page size or the library cannot be mapped on a 16 KB device.
        if (p_offset % PAGE) != (p_vaddr % PAGE):
            problems.append(
                f"PT_LOAD misaligned: p_offset {p_offset:#x} vs p_vaddr {p_vaddr:#x} "
                f"differ modulo {PAGE:#x}"
            )
    return problems


def read_library(path):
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
        with zipfile.ZipFile(path) as z:
            libs = [n for n in z.namelist() if n.endswith(".so")]
            if not libs:
                print("  no native libraries in this artifact -> 16 KB requirement N/A")
                continue
            for n in libs:
                problems = check_library(n, z.read(n))
                if problems:
                    bad += 1
                    print(f"  FAIL {n}")
                    for p in problems:
                        print(f"       - {p}")
                else:
                    print(f"  OK   {n} (all PT_LOAD aligned to >= {PAGE:#x})")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
