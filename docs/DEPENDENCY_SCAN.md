# DEPENDENCY VULNERABILITY SCAN — 4.0

Scan executed in this environment against the **live OSV advisory API**
(`https://api.osv.dev/v1/querybatch`, Google's Open Source Vulnerabilities database),
not against a bundled or fabricated list.

- Query set: `verification/osv-queries.json` (13 direct dependencies, Maven ecosystem)
- Raw response: `verification/osv-scan-raw.json`
- HTTP status: **200**
- Result: **13 packages queried, 0 advisories returned**

| Package | Version | Advisories |
|---|---|---|
| androidx.media3:media3-exoplayer | 1.4.1 | 0 |
| androidx.media3:media3-session | 1.4.1 | 0 |
| androidx.media3:media3-ui | 1.4.1 | 0 |
| androidx.media3:media3-common | 1.4.1 | 0 |
| androidx.core:core-ktx | 1.13.1 | 0 |
| androidx.activity:activity-compose | 1.9.2 | 0 |
| androidx.lifecycle:lifecycle-runtime-compose | 2.8.6 | 0 |
| androidx.compose.ui:ui | 1.7.3 | 0 |
| androidx.compose.material3:material3 | 1.3.0 | 0 |
| org.jetbrains.kotlin:kotlin-stdlib | 2.0.20 | 0 |
| org.jetbrains.kotlinx:kotlinx-coroutines-android | 1.8.1 | 0 |
| junit:junit | 4.13.2 | 0 |
| androidx.test.ext:junit | 1.2.1 | 0 |

## Honest limits of this result

- **Coverage is not complete.** OSV's Maven coverage for AndroidX is partial; a clean
  answer means "no advisory is recorded for this coordinate and version", not "this
  artefact is provably free of vulnerabilities".
- Transitive dependencies are not in the query set. `gradle.lockfile`-based scanning
  (enabled in `.github/workflows/dependency-scan.yml` via `osv-scanner`) covers them.
- No CVE scanner binary exists in this container, which is exactly why the scan is
  also wired into CI: the weekly job plus the fallback API query keeps this evidence
  current rather than a one-off snapshot.

## Repeatability

```bash
curl -sS -X POST -d @verification/osv-queries.json \
  https://api.osv.dev/v1/querybatch -o verification/osv-scan-raw.json
```

The CI workflow fails the build when any advisory is returned, so a regression cannot
pass unnoticed.
