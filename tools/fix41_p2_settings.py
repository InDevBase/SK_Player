import io

# ---------------- version migration 4.1.0 / 28 ----------------
p = 'app/build.gradle.kts'
s = io.open(p, encoding='utf-8').read()
s = s.replace('        versionCode = 27', '        versionCode = 28', 1)
s = s.replace('        versionName = "4.0.0"', '        versionName = "4.1.0"', 1)
io.open(p, 'w', encoding='utf-8').write(s)

# the in-app legal screen shows the version, keep it truthful
p = 'app/src/main/java/com/skplayer/app/ui/AboutLegal.kt'
s = io.open(p, encoding='utf-8').read()
s = s.replace('const val VERSION = "4.0.0"', 'const val VERSION = "4.1.0"', 1)
io.open(p, 'w', encoding='utf-8').write(s)

# ---------------- P2: one compact sorting action instead of five rows ----------------
p = 'app/src/main/java/com/skplayer/app/ui/LibraryScreen.kt'
s = io.open(p, encoding='utf-8').read()

start = s.index('                SettingsSectionLabel("Sort videos")')
end = s.index('                }\n', s.index('                            }\n                        }\n                    }\n                }\n', start)) + len('                }\n')

new_block = '''                // P2 (4.1): the five permanent sorting rows are gone. One row shows the
                // current order and opens a compact selector only when the user asks for it,
                // so Settings no longer dedicates half a screen to a rarely changed control.
                SettingsSectionLabel("Library")
                var sortPickerOpen by remember { mutableStateOf(false) }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(PanelSoft)
                        .border(1.dp, GlassBorder, RoundedCornerShape(16.dp)),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable(onClickLabel = "Choose sort order") { sortPickerOpen = true }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Sort videos",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            sortMode.label,
                            color = Accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("\\u203A", color = TextSecondary, fontSize = 18.sp)
                    }
                }
                if (sortPickerOpen) {
                    ModalBottomSheet(
                        onDismissRequest = { sortPickerOpen = false },
                        containerColor = Panel,
                        contentColor = TextPrimary,
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    ) {
                        Text(
                            "Sort videos",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 20.dp, bottom = 8.dp),
                        )
                        LibrarySort.entries.forEach { option ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable(onClickLabel = option.label) {
                                        sortPickerOpen = false
                                        onSort(option)
                                    }
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    option.label,
                                    color = if (option == sortMode) Accent else TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = if (option == sortMode) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                if (option == sortMode) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = Accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
'''
s = s[:start] + new_block + s[end:]
io.open(p, 'w', encoding='utf-8').write(s)
print("version 4.1.0/28 set; settings sorting collapsed into one action + sheet")
