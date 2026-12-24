#!/usr/bin/env python3
"""Emuly Android 16 real-device test for the native B2 checkpoint.

Runs on the Emuly phone (default phone-vivid-whale), records the screen, captures
screenshots, and writes research/4.2-evidence/b2-native/emuly-tests.tsv.

Prerequisites on the phone:
- APK com.skplayer.app.preview installed.
- Fixtures under /sdcard/Movies/B2OwnerTest: ClipOne.mp4 (20 s), ClipOne.srt, B2Temp.mp4 (20 s)
  and /sdcard/Movies/B2AutoTest: B2AutoA.mp4, B2AutoB.mp4 (3 s each), scanned by MediaStore.
Credentials are read from ~/.config/emuly/key or EMULY_KEY; nothing is printed.
"""
import json
import os
import sys
import time
import traceback
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "research/4.2-evidence/b2-native"
SCREENS = OUT / "screens"
SCREENS.mkdir(parents=True, exist_ok=True)
BASE = os.environ.get("EMULY_BASE_URL", "https://emuly.xyz")
PHONE = os.environ.get("EMULY_PHONE", "phone-vivid-whale")
KEY = os.environ.get("EMULY_KEY") or Path("~/.config/emuly/key").expanduser().read_text().strip()
PKG = "com.skplayer.app.preview"
MAIN = f"{PKG}/com.skplayer.app.MainActivity"
PLAYER = f"{PKG}/com.skplayer.app.ui.player4.Player4Activity"
RESULTS = []


def req(method, path, data=None, raw=False, timeout=120):
    headers = {"Authorization": "Bearer " + KEY}
    body = data
    if data is not None and not isinstance(data, (bytes, bytearray)):
        body = json.dumps(data).encode()
        headers["Content-Type"] = "application/json"
    import urllib.error
    last = None
    for attempt in range(6):
        request = urllib.request.Request(BASE + path, data=body, headers=headers, method=method)
        try:
            with urllib.request.urlopen(request, timeout=timeout) as response:
                payload = response.read()
                if raw:
                    return payload
                text = payload.decode()
                return json.loads(text) if text[:1] in "{[" else text
        except urllib.error.HTTPError as ex:
            if ex.code not in (409, 429, 500, 502, 503, 504):
                raise
            last = ex
        except Exception as ex:
            last = ex
        time.sleep(1.2 * (attempt + 1))
    raise last


def adb(*args, timeout=60):
    return req("POST", f"/v1/phones/{PHONE}/adb", {"args": list(args), "timeout_s": timeout})


def sh(*args, timeout=60):
    return adb("shell", *args, timeout=timeout)


def sh_out(*args):
    return (sh(*args) or {}).get("stdout", "")


def nodes():
    try:
        return req("GET", f"/v1/phones/{PHONE}/ui?all=1").get("nodes", [])
    except Exception:
        return []


def find(text=None, desc=None, contains=None, cls_not=None):
    for node in nodes():
        t = node.get("text", "")
        d = node.get("desc", "")
        c = node.get("class", "")
        if cls_not and cls_not in c:
            continue
        if (text is not None and t == text) or (desc is not None and d == desc):
            return node
        if contains is not None and contains in t:
            return node
    return None


def wait_for(predicate, timeout=10.0, interval=0.4):
    end = time.time() + timeout
    while time.time() < end:
        hit = predicate()
        if hit:
            return hit
        time.sleep(interval)
    return None


def wait_text(text, timeout=10.0):
    return wait_for(lambda: find(text=text), timeout)


def wait_desc(desc, timeout=10.0):
    return wait_for(lambda: find(desc=desc), timeout)


def tap_node(node, settle=0.6):
    if not node:
        return False
    x, y = node.get("tap") or node.get("center") or [0, 0]
    sh("input", "tap", str(x), str(y))
    time.sleep(settle)
    return True


def tap(text=None, desc=None, contains=None, cls_not=None, settle=0.6):
    node = wait_for(lambda: find(text=text, desc=desc, contains=contains, cls_not=cls_not), 8)
    if not node:
        raise AssertionError(f"missing node text={text!r} desc={desc!r} contains={contains!r}")
    tap_node(node, settle)
    return node


