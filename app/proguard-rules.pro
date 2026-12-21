# SK Player 3.5.2 R8 rules.
#
# AGP 9.5.3 bundles the fixed R8 (the Compose PlayerScreen VerifyError was an
# R8 outliner/verifier bug fixed in the 9.3 line). No app-package keep rule is
# needed: keep only classes that are inflated or called from XML/resources.
#
# PlayerView is named from res/layout/view_player.xml and instantiated by
# Android's LayoutInflater, so its class name and XML constructors must survive
# shrinking/obfuscation.
-keep class androidx.media3.ui.PlayerView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
