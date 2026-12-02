# ROOT CAUSE ANALYSIS — "Download shows 2 videos, opening it says 'Could not load videos'"

Version: SK Player 4.1.0-dev · Branch `develop/4.1` · Reported on a physical device with the
storage permission already granted.

## Symptom

The library home listed a **Download** folder with a count of 2. Opening that folder showed a
full-screen error: *"Could not load videos / Check storage permission and try again."* The
permission was granted, and the counts themselves proved that a scan had succeeded earlier.

## What the code actually did

1. `VideoRepository.loadVideos()` queried `MediaStore.Video.Media` and then called
   **`getColumnIndexOrThrow`** for nine columns, including `DURATION`, `SIZE`, `WIDTH`,
   `HEIGHT`, `BUCKET_DISPLAY_NAME` and `BUCKET_ID`.
2. Those columns are **optional**. Several OEM providers — and the Download volume on some
   Android 13/14 builds — omit one or more of them. `getColumnIndexOrThrow` throws
   `IllegalArgumentException`, which aborted the **entire scan**, not just the affected field.
3. The exception was funnelled through `runCatching { … }.onFailure { loadError = true }`, so the
   screen only learned "something failed".
4. `LibraryScreen` rendered the failure as a **full-screen** state with the single string
   "Check storage permission and try again", regardless of the real cause, and it rendered that
   state with **higher precedence than the data it already had**.

The combination explains the report exactly: the counts the owner saw came from a successful
scan (or the persisted cache); the failure came later, from a scan in which one optional column
was missing or the provider rejected the `IS_PENDING` selection; and the UI then blamed
permissions and hid the folder.

## Contributing defects

| ID | Defect | Effect |
|---|---|---|
| **D-01** | A failed rescan replaced usable, already-loaded data with a full-screen error | The user loses a working library over a transient failure |
| **D-02** | `getColumnIndexOrThrow` on optional MediaStore columns aborted the whole scan | One missing column = empty library |
| **D-03** | One generic message for every failure, always naming permissions | The real cause was never visible; this is why the bug looked like a permission problem |
| **D-04** | `runCatching { }.getOrNull()` discarded the exception type | The UI could not distinguish permission from query failure even in principle |

## Fix (see BUG_FIX_REPORT.md)

- Only `_ID` is required; every other column is read with `getColumnIndex` and falls back to a
  sensible default when absent.
- Each row is mapped inside `runCatching`, so one unreadable row cannot cost the user the rest
  of the library; a scan that reads zero rows out of many is still reported as a failure.
- Failures are typed: `LibraryFailureReason.PERMISSION | QUERY_FAILED | UNAVAILABLE`, derived by
  the pure, unit-tested `LibraryFailures.reasonFor`.
- The screen shows the full-screen error **only when there is no data**; a failed refresh keeps
  the library and shows the existing inline refresh warning with a working Retry.
- The error screen names the actual cause and offers Retry; permission-denial still routes to
  the permission flow.

## Verification status

- Unit tests: `LibraryAccessTest` (folder identity with missing metadata, classification) —
  part of the 304/304 passing suite.
- **Runtime verification on an emulator and on the owner's device: BLOCKED** in this
  environment (no KVM, no device). The fix is a source-level correction of a defect whose
  mechanism is visible in the code and pinned by tests; it is **not** confirmed to have
  reproduced-and-cleared on hardware, and is reported as such.