def long_press_desc(desc):
    node = wait_desc(desc, 8)
    if not node:
        raise AssertionError(f"missing long-press node {desc!r}")
    x, y = node["tap"]
    sh("input", "swipe", str(x), str(y), str(x), str(y), "900")
    time.sleep(0.8)
    return node


def type_into(node, text, clear=False):
    x, y = node["tap"]
    sh("input", "tap", str(x), str(y))
    time.sleep(0.4)
    if clear:
        sh("input", "keyevent", "KEYCODE_MOVE_END")
        for _ in range(28):
            sh("input", "keyevent", "KEYCODE_DEL")
    if text:
        sh("input", "text", text)
        time.sleep(0.4)
    sh("input", "keyevent", "KEYCODE_BACK")
    time.sleep(0.5)


def shot(name):
    path = SCREENS / name
    data = req("GET", f"/v1/phones/{PHONE}/screenshot", raw=True, timeout=90)
    path.write_bytes(data)
    return path


def scroll_down(steps=1):
    for _ in range(steps):
        sh("input", "swipe", "360", "1050", "360", "450", "300")
        time.sleep(0.45)


def scroll_up(steps=1):
    for _ in range(steps):
        sh("input", "swipe", "360", "450", "360", "1050", "300")
        time.sleep(0.45)


def scroll_find_text(text, steps=6):
    for _ in range(steps):
        hit = find(text=text)
        if hit:
            return hit
        scroll_down(1)
    return find(text=text)


def scroll_find_desc(desc, steps=6):
    for _ in range(steps):
        hit = find(desc=desc)
        if hit:
            return hit
        scroll_down(1)
    return find(desc=desc)


def mark(text):
    try:
        req("POST", f"/v1/phones/{PHONE}/recording/mark", {"text": text})
    except Exception:
        pass


def record(name, ok, detail):
    status = "PASS" if ok else "FAIL"
    RESULTS.append((status, name, detail))
    print(f"  {status} {name} ({detail})")
    return ok


def activity():
    out = sh_out("dumpsys", "activity", "activities")
    for line in out.splitlines():
        if any(key in line for key in ("topResumedActivity=", "mResumedActivity:", "ResumedActivity:")):
            return line.strip()
    return ""


def debug_state():
    pid = (sh_out("pidof", PKG).strip().split() or [""])[0]
    sh_out("am", "broadcast", "-a", f"{PKG}.DEBUG", "--es", "cmd", "report")
    # Emuly rejects `logcat -s` (serial-only flag); restrict to the app pid and filter locally.
    for _ in range(5):
        time.sleep(0.5)
        out = sh_out("logcat", "-b", "main", "-d", "--pid", pid, "-t", "150") if pid else ""
        lines = [l for l in out.splitlines() if "SKSTATE" in l]
        if lines:
            return lines[-1]
    return ""


def pref_text(name):
    return sh_out("run-as", PKG, "cat", f"shared_prefs/{name}")


def dismiss_snack():
    node = find(text="Dismiss")
    if node:
        tap_node(node, 0.4)


