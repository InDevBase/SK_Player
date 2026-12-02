import io

# ---------- F1: never create a player during service destruction ----------
p = 'app/src/main/java/com/skplayer/app/service/PlaybackService.kt'
s = io.open(p, encoding='utf-8').read()
old = """        // The engine is process-scoped; releasing it here is what makes "background
        // audio off" stop when the service goes away.
        PlaybackEngineHolder.get(this).release()"""
new = """        // The engine is process-scoped; releasing it here is what makes "background
        // audio off" stop when the service goes away. `peek()` is mandatory: `get()`
        // would *create* a player while the service is being destroyed (audit).
        PlaybackEngineHolder.peek()?.release()"""
if old in s:
    s = s.replace(old, new, 1)
else:
    raise SystemExit('service onDestroy block missing')
io.open(p, 'w', encoding='utf-8').write(s)
print('F1 fixed: service destruction uses peek()')

# ---------- F2: private preferences excluded from backup ----------
for path in ['app/src/main/res/xml/backup_rules.xml', 'app/src/main/res/xml/data_extraction_rules.xml']:
    t = io.open(path, encoding='utf-8').read()
    # queue holds raw media URIs; sync/ab-repeat hold per-media keys
    additions = [
        '<exclude domain="sharedpref" path="sk_player_queue.xml" />',
        '<exclude domain="sharedpref" path="sk_player_sync.xml" />',
        '<exclude domain="sharedpref" path="sk_player_ab_repeat.xml" />',
    ]
    if 'sk_player_queue.xml' not in t:
        if '<full-backup-content>' in t:
            t = t.replace('</full-backup-content>',
                          '\n'.join('    ' + a for a in additions) + '\n</full-backup-content>', 1)
        else:
            # data_extraction_rules: add to both cloud-backup and device-transfer
            for block in ['</cloud-backup>', '</device-transfer>']:
                t = t.replace(block, '\n'.join('        ' + a for a in additions) + '\n    ' + block, 1)
        io.open(path, 'w', encoding='utf-8').write(t)
print('F2 fixed: queue/sync/ab preferences excluded from backup')
