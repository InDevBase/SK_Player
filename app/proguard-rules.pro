# SK Player R8 rules (release build).
#
# The release build has no dynamic feature loading and no reflection-based serialization:
# app code is referenced normally, and Media3/Compose ship their own consumer rules.
# These rules therefore keep only the pieces that platform or Media3 instantiate by name.

# Android components declared in AndroidManifest.xml (kept for clarity; AGP also keeps them).
-keep class com.skplayer.app.MainActivity { *; }
-keep class com.skplayer.app.service.PlaybackService { *; }
-keep class com.skplayer.app.ui.player4.Player4Activity { *; }
-keep class com.skplayer.app.ui.player4.Player4NotificationService { *; }

# Enum valueOf()/name() are used for persisted settings (e.g. AspectMode) and UI labels.
# Keeping enum names avoids R8 enum unboxing changing a stored preference's value.
-keep enum com.skplayer.app.** { *; }
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Readable crash traces without changing code semantics.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Media3 / ExoPlayer ship consumer rules; keep annotations and suppress optional codec
# warnings for libraries that are not bundled in this APK.
-dontwarn org.checkerframework.**
-dontwarn javax.annotation.**
-dontwarn kotlinx.coroutines.debug.**
-keepattributes *Annotation*
