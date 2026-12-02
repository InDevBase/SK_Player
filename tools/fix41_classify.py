import io

p = 'app/src/main/java/com/skplayer/app/data/VideoRepository.kt'
s = io.open(p, encoding='utf-8').read()

if 'object LibraryFailures' not in s:
    s = s.replace('''class LibraryScanException(val reason: LibraryFailureReason, cause: Throwable? = null) :
    Exception(reason.name, cause)''', '''class LibraryScanException(val reason: LibraryFailureReason, cause: Throwable? = null) :
    Exception(reason.name, cause)

/** Pure mapping from a thrown error to the reason the UI shows (unit-tested). */
object LibraryFailures {
    fun reasonFor(failure: Throwable): LibraryFailureReason = when (failure) {
        is LibraryScanException -> failure.reason
        is SecurityException -> LibraryFailureReason.PERMISSION
        is NullPointerException -> LibraryFailureReason.UNAVAILABLE
        else -> LibraryFailureReason.QUERY_FAILED
    }
}''', 1)

    s = s.replace('''    private fun classify(failure: Throwable): LibraryScanException = LibraryScanException(
        if (failure is SecurityException) LibraryFailureReason.PERMISSION
        else LibraryFailureReason.QUERY_FAILED,
        failure,
    )''', '''    private fun classify(failure: Throwable): LibraryScanException =
        LibraryScanException(LibraryFailures.reasonFor(failure), failure)''', 1)

io.open(p, 'w', encoding='utf-8').write(s)
assert 'object LibraryFailures' in io.open(p, encoding='utf-8').read()
print("classification extracted")
