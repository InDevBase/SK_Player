import io

p = 'app/src/main/java/com/skplayer/app/ui/LibraryScreen.kt'
s = io.open(p, encoding='utf-8').read()

# ---------- V01: the toolbar title truncated to "SK Pl..." ----------
old = '''                        Column(Modifier.weight(1f, fill = false)) {
                            Text(
                                titleText,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )'''
new = '''                        // V01: `weight(1f, fill = false)` let the title be squeezed until only
                        // "SK Pl..." fitted. The text column now owns the remaining width, the
                        // logo is smaller and the title uses the compact title style, so the
                        // brand stays readable next to the action icons on narrow screens.
                        Column(Modifier.weight(1f)) {
                            Text(
                                titleText,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )'''
assert old in s
s = s.replace(old, new, 1)

# ---------- V02 + V05: duplicate heading and duplicated sorting control ----------
start = s.index('                // P2 (4.1): the five permanent sorting rows are gone.')
end = s.index('                SettingsSectionLabel("Library", top = 22.dp)')
removed = s[start:end]
assert 'Sort videos' in removed and len(removed) > 500
s = s[:start] + '''                // V02/V05: this block carried a second "Library" heading directly above the
                // real one, and duplicated the sort order that the library toolbar already
                // exposes. One compact control in the toolbar is enough; Settings keeps only
                // the folder, history and file controls that have no other home.
''' + s[end:]
io.open(p, 'w', encoding='utf-8').write(s)
print("V01 toolbar title, V02 duplicate heading and V05 duplicated sorting control fixed")
