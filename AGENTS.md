# Building SudoTape: a guide for coding agents

The person you are working for probably wants SudoTape built and installed on their phone. This file has what you
need. Read it whole before you start.

## Ground rules

- Building is safe to do. **Ask before you install software on their computer, accept a licence for them, or change
  anything on their phone.**
- **Never uninstall SudoTape from a phone to get past an install error.** That deletes their projects, and there is no
  backup. Explain the error and let them choose.
- Do not change the code unless they ask.
- Say what you checked. A build that succeeds is not yet an app that works on their phone.

## What is needed

| Tool | Version | Notes |
|---|---|---|
| JDK | Built with 25.0.4 (Android Studio's) | Others have not been tested with this project. |
| Android SDK platform | `platforms;android-37.0` | `compileSdk` 37 |
| Android SDK build tools | 36.0.0 | The version installed where this was built |
| Android SDK platform tools | Any current | `adb`, to install on the phone |
| Gradle | 9.8.2 | Comes with the wrapper; do not install it |
| Phone | Android 16 (API 36) or newer | `minSdk` 36 |

The Android Gradle Plugin (9.5.3), Kotlin (2.2.10) and every library version are in `gradle/libs.versions.toml`. The
first build downloads them from Google's Maven repository, Maven Central and the Gradle plugin portal, so it needs
an internet connection. AGP 9 has Kotlin built in: **do not add a `kotlin-android` plugin.**

Android Studio brings a JDK and can install the SDK. Without it, install a JDK and Google's command-line tools, then:

```
sdkmanager "platforms;android-37.0" "build-tools;36.0.0" "platform-tools"
```

`sdkmanager` asks the person to accept Google's licences.

## Find the tools

Set `JAVA_HOME` to the JDK and `ANDROID_HOME` to the SDK, or write `sdk.dir=/path/to/sdk` in `local.properties`, which
git ignores. Usual places:

| | JDK in Android Studio | SDK |
|---|---|---|
| Linux | `<android-studio>/jbr` | `~/Android/Sdk` |
| macOS | `/Applications/Android Studio.app/Contents/jbr/Contents/Home` | `~/Library/Android/sdk` |
| Windows | `C:\Program Files\Android\Android Studio\jbr` | `%LOCALAPPDATA%\Android\Sdk` |

## Build, test, install

Run these from the repository's root. On Windows, use `gradlew.bat`.

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

The app is then `app/build/outputs/apk/debug/app-debug.apk`. The unit tests need no phone; the whole run has a
30-second limit.

To install, the person turns on USB debugging on the phone and accepts the computer. Then:

```
adb devices
adb -s <serial> install -r app/build/outputs/apk/debug/app-debug.apk
```

Give the serial from `adb devices` every time, so that the right phone is used.

## When it fails

| Message | Cause |
|---|---|
| `SDK location not found` | Set `ANDROID_HOME`, or `sdk.dir` in `local.properties`. |
| `Failed to find target` for 37 | The SDK platform is not installed. |
| `licences have not been accepted` | The person runs `sdkmanager --licenses`. |
| `INSTALL_FAILED_OLDER_SDK` | The phone is older than Android 16. |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | The installed SudoTape was signed with another computer's key. See the ground rules. |

## How the code is laid out

One module, `app/`. The package is `net.pixelsystems.sudotape2`:

- `data/`: the marker model and its geometry, the `project.json` format, the project repository, archives, photos
- `ui/home/`, `ui/photos/`, `ui/editor/`, `ui/settings/`: the screens, with a ViewModel for each area
- `ui/components/`: drawing markers, thumbnails, export, dialogs and icons
- `ui/SudoTapeApp.kt`: navigation; the back stack is a list
- `app/src/test/`: unit tests

## If you are asked to change it

- Markers are stored in the original photo's pixels and drawn through one transform, `ViewTransform`.
- A marker's value is free text. The app never computes a measurement.
- The editor has no modes: one finger draws or drags a handle, two fingers pan and zoom.
- An Undo step is the whole list of markers.
- All reads and writes of projects go through the one `ProjectRepository`, in order.
- `project.json` refuses fields it does not know. New fields need defaults.
- The app's own text uses no apostrophes ("could not").
- Run the unit tests. Anything the screen does has to be checked on a phone.
