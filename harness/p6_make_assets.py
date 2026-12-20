#!/usr/bin/env python3
"""Assemble the RC1 evidence archives and SHA256SUMS in artifacts/4.2/release-rc1/."""
import hashlib
import pathlib
import zipfile

ROOT = pathlib.Path('/home/ubuntu/SK-4.2')
OUT = ROOT / 'artifacts/4.2/release-rc1'
OUT.mkdir(parents=True, exist_ok=True)


def add_tree(z: zipfile.ZipFile, base: pathlib.Path, arc_prefix: str, include=None):
    for p in sorted(base.rglob('*')):
        if not p.is_file():
            continue
        rel = p.relative_to(base).as_posix()
        if include and not include(rel):
            continue
        z.write(p, f'{arc_prefix}/{rel}')


# ---- audit reports ----
audit_zip = OUT / 'sk-4.2-rc1-audit-reports.zip'
with zipfile.ZipFile(audit_zip, 'w', zipfile.ZIP_DEFLATED) as z:
    docs = ROOT / 'docs/4.2'
    for name in [
        'AUDIT_FIX_HISTORY.md', 'GLM_AUDIT_FINDINGS.md', 'COMPLETE_FEATURE_INVENTORY.md',
        'FEATURE_MATRIX_RC1.md', 'PERFORMANCE_REPORT.md', 'LONGRUN_REPORT.md',
        'REAL_MEDIA_INTEGRATION.md', 'RELEASE_NOTES_V4.2.0_RC1.md', 'RC1_VERIFICATION.md',
        'TEST_MATRIX.md', 'AUTONOMOUS_WORK_PROGRESS.md', 'EVIDENCE_MANIFEST.md',
    ]:
        if (docs / name).exists():
            z.write(docs / name, f'docs/4.2/{name}')
    add_tree(z, docs / 'audit', 'docs/4.2/audit',
             include=lambda r: r.endswith('.md') or r.endswith('.log') or r in ('state.json',))

# ---- test evidence ----
evidence_zip = OUT / 'sk-4.2-rc1-test-evidence.zip'
with zipfile.ZipFile(evidence_zip, 'w', zipfile.ZIP_DEFLATED) as z:
    p6 = ROOT / 'research/4.2-evidence/p6'
    add_tree(z, p6, 'research/4.2-evidence/p6',
             include=lambda r: not r.startswith('screens/') and not r.endswith('.png'))
    p4 = ROOT / 'research/4.2-evidence/p4'
    z.write(p4 / 'hit-tests.tsv', 'research/4.2-evidence/p4/hit-tests.tsv')
    z.write(p4 / 'land-toolbar.tsv', 'research/4.2-evidence/p4/land-toolbar.tsv')
    p5 = ROOT / 'research/4.2-evidence/p5'
    z.write(p5 / 'media-suite.tsv', 'research/4.2-evidence/p5/media-suite.tsv')
    for f in sorted((ROOT / 'app/build/test-results/testDebugUnitTest').glob('*.xml')):
        z.write(f, f'unit-test-results/{f.name}')

# ---- SHA256SUMS for release binaries ----
assets = [
    'sk-player-4.2-rc.1.apk', 'sk-4.2-rc1-walkthrough.mp4', 'sk-4.2-rc1-picker-demo.mp4',
    'sk-4.2-rc1-screenshots.zip', 'mx-vs-sk-integrated-4.2.pdf',
    'sk-4.2-rc1-audit-reports.zip', 'sk-4.2-rc1-test-evidence.zip',
]
lines = []
for name in assets:
    p = OUT / name
    h = hashlib.sha256(p.read_bytes()).hexdigest()
    lines.append(f'{h}  {name}  ({p.stat().st_size} bytes)')
    print(f'{h}  {name}  ({p.stat().st_size} bytes)')
(OUT / 'SHA256SUMS.txt').write_text('\n'.join(lines) + '\n')
