# Auto Caller

Auto Caller is a minimal Kotlin Android app that repeatedly calls one phone number until either:

- The recipient answers.
- The configured maximum number of attempts is reached.
- The user presses **Stop**.

The app waits five seconds after an unanswered call before trying again. Attempts are limited to 10, and emergency numbers are blocked.

## Main Code Files

| File | Purpose |
| --- | --- |
| [`MainActivity.kt`](app/src/main/java/com/example/autocaller/MainActivity.kt) | User interface, default-dialer request, phone permission, input validation, and call controls |
| [`AutoCallController.kt`](app/src/main/java/com/example/autocaller/AutoCallController.kt) | Call placement, retry counter, retry delay, answer, hang-up, and stop actions |
| [`AutoCallService.kt`](app/src/main/java/com/example/autocaller/AutoCallService.kt) | Receives Android call-state events and detects answered or disconnected calls |
| [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) | Declares call permission, dial intents, and the `InCallService` required for the default phone role |
| [`app/build.gradle.kts`](app/build.gradle.kts) | Android SDK, application ID, and Java/Kotlin build configuration |
| [`styles.xml`](app/src/main/res/values/styles.xml) | Application theme |

## Requirements

- A physical phone running Android 10 or newer
- A SIM and carrier that support normal phone calls
- USB debugging enabled on the phone
- Android SDK Platform 35 and Build Tools 34
- JDK 17
- ADB

The app must temporarily become the phone's **default phone app**. Android only provides reliable answered/disconnected call events to a qualifying default dialer.

## Build And Install

### dependencies (per Arch Linux, find equivalent for your OS)

```bash
sudo pacman -S jdk17-openjdk android-tools curl unzip
```

Install and accept the required Android SDK packages if necessary:

```bash
yes | sudo env JAVA_HOME=/usr/lib/jvm/java-17-openjdk \
  /opt/android-sdk/cmdline-tools/latest/bin/sdkmanager --licenses

sudo env JAVA_HOME=/usr/lib/jvm/java-17-openjdk \
  /opt/android-sdk/cmdline-tools/latest/bin/sdkmanager \
  "platforms;android-35" \
  "build-tools;34.0.0" \
  "platform-tools"
```

### Install the app

From this project's root directory, run:

```bash
JAVA_HOME=/usr/lib/jvm/java-17-openjdk \
ANDROID_HOME=/opt/android-sdk \
./gradlew installDebug
```

The generated APK is also available at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Launch it from the phone's app drawer or through ADB:

```bash
adb shell monkey -p com.example.autocaller \
  -c android.intent.category.LAUNCHER 1
```
When a call reaches Android's `Call.STATE_ACTIVE` state, it is treated as answered and no further calls are made. If it disconnects before becoming active, another attempt starts after five seconds.

## Troubleshooting

### Auto Caller is not listed as a default phone app

Install the latest build again so Android receives the complete dialer manifest:

```bash
JAVA_HOME=/usr/lib/jvm/java-17-openjdk \
ANDROID_HOME=/opt/android-sdk \
./gradlew installDebug
```

Then reopen **Settings -> Apps -> Default apps -> Phone app**.

### Nothing happens after pressing Start calling

Check the status shown in the app. Both the default-phone role and Phone permission must say `yes`. Some Oppo/OnePlus builds do not allow ADB to grant these privileges, so approve them through the phone UI.

### ADB reports unauthorized

Unlock the phone, accept the USB debugging prompt, and run `adb devices` again. If no prompt appears, disable and re-enable USB debugging.

### SDK licenses are not accepted

```bash
yes | sudo env JAVA_HOME=/usr/lib/jvm/java-17-openjdk \
  /opt/android-sdk/cmdline-tools/latest/bin/sdkmanager --licenses
```

### View application and Telecom logs

```bash
adb logcat -v time AndroidRuntime:E Telecom:E '*:S'
```


>>>>>>> 9f8143f (init: basic working str)
