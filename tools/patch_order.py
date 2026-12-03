import io

p = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
s = io.open(p, encoding='utf-8').read()

decl = """    // Subtitle timing: persisted per media under a hashed key and read live by the
    // decoder wrapper, so a change applies to the next cue without a reload.
    var subtitleOffsetMs by remember(uri) {
        mutableStateOf(
            context.getSharedPreferences("sk_player_sync", Context.MODE_PRIVATE)
                .getLong(SyncOffsetPolicy.key(uri.toString(), SyncTarget.SUBTITLE), 0L),
        )
    }
    var subtitleSyncSheetOpen by remember { mutableStateOf(false) }
"""
if decl not in s:
    raise SystemExit('subtitle offset decl missing')
s = s.replace(decl, "", 1)

anchor = "    val backend = remember { Media3Backend(context, subtitleOffsetMs = { subtitleOffsetMs }) }"
if anchor not in s:
    raise SystemExit('backend anchor missing')
s = s.replace(anchor, decl + anchor, 1)

if "import androidx.compose.foundation.layout.ColumnScope" not in s:
    s = s.replace("import androidx.compose.foundation.layout.Column",
                  "import androidx.compose.foundation.layout.Column\nimport androidx.compose.foundation.layout.ColumnScope", 1)

io.open(p, 'w', encoding='utf-8').write(s)
print('order fixed')
