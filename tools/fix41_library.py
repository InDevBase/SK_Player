import io

p = 'app/src/main/java/com/skplayer/app/ui/LibraryScreen.kt'
s = io.open(p, encoding='utf-8').read()

# ---- 1. typed error state ----
s = s.replace(
    "    var loadError by remember { mutableStateOf(false) }",
    "    var loadError by remember { mutableStateOf<LibraryFailureReason?>(null) }",
    1,
)
s = s.replace("                loadError = false\n", "                loadError = null\n")
s = s.replace("        loadError = false\n", "        loadError = null\n")

# ---- 2. keep usable data on a failed refresh; record the real reason ----
old = '''        }.onSuccess {
            videos = it
            refreshError = false
        }.onFailure { loadError = true }
        loading = false'''
new = '''        }.onSuccess {
            videos = it
            refreshError = false
            loadError = null
        }.onFailure { failure ->
            val reason = (failure as? LibraryScanException)?.reason
                ?: LibraryFailureReason.QUERY_FAILED
            // Audit 4.1 (D-01): a failed rescan must not throw away a library the user can
            // still browse. The full-screen error is only shown when there is nothing to show.
            if (videos.isEmpty()) {
                loadError = reason
            } else {
                refreshError = true
            }
        }
        loading = false'''
assert old in s
s = s.replace(old, new, 1)

# ---- 3. precedence: error only when there is no data, and it names the real cause ----
old = '''                    loadError -> ErrorState(onRetry = { refreshKey++ })'''
new = '''                    loadError != null && videos.isEmpty() -> ErrorState(
                        reason = loadError ?: LibraryFailureReason.QUERY_FAILED,
                        onRetry = {
                            loadError = null
                            refreshKey++
                        },
                    )'''
assert old in s
s = s.replace(old, new, 1)

# ---- 4. the action reflects the reason instead of always blaming permissions ----
old = '''        Text("Could not load videos", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)'''
assert old in s
io.open(p, 'w', encoding='utf-8').write(s)
print("library screen: typed reasons, data preserved on refresh failure")
