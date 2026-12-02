import io, re

# ---- fix 1: the ELF parser read p_flags as p_offset for 64-bit ELF (audit R7-02) ----
p = 'tools/check_16kb.py'
s = io.open(p, encoding='utf-8').read()
old = '''    for i in range(e_phnum):
        off = e_phoff + i * e_phentsize
        p_type, p_offset, p_vaddr = struct.unpack_from("<III", blob, off)
        if is64:
            p_align, = struct.unpack_from("<Q", blob, off + 0x30)
        else:
            p_align, = struct.unpack_from("<I", blob, off + 0x1C)
        yield p_type, p_offset, p_vaddr, p_align'''
new = '''    for i in range(e_phnum):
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
        yield p_type, p_offset, p_vaddr, p_align'''
assert old in s
io.open(p, 'w', encoding='utf-8').write(s.replace(old, new, 1))

# ---- fix 2: Media3 opt-in markers on the new MainActivity lifecycle hooks (R7-03) ----
p = 'app/src/main/java/com/skplayer/app/MainActivity.kt'
s = io.open(p, encoding='utf-8').read()
if 'import androidx.media3.common.util.UnstableApi' not in s:
    s = s.replace('import com.skplayer.app.playback.EngineRelease\n', '')
    s = s.replace('import com.skplayer.app.playback.PlaybackEngineHolder',
                  'import androidx.media3.common.util.UnstableApi\nimport com.skplayer.app.playback.PlaybackEngineHolder', 1)
if '@OptIn(UnstableApi::class)' not in s:
    # opt in for the whole class: the engine holder and its player are Media3 unstable API
    s = s.replace('class MainActivity :', '@OptIn(UnstableApi::class)\nclass MainActivity :', 1)
io.open(p, 'w', encoding='utf-8').write(s)
print("ELF parser fixed; MainActivity opts in to the Media3 unstable API it already uses")
