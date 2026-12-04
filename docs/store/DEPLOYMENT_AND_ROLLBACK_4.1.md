# SK Player 4.1 — deployment and rollback plan

Applies to `com.skplayer.app`, versionName 4.1.0, versionCode 28. Nothing in this document has been
executed against Google Play: no upload, no rollout and no store change was made from this
environment.

## 1. Deployment path

| Step | Action | Gate |
|---|---|---|
| 1 | Upload `SK-Player-4.1.0-rc1-release.aab` to the **internal testing** track | `jarsigner -verify` passes; certificate fingerprint matches the upload key |
| 2 | Install from internal testing on 2–3 devices | `DEVICE_ACCEPTANCE_CHECKLIST.md` sections 1–4 signed off |
| 3 | Promote to **closed testing** (small group) | No crash-free-session regression in Play vitals after 48 h |
| 4 | Promote to **production, staged rollout 5 %** | Store listing, Data Safety form and content rating unchanged and accepted |
| 5 | Raise the rollout 5 % → 25 % → 50 % → 100 % | Crash-free users ≥ 99.5 %, ANR rate ≤ 0.4 %, no new top crash |
| 6 | Monitor for 72 h at 25 % before widening | Same thresholds |

Version codes are already ordered: 3.5.1 = **26**, 4.0 dev = 27 (never published), 4.1 = **28**.
Any follow-up fix must use **29** or higher.

## 2. What would make us halt

- Crash-free users below 99.5 %, or a new crash cluster above 0.1 % of sessions.
- Playback failures on the top devices (Media3 decoder errors, audio focus loops).
- The Download folder grant not persisting on Android 13/14 devices.
- Background playback being killed by Doze on mainstream devices.

## 3. Rollback

**Play Console, production**

1. **Halt the rollout** (Release → *Halt rollout*). Devices that already installed 4.1 keep working;
   no further devices receive it.
2. If the defect is severe, publish a hotfix with `versionCode 29` — Play does not allow lowering
   the version code of a published release.
3. **Full rollback is not possible once 4.1 has served production users**: Google Play forbids
   re-publishing 3.5.1 (versionCode 26). The only "back to safety" move is a hotfix. This is why
   the staged rollout exists.

**Play Console, testing tracks**

Internal and closed tracks can be rolled back by uploading an older, correctly-versioned build
(`versionCode` must still increase) or by re-promoting the previous testing release.

**Repository**

```bash
git checkout develop/4.1
git log --oneline -20                 # every milestone is a commit
git revert <bad-commit>               # or: git reset --hard <last-good>
./gradlew -Pandroid.aapt2FromMavenOverride=/opt/android-aapt2/aapt2 \
  testDebugUnitTest lintDebug assembleRelease bundleRelease
```

`main` (`2d60862`), tag `3.5-rc3-baseline` and branch `release/3.5.1-playstore` are untouched
fallbacks: the published 3.5.1 build can always be rebuilt from them, though it cannot be
re-published to Play.

**User data**

The app stores everything locally (preferences + MediaStore reads). There is no server, no account
and no cloud sync, so a rollback never strands user data: 4.1 reads the same keys as 3.5.1 and
ignores anything it does not know.

## 4. Key management

- The upload key lives outside the repository (`~/.sk-keys/sk-upload.jks`, mode 0600) with two
  offline backups expected by the owner.
- If the upload key is lost: request an **upload key reset** in Play Console. The app signing key is
  held by Google, so installed users are unaffected.
- The app signing key is never present in this environment and must never be created here.

## 5. Post-release monitoring

| Signal | Where | Threshold |
|---|---|---|
| Crash-free users | Play Console → Vitals | ≥ 99.5 % |
| ANR rate | Play Console → Vitals | ≤ 0.4 % |
| Slow start (> 5 s cold) | Play Console → Vitals | ≤ 1 % |
| Playback error reports | owner inbox `sk@vizhi.me` | triage within 48 h |
| 1-star reviews mentioning playback | Play Console | triage weekly |
