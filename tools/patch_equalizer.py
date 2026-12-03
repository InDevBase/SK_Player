import io

p = 'app/src/main/java/com/skplayer/app/ui/PlayerScreen.kt'
s = io.open(p, encoding='utf-8').read()

# imports
for old, new in [
    ("import androidx.compose.material3.ExperimentalMaterial3Api",
     "import androidx.compose.material3.ExperimentalMaterial3Api\nimport androidx.compose.material3.Slider\nimport androidx.compose.material3.Switch"),
    ("import com.skplayer.app.playback.MediaRequest",
     "import com.skplayer.app.playback.MediaRequest\nimport com.skplayer.app.playback.EqualizerModel\nimport com.skplayer.app.playback.PlatformEqualizer"),
    ("import androidx.compose.ui.unit.dp",
     "import androidx.compose.ui.unit.dp\nimport kotlin.math.roundToInt"),
]:
    if new.split('\n')[-1] not in s:
        s = s.replace(old, new, 1)

# state + lifecycle
s = s.replace("""    val abRepeat = remember { AbRepeatController() }""",
"""    val abRepeat = remember { AbRepeatController() }
    // Platform equalizer: one instance per player screen, attached to the live
    // audio session and released with the player.
    val equalizer = remember { PlatformEqualizer(context) }
    var equalizerSheetOpen by remember { mutableStateOf(false) }
    var equalizerRevision by remember { mutableStateOf(0) }""", 1)

# attach on session change + release on dispose
s = s.replace("""            override fun onIsPlayingChanged(value: Boolean) {""",
"""            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                // Media3 reports the real session; the effect is (re)created here,
                // never guessed, and released when the session goes away.
                equalizer.attachAudioSession(audioSessionId)
                equalizerRevision++
            }

            override fun onIsPlayingChanged(value: Boolean) {""", 1)

s = s.replace("""            savePosition()
            player.setPlaybackSpeed(1f)
            backend.release()""",
"""            savePosition()
            player.setPlaybackSpeed(1f)
            equalizer.release()
            backend.release()""", 1)

# menu entry
s = s.replace("""                                abLabel = abLabel,
                                abEnabled = abEnabled,""",
"""                                equalizerLabel = equalizer.state().presetName,
                                onEqualizer = { equalizerSheetOpen = true },
                                abLabel = abLabel,
                                abEnabled = abEnabled,""", 1)

s = s.replace("""    abLabel: String,
    abEnabled: Boolean,""",
"""    equalizerLabel: String,
    onEqualizer: () -> Unit,
    abLabel: String,
    abEnabled: Boolean,""", 1)

s = s.replace("""            // A-B repeat lives in the existing menu: no new control on the deck.""",
"""            DropdownMenuItem(
                text = { Text("Equalizer · $equalizerLabel") },
                leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onEqualizer()
                },
            )
            // A-B repeat lives in the existing menu: no new control on the deck.""", 1)

# sheet host: place next to the settings sheet host
anchor = """    if (settingsOpen) {"""
if anchor not in s:
    raise SystemExit('settings host anchor missing')
s = s.replace(anchor, """    if (equalizerSheetOpen) {
        // The sheet reads `equalizerRevision` so a change made here (or by a new
        // audio session) is reflected without leaving the sheet.
        EqualizerSheet(
            equalizer = equalizer,
            revision = equalizerRevision,
            onChanged = { equalizerRevision++ },
            onClose = { equalizerSheetOpen = false },
        )
    }

    if (settingsOpen) {""", 1)

# the sheet composable
sheet = '''
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EqualizerSheet(
    equalizer: PlatformEqualizer,
    revision: Int,
    onChanged: () -> Unit,
    onClose: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val state = equalizer.state()
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = Panel,
        contentColor = TextPrimary,
        scrimColor = Color(0x99040A14),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(GlassBorder)) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Equalizer", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (equalizer.isAttached()) {
                            "Applies to this device's audio output"
                        } else {
                            equalizer.lastError ?: "Available once audio starts"
                        },
                        color = TextSecondary,
                        fontSize = 12.sp,
                    )
                }
                Switch(
                    checked = state.enabled,
                    onCheckedChange = {
                        equalizer.setEnabled(it)
                        onChanged()
                    },
                    enabled = equalizer.isAttached(),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "PRESETS",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
            )
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EqualizerModel.PRESETS.forEach { preset ->
                    ChoicePill(
                        label = preset.name,
                        selected = state.presetName == preset.name,
                        onClick = {
                            equalizer.setPreset(preset.name)
                            onChanged()
                        },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            EqualizerModel.CENTER_FREQUENCIES_HZ.forEachIndexed { index, hz ->
                val gain = state.gainsDb.getOrElse(index) { 0 }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (hz >= 1000) "${hz / 1000}k" else "$hz",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.width(38.dp),
                    )
                    Slider(
                        value = gain.toFloat(),
                        onValueChange = {
                            equalizer.setBandGain(index, it.roundToInt())
                            onChanged()
                        },
                        valueRange = EqualizerModel.MIN_GAIN_DB.toFloat()..EqualizerModel.MAX_GAIN_DB.toFloat(),
                        steps = EqualizerModel.MAX_GAIN_DB * 2 - 1,
                        modifier = Modifier.weight(1f),
                        enabled = equalizer.isAttached() && state.enabled,
                    )
                    Text(
                        "${if (gain > 0) "+" else ""}$gain dB",
                        color = TextPrimary,
                        fontSize = 11.sp,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(52.dp),
                    )
                }
            }
            Text(
                "Gains are clamped to ±12 dB and mapped to this device's own bands.",
                color = TextSecondary.copy(alpha = 0.75f),
                fontSize = 10.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}
'''
s = s.rstrip('\n') + '\n' + sheet
io.open(p, 'w', encoding='utf-8').write(s)
print('equalizer wired')
