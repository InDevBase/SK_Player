# SK Player 3.5.2 R8 rules.
#
# Default R8 8.9.35 full optimisation produced a VerifyError inside the large
# Compose PlayerScreen method on both Android 11 (API 30) and Android 16
# (API 36). Keeping the app package (small compared with the libraries) avoids
# that optimizer bug while still letting R8 shrink the dependency graph and
# unused resources. The full device regression is rerun on the R8 build.
-keep class com.skplayer.app.** { *; }
#
# PlayerView is named from res/layout/view_player.xml and instantiated by
# Android's LayoutInflater, so its class name and public XML constructors must
# survive shrinking/obfuscation.
-keep class androidx.media3.ui.PlayerView {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
