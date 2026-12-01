# Build and test SK Player locally

## Android Studio

1. Install Android Studio with Android SDK Platform 34 and Android Build Tools 34.0.0.
2. Extract this ZIP and open the extracted `SKPlayer` folder in Android Studio.
3. Let Gradle sync finish, then run **Build > Make Project**.
4. To run the unit tests, run `testDebugUnitTest` from the Gradle tool window, or use the terminal commands below.
5. To test playback, create and start an Android Virtual Device (AVD), then choose **Run > Run 'app'**.

## Terminal

Install JDK 17 and Android SDK Platform 34 / Build Tools 34.0.0. Set `ANDROID_HOME` to your SDK directory (or configure the SDK path when Android Studio first opens the project), then run:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

On Windows, use `gradlew.bat testDebugUnitTest lintDebug assembleDebug`.

The built debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The ZIP also includes the already-built `SK-Player-3.4-debug.apk` for direct installation.
