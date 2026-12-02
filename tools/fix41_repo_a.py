import io

p = 'app/src/main/java/com/skplayer/app/data/VideoRepository.kt'
s = io.open(p, encoding='utf-8').read()

# ---------- 1. typed failure reasons (D-03/D-04) ----------
s = s.replace('''object VideoRepository {''', '''/**
 * Why a library scan produced no usable list (audit 4.1, D-03/D-04).
 *
 * The UI used to show one generic "check storage permission" message for every failure,
 * because the repository threw a single `IllegalStateException` and swallowed the real
 * exception with `runCatching { }.getOrNull()`. These reasons let the screen say what
 * actually went wrong and offer the right action.
 */
enum class LibraryFailureReason {
    /** The app may not read media: permission missing, revoked, or partial access lost. */
    PERMISSION,

    /** MediaStore answered with an error or threw while reading rows. */
    QUERY_FAILED,

    /** The scan could not be started (no resolver, no volume on this device). */
    UNAVAILABLE,
}

class LibraryScanException(val reason: LibraryFailureReason, cause: Throwable? = null) :
    Exception(reason.name, cause)

object VideoRepository {''', 1)

# ---------- 2. classify instead of swallowing (D-04) ----------
old = '''        fun query(selection: String?) = runCatching {
            context.contentResolver.query(collection, projection, selection, null, sortOrder)
        }.getOrNull()

        val cursor = (
            query(pendingSelection) ?: run {
                // Some providers reject IS_PENDING; fall back to an unfiltered scan.
                if (pendingSelection != null) query(null) else null
            }
            ) ?: throw IllegalStateException("The media library could not be read")'''
new = '''        fun query(selection: String?): android.database.Cursor? =
            context.contentResolver.query(collection, projection, selection, null, sortOrder)

        // The first attempt keeps the diagnostic, so a permission problem can be told apart
        // from an empty provider (D-04: the old code returned null and lost the cause).
        val firstFailure: Throwable?
        val cursor: android.database.Cursor?
        try {
            cursor = query(pendingSelection)
            firstFailure = null
        } catch (security: SecurityException) {
            throw LibraryScanException(LibraryFailureReason.PERMISSION, security)
        } catch (failure: Throwable) {
            // Some providers reject IS_PENDING; retry unfiltered before giving up.
            val retry = if (pendingSelection != null) {
                try {
                    query(null)
                } catch (retryFailure: Throwable) {
                    throw classify(retryFailure)
                }
            } else {
                null
            }
            if (retry == null) throw classify(failure)
            firstFailure = failure
            return@let readRows(context, collection, retry)
        }
        if (cursor == null) {
            throw LibraryScanException(
                LibraryFailureReason.UNAVAILABLE,
                IllegalStateException("provider returned no cursor"),
            )
        }'''
assert old in s
s = s.replace(old, new, 1)
io.open(p, 'w', encoding='utf-8').write(s)
print("first stage rewritten (partial; row loop handled next)")
