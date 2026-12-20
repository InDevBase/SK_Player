# Resume-store mismatch evidence (local Android 11 emulator, RC1 APK)

Repro: removed `shared_prefs/sk_positions.xml`, launched MainActivity, opened Movies and played
`long_60s.mp4` (content://media/external/video/media/53) for ~7 s, pressed Back to Library.

Observed:
- `shared_prefs/` list: sk_player_p4.xml, sk_player_queue.xml, sk_player_sync.xml, sk_session.xml,
  skplayer_library.xml — **no sk_positions.xml** (see evidence.txt).
- `sk_player_p4.xml` contains `pos:content://media/external/video/media/53 value="16552"`.
- Home UI tree texts after returning: Folder/Movies/P6Bulk/SKFixtures and header — **no
  "Continue watching"**.
- Movies UI tree: `long_60s.mp4` row shows `480p · 22.0 MB · 6 days ago` — **no remaining-time
  overlay**.
- Screenshots: ../library/screens/15-home-continue-watching.png, 16-folder-progress.png.

Root cause: Player4State writes Player4Prefs (raw-URI keys in sk_player_p4.xml); Library reads
PlaybackHistory (hashed h_<sha256> keys in sk_positions.xml). See PHASE2_UX_AUDIT.md F1 and
PHASE2_JANK_RESUME_INVESTIGATION.md §1.
