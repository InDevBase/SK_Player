"""Check SK Player's source, merged or bundletool-exported AndroidManifest.xml."""
import sys
import xml.etree.ElementTree as ET

A = "{http://schemas.android.com/apk/res/android}"
SESSION = "androidx.media3.session.MediaSessionService"
LAUNCHER = "android.intent.category.LAUNCHER"
MAIN = "android.intent.action.MAIN"


def verify(path):
    root = ET.parse(path).getroot()
    application = root.find("application")
    launchers, services = {}, []
    for component in application:
        name = component.get(A + "name", "")
        for intent in component.findall("intent-filter"):
            actions = {i.get(A + "name") for i in intent.findall("action")}
            categories = {i.get(A + "name") for i in intent.findall("category")}
            if SESSION in actions:
                services.append((component.tag, name.split(".")[-1]))
            if LAUNCHER in categories:
                assert MAIN in actions and component.tag == "activity-alias", name
                assert component.get(A + "targetActivity").endswith(".MainActivity")
                assert component.get(A + "exported") == "true"
                launchers[name.split(".")[-1]] = component.get(A + "enabled", "true")
    assert launchers == {"ClassicLauncher": "true", "EmeraldLauncher": "false"}, launchers
    assert services == [("service", "PlaybackService")], services
    if root.get("package") == "com.skplayer.app":
        permissions = {p.get(A + "name") for p in root.findall("uses-permission")}
        assert "com.android.vending.BILLING" in permissions
        assert "com.google.android.gms.permission.AD_ID" not in permissions
        assert application.get(A + "debuggable", "false") == "false"
    print("PASS", path, launchers, services)


if __name__ == "__main__":
    for manifest in sys.argv[1:] or ["app/src/main/AndroidManifest.xml"]:
        verify(manifest)