def main():
    tsv = OUT / "emuly-tests.tsv"
    if tsv.exists():
        tsv.unlink()
    rec = req("POST", f"/v1/phones/{PHONE}/recording/start", {"max_s": 420, "timeline": True})
    rec_id = rec.get("id") or rec.get("recordingId")
    mark("B2 Emuly walkthrough start")
    try:
        # ── Fresh install permission flow + folders-only Home ───────────────────────
        sh_out("pm", "clear", PKG)
        sh_out("am", "start", "-n", MAIN)
        if not wait_text("Grant access", 12):
            raise AssertionError("permission screen not shown after fresh install")
        shot("emuly-00-permission.png")
        tap("Grant access")
        if not wait_text("Allow all", 8):
            raise AssertionError("Android 16 media permission dialog not shown")
        tap("Allow all", settle=0.5)
        wait_text("SK Player", 12)
        wait_for(lambda: find(text="3 folders · sorted by Newest first"), 12)
        home_nodes = nodes()
        home_texts = {n.get("text", "") for n in home_nodes}
        home_descs = {n.get("desc", "") for n in home_nodes}
        record(
            "permission-flow-and-folders-only-home",
            "SK Player" in home_texts
            and any("3 folders" in t for t in home_texts)
            and {"Home", "Network", "Settings"}.issubset(home_texts)
            and not any(x in home_texts for x in ("Continue watching", "Recent videos", "Library")),
            "B2 Home shown after Allow all; 3 tabs only; folders only",
        )
        shot("emuly-01-home.png")
        mark("Home folders-only")

        # ── Folder context menu: long-press and three-dot parity ────────────────────
        long_press_desc("Open B2OwnerTest, 2 videos")
        sheet_a = wait_text("Folder options", 6)
        has_actions_a = find(text="Open folder") and find(text="Hide folder")
        shot("emuly-02-folder-menu.png")
        tap(desc="Close")
        tap(desc="Folder options for B2OwnerTest")
        sheet_b = wait_text("Folder options", 6)
        has_actions_b = find(text="Open folder") and find(text="Hide folder")
        record(
            "folder-menu-long-press-and-three-dot-parity",
            bool(sheet_a and has_actions_a and sheet_b and has_actions_b),
            "long press and three-dot open the same Folder options sheet",
        )
        mark("Folder options parity")
        tap(text="Open folder")
        wait_text("B2OwnerTest", 6)
        wait_text("ClipOne.mp4", 6)
        record(
            "folder-real-metadata-and-subtitle-sidecar",
            bool(find(contains="480p · CC SRT") and find(text="B2Temp.mp4")),
            "real MediaStore size/resolution and CC SRT sidecar label",
        )
        shot("emuly-03-folder.png")

        # ── Video context menu + delete confirmation cancel ─────────────────────────
        tap(desc="Video options for B2Temp.mp4")
        wait_text("Video options", 6)
        menu_ok = all(find(text=t) for t in ("Rename", "Hide folder", "Delete", "Video details", "Share"))
        record("video-menu-restored-actions", bool(menu_ok), "Rename, Hide folder, Delete + existing actions")
        shot("emuly-04-video-menu.png")
        tap(text="Delete")
        wait_text("Delete video?", 6)
        confirm_ok = bool(find(contains="cannot be undone"))
        shot("emuly-06-delete-confirm.png")
        tap(text="Cancel")
        wait_text("B2Temp.mp4", 6)
        record(
            "delete-confirmation-cancel-keeps-file",
            confirm_ok and bool(find(text="B2Temp.mp4")),
            "safe confirmation shown; Cancel kept the file",
        )

        # ── Rename: validation, MediaStore consent, result ──────────────────────────
        tap(desc="Video options for B2Temp.mp4")
        tap(text="Rename")
        wait_text("Rename video", 6)
        shot("emuly-05-rename.png")
        field = wait_desc("File name", 5)
        type_into(field, "", clear=True)
        tap(text="Rename")
        wait_text("Name cannot be empty", 5)
        empty_guard = bool(find(text="Name cannot be empty"))
        field = wait_desc("File name", 5)
        type_into(field, "B2TempRenamed.mp4")
        tap(text="Rename")
        consent = wait_text("Allow SK Player to modify this video?", 8)
        shot("emuly-07-rename-consent.png")
        if consent:
            tap(text="Allow", settle=1.0)
        renamed = wait_text("B2TempRenamed.mp4", 10)
        snack = wait_for(lambda: find(contains="Renamed to B2TempRenamed.mp4"), 5)
        record(
            "rename-validation-and-mediastore-consent",
            bool(empty_guard and consent and renamed and snack),
            "empty name blocked; Android 16 write consent granted; row and snackbar updated",
        )
        shot("emuly-08-renamed.png")
        dismiss_snack()
        mark("Rename with system consent")

        # ── Confirmed delete removes the file ───────────────────────────────────────
        tap(desc="Video options for B2TempRenamed.mp4")
        tap(text="Delete")
        wait_text("Delete video?", 6)
        tap(text="Delete", settle=1.0)
        deleted = wait_text("Video deleted", 10)
        gone_ui = wait_for(lambda: find(contains="1 video ·"), 8)
        ls = sh_out("ls", "/sdcard/Movies/B2OwnerTest")
        record(
            "delete-confirmed-removes-file",
            bool(deleted and gone_ui and "B2TempRenamed.mp4" not in ls and "ClipOne.mp4" in ls),
            "deleted via MediaStore; folder count 1 video; file absent",
        )
        dismiss_snack()

        # ── Local playback, approved interface, return state, history ───────────────
        mark("Local playback")
        tap(desc="Play ClipOne.mp4")
        played = wait_for(lambda: PLAYER in activity(), 10)
        time.sleep(2.2)
        state = debug_state()
        shot("emuly-09-player.png")
        playing_ok = "playing=true" in state and "dur=" in state and "err=-" in state
        sh("input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.5)
        back_in_b2 = wait_for(lambda: MAIN in activity() and find(text="B2OwnerTest") and find(text="ClipOne.mp4"), 10)
        history = pref_text("sk_positions.xml")
        record(
            "local-playback-and-return-preserved",
            bool(played and playing_ok and back_in_b2 and "h_" in history),
            f"played={bool(played)} playing={playing_ok} back={bool(back_in_b2)} hist={'h_' in history} state={state[:90]}",
        )
        mark("Player approved interface")

        # ── Hide folder explicit + Undo; hidden-folder recovery in Settings ─────────
        tap(desc="Video options for ClipOne.mp4")
        tap(text="Hide folder")
        hidden = wait_for(lambda: find(contains='"B2OwnerTest" hidden'), 6)
        shot("emuly-10-hide-undo.png")
        tap(text="Undo")
        restored = wait_desc("Open B2OwnerTest, 1 video", 8)
        tap(desc="Folder options for B2OwnerTest")
        tap(text="Hide folder")
        wait_for(lambda: find(contains='"B2OwnerTest" hidden'), 5)
        dismiss_snack()
        tap(text="Settings")
        wait_text("Settings", 6)
        tap(text="Hidden folders")
        hidden_page = wait_for(lambda: find(text="1 hidden") and find(text="B2OwnerTest") and find(text="Show"), 8)
        shot("emuly-11-hidden-folders.png")
        tap(text="Show")
        empty_hidden = wait_for(lambda: find(text="No hidden folders") and find(text="None hidden"), 8)
        tap(text="Home")
        final_home = wait_desc("Open B2OwnerTest, 1 video", 8)
        record(
            "hide-folder-explicit-undo-and-settings-recovery",
            bool(hidden and restored and hidden_page and empty_hidden and final_home),
            "Hide explicit only; Undo restored; Settings hidden list restored folder",
        )

        # ── Search: offline metadata + subtitles ────────────────────────────────────
        tap(desc="Search videos")
        search_field = wait_desc("Search videos", 6)
        type_into(search_field, "ClipOne")
        results_ok = wait_for(lambda: find(contains="1 result") and find(text="ClipOne.mp4") and find(contains="CC SRT"), 8)
        shot("emuly-12-search.png")
        tap(desc="Back")
        record("search-titles-folders-metadata-subtitles", bool(results_ok), "offline search matched ClipOne with CC SRT")
        mark("Search")

        # ── Global sort sheet + View toggle ─────────────────────────────────────────
        tap(desc="Sort folders: Newest first")
        wait_text("Sort folders & videos", 6)
        sort_ok = all(find(text=t) for t in ("Newest first", "Oldest first", "Name A–Z", "Largest first", "Longest first"))
        shot("emuly-13-sort.png")
        tap(text="Name A–Z")
        sorted = wait_for(lambda: find(contains="sorted by Name A–Z"), 6)
        tap(desc="Switch to list view")
        list_ok = wait_desc("Switch to grid view", 6)
        shot("emuly-14-home-list.png")
        tap(desc="Switch to grid view")
        grid_ok = wait_desc("Switch to list view", 6)
        tap(desc="Sort folders: Name A–Z")
        tap(text="Newest first")
        wait_for(lambda: find(contains="sorted by Newest first"), 6)
        record(
            "global-sort-and-view-controls",
            bool(sort_ok and sorted and list_ok and grid_ok),
            "sort sheet has 5 global options; list/grid toggle works",
        )

        # ── Settings root, Appearance themes, no removed legacy rows ────────────────
        tap(text="Settings")
        wait_text("Settings", 6)
        cats = all(find(text=t) for t in ("Appearance", "Playback", "Library", "Hidden folders", "About"))
        forbidden = not any(find(text=t) for t in ("Open video file", "Show hidden folders"))
        shot("emuly-15-settings.png")
        tap(text="Appearance")
        wait_text("Appearance", 6)
        palette_ok = bool(find(desc="B2 Blue colour theme") and find(desc="Emerald colour theme") and find(desc="Violet colour theme") and find(desc="Amber colour theme"))
        shot("emuly-16-appearance-dark.png")
        tap(text="Light")
        tap(desc="Emerald colour theme")
        light_ok = wait_for(lambda: find(text="Emerald · Light"), 6)
        shot("emuly-17-appearance-light-emerald.png")
        tap(text="Dark")
        tap(desc="B2 Blue colour theme")
        wait_for(lambda: find(text="B2 Blue · Dark"), 6)
        prefs_ok = bool(wait_for(
            lambda: 'name="palette">b2</string>' in pref_text("sk_b2_ui.xml")
            and 'name="theme_light" value="false"' in pref_text("sk_b2_ui.xml"),
            4,
        ))
        record(
            "settings-categories-and-appearance-themes",
            bool(cats and forbidden and palette_ok and light_ok and prefs_ok),
            f"cats={bool(cats)} forbidden={forbidden} palette={palette_ok} light={bool(light_ok)} prefs={prefs_ok}",
        )
        mark("Appearance themes")

        # ── Playback settings: Resume Playback + Auto Play Next restored ────────────
        tap(desc="Back to settings")
        tap(text="Playback")
        wait_text("Playback", 6)
        has_controls = bool(
            find(desc="Resume Playback", cls_not="TextView")
            and find(desc="Auto Play Next", cls_not="TextView")
            and find(desc="Background audio", cls_not="TextView")
        )
        shot("emuly-18-playback.png")
        tap(desc="Resume Playback", cls_not="TextView")
        resume_off = bool(wait_for(lambda: 'name="resume" value="false"' in pref_text("sk_player_p4.xml"), 4))
        tap(desc="Resume Playback", cls_not="TextView")
        resume_on = bool(wait_for(lambda: 'name="resume" value="true"' in pref_text("sk_player_p4.xml"), 4))
        tap(desc="Auto Play Next", cls_not="TextView")
        auto_off = bool(wait_for(lambda: 'name="auto_play_next" value="false"' in pref_text("sk_player_p4.xml"), 4))
        tap(desc="Auto Play Next", cls_not="TextView")
        auto_on = bool(wait_for(lambda: 'name="auto_play_next" value="true"' in pref_text("sk_player_p4.xml"), 4))
        record(
            "playback-settings-resume-and-auto-play-next",
            bool(has_controls and resume_off and resume_on and auto_off and auto_on),
            "both switches exist and persist real Player4Prefs values",
        )
        mark("Playback settings")

        # ── Library clear history with confirmation ─────────────────────────────────
        tap(desc="Back to settings")
        tap(text="Library")
        wait_text("Refresh library", 6)
        tap(text="Clear playback history")
        wait_text("Clear playback history?", 6)
        tap(text="Cancel")
        still_history = "h_" in pref_text("sk_positions.xml")
        tap(text="Clear playback history")
        wait_text("Clear playback history?", 6)
        tap(text="Clear history", settle=1.0)
        cleared = wait_text("Playback history cleared", 8)
        history_empty = bool(wait_for(lambda: "h_" not in pref_text("sk_positions.xml"), 4))
        record(
            "library-clear-history-confirmation",
            bool(still_history and cleared and history_empty),
            "Cancel kept history; confirm cleared sk_positions.xml",
        )
        dismiss_snack()

        # ── About & legal dialog ────────────────────────────────────────────────────
        tap(desc="Back to settings")
        tap(text="About")
        wait_text("Privacy, terms & licences", 6)
        tap(text="Privacy, terms & licences")
        legal = wait_text("What the app never does", 6)
        shot("emuly-19-about-legal.png")
        tap(text="Close")
        tap(desc="Back to settings")
        record("about-and-legal-dialog", bool(legal), "offline legal dialog opens and closes")

        # ── Network flagship: validation, recents, favourites ───────────────────────
        tap(text="Network")
        wait_text("Stream any link", 6)
        # StreamBoost is optional and off by default; Pro is locked without the entitlement.
        boost_switch = find(desc="StreamBoost", cls_not="TextView")
        boost_default_off = bool(boost_switch and "checked" not in boost_switch.get("flags", []))
        tap_node(boost_switch)
        boost_on = wait_for(
            lambda: 'name="enabled" value="true"' in pref_text("sk_stream_boost.xml"), 5
        )
        tap(text="Details")
        pro_sheet = wait_text("SK StreamBoost Pro", 6)
        pro_copy = bool(
            find(contains="cannot guarantee zero buffering")
            and find(contains="Limits and any pricing are not finalised")
            and find(contains="Requires the existing Premium entitlement")
        )
        shot("emuly-20-pro-sheet.png")
        tap(text="Close")
        boost_panel = bool(find(contains="On — adapts buffering"))
        empty_recent = bool(scroll_find_text("No recent streams", 6))
        empty_fav = bool(scroll_find_text("No favourites yet", 6))
        scroll_up(3)
        empty_net = empty_recent and empty_fav
        shot("emuly-20-network.png")
        field = wait_desc("Stream URL", 5)
        type_into(field, "badlink")
        tap(text="Play")
        err = wait_text("That doesn't look like a valid link.", 6)
        tap(desc="Clear URL")
        field = wait_desc("Stream URL", 5)
        type_into(field, "https://example.com/video.m3u8")
        tap(text="Play")
        net_played = wait_for(lambda: PLAYER in activity(), 10)
        time.sleep(1.6)
        sh("input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.5)
        recent_title = wait_for(lambda: scroll_find_text("video.m3u8", 5), 8)
        scroll_down(1)
        time.sleep(0.4)
        recent_sub = bool(find(contains="example.com · HLS"))
        recent_ok = bool(recent_title and recent_sub)
        shot("emuly-21-network-recent.png")
        tap(desc="Add to favourites")
        fav_ok = wait_for(lambda: find(desc="Remove from favourites"), 6)
        scroll_up(3)
        tap(text="Clear")
        cleared_recent = bool(scroll_find_text("No recent streams", 5))
        fav_stays = bool(scroll_find_text("video.m3u8", 4))
        tap(desc="Remove from favourites")
        time.sleep(0.4)
        fav_gone = bool(scroll_find_text("No favourites yet", 5))
        scroll_down(4)
        diag_title = wait_for(lambda: find(text="Playback diagnostics"), 6)
        diag_mode = wait_for(lambda: find(text="BOOST"), 6)
        diag_guard = bool(find(contains="Disk cache"))
        shot("emuly-22-network-empty.png")
        record(
            "streamboost-toggle-pro-gate-and-diagnostics",
            bool(boost_default_off and boost_on and boost_panel and pro_sheet and pro_copy and diag_title and diag_mode and diag_guard),
            f"defaultOff={boost_default_off} on={bool(boost_on)} panel={boost_panel} proSheet={bool(pro_sheet)} copy={pro_copy} diag={bool(diag_title and diag_mode and diag_guard)}",
        )
        mark("StreamBoost Pro gate + diagnostics")
        record(
            "network-validation-playback-recents-favourites",
            bool(empty_net and err and net_played and recent_ok and fav_ok and cleared_recent and fav_stays and fav_gone),
            f"empty={empty_net} err={bool(err)} played={bool(net_played)} recent={bool(recent_ok)} fav={bool(fav_ok)} clear={bool(cleared_recent)} favstays={fav_stays} favgone={bool(fav_gone)}",
        )
        mark("Network page")

        # ── Background audio: permission gate (deny/allow) + disabling stops service ──
        tap(text="Settings")
        wait_text("Settings", 6)
        tap(text="Playback")
        wait_text("Playback", 6)
        bg_switch = find(desc="Background audio", cls_not="TextView")
        tap_node(bg_switch)
        notif_dialog = wait_text("Allow SK Player to send you notifications?", 6)
        tap(text="Don’t allow")
        denied_msg = wait_text("Background audio needs notification permission", 6)
        denied_pref = wait_for(lambda: 'name="enabled" value="true"' not in pref_text("sk_player_background.xml"), 4)
        denied_switch = find(desc="Background audio", cls_not="TextView")
        denied_state = bool(denied_switch and "checked" not in denied_switch.get("flags", []))
        tap(desc="Background audio", cls_not="TextView")
        wait_text("Allow SK Player to send you notifications?", 6)
        tap(text="Allow", settle=1.0)
        allowed_pref = wait_for(lambda: 'name="enabled" value="true"' in pref_text("sk_player_background.xml"), 6)
        allowed_switch = wait_for(
            lambda: (find(desc="Background audio", cls_not="TextView") or {}).get("flags", []) and
            "checked" in find(desc="Background audio", cls_not="TextView").get("flags", []),
            4,
        )
        shot("emuly-23-background-allowed.png")
        # Play a local clip with background audio enabled, leave the player, confirm the
        # foreground service is running, then disable the switch and confirm it stops.
        tap(text="Home")
        wait_desc("Open B2OwnerTest, 1 video", 8)
        tap(desc="Open B2OwnerTest, 1 video")
        wait_text("ClipOne.mp4", 6)
        play = find(desc="Play ClipOne.mp4") or find(desc="Resume ClipOne.mp4") or find(desc="Replay ClipOne.mp4")
        tap_node(play)
        bg_played = bool(wait_for(lambda: PLAYER in activity(), 10))
        time.sleep(1.8)
        sh("input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.5)
        bg_back = bool(wait_for(lambda: MAIN in activity(), 8))
        service_before = wait_for(lambda: "Player4NotificationService" in sh_out("dumpsys", "activity", "services"), 10)
        bg_services = "Player4NotificationService" in sh_out("dumpsys", "activity", "services")
        tap(text="Settings")
        wait_text("Settings", 6)
        tap(text="Playback")
        wait_text("Playback", 6)
        tap(desc="Background audio", cls_not="TextView")
        off_pref = wait_for(lambda: 'name="enabled" value="false"' in pref_text("sk_player_background.xml"), 6)
        off_switch = wait_for(
            lambda: (find(desc="Background audio", cls_not="TextView") or {}).get("flags", []) is not None and
            "checked" not in find(desc="Background audio", cls_not="TextView").get("flags", []),
            4,
        )
        service_gone = wait_for(
            lambda: "Player4NotificationService" not in sh_out("dumpsys", "activity", "services"), 10
        )
        record(
            "background-audio-permission-gate-and-disable-stops-service",
            bool(notif_dialog and denied_msg and denied_pref and denied_state and allowed_pref and
                 allowed_switch and bg_played and bg_back and service_before and off_pref and off_switch and service_gone),
            f"dialog={bool(notif_dialog)} denied={bool(denied_msg and denied_pref and denied_state)} "
            f"allowed={bool(allowed_pref and allowed_switch)} played={bg_played} back={bg_back} "
            f"service={bool(service_before)} services={bg_services} "
            f"off={bool(off_pref and off_switch)} stopped={bool(service_gone)}",
        )
    except Exception as exc:
        traceback.print_exc()
        RESULTS.append(("FAIL", "unexpected-exception", str(exc)))
    finally:
        try:
            req("POST", f"/v1/phones/{PHONE}/recording/stop", {})
        except Exception as exc:
            print("recording stop error:", exc)
        try:
            video = OUT / "emuly-walkthrough.mp4"
            data = req("GET", f"/v1/phones/{PHONE}/recording/file", raw=True, timeout=180)
            video.write_bytes(data)
            print(f"recording saved: {video} ({len(data)} bytes)")
            grid = OUT / "emuly-recording-grid.png"
            try:
                grid.write_bytes(req("GET", f"/v1/phones/{PHONE}/recording/grid", raw=True, timeout=120))
            except Exception:
                pass
        except Exception as exc:
            print("recording download error:", exc)
        passed = sum(1 for s, _, _ in RESULTS if s == "PASS")
        with (OUT / "emuly-tests.tsv").open("w") as fh:
            for status, name, detail in RESULTS:
                fh.write(f"{status}\t{name}\t{detail}\n")
        print(f"SUMMARY {passed}/{len(RESULTS)} passed")
        if passed != len(RESULTS):
            sys.exit(1)


if __name__ == "__main__":
    main()
