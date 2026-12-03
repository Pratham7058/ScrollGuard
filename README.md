# ScrollGuard for Instagram Reels and YT Shorts

ScrollGuard is an Android app for setting a daily limit on short-form videos and choosing the hours when they can be viewed. It tracks Instagram Reels and YouTube Shorts, displays a floating counter while you browse, and leaves the short-form viewer when a restriction is reached.

## Features

- Set a combined daily quota of **5–500 videos** for Instagram Reels and YouTube Shorts.
- Choose a daily viewing window using start and end hours.
- See your current daily count in a floating counter over supported video screens.
- Restrict access to Reels and Shorts outside the chosen viewing hours or after the daily quota is reached.
- Commit to the selected settings for **30 days**; the settings are locked until the commitment expires.
- Reset the daily count automatically when the device's local calendar date changes.
- Check and guide the user through the two required Android permissions.

## How it works

ScrollGuard uses an Android Accessibility Service filtered to Instagram and YouTube to identify supported short-form video screens and observe transitions between videos. Instagram Reels are counted from Reel pager transitions. YouTube Shorts are counted when the detected Short identity changes. A separate overlay permission allows the counter bubble to appear above Instagram and YouTube.

The service may read accessibility labels and visible text in those two apps to identify the viewer and count transitions. Screen text is processed briefly in memory; it is not saved to app storage or sent over the network. ScrollGuard stores only commitment settings and the daily count locally. The app does not request Internet access.

When the selected time window is closed or the daily limit has been reached, ScrollGuard uses the accessibility service's Back action to leave the short-form viewer. The restriction is applied while the supported viewer is detected; it does not block the entire Instagram or YouTube app.

The count and commitment are stored locally using Android preferences. Android cloud backup and device transfer are disabled for these preference files. The current implementation does not require a backend account or network connection.

## Requirements

- Android Studio with a compatible Android Gradle Plugin and Kotlin toolchain.
- Android SDK Platform **37** (the project's compile and target SDK).
- Android 8.0 (API 26) or newer (minimum supported SDK).
- A device or emulator with Instagram and/or YouTube installed to try detection.

## Open and run

1. Open the project root in Android Studio.
2. Allow Gradle to sync and install any requested SDK components.
3. Select the `app` run configuration and run it on an Android device or emulator.

You can also build a debug APK from the project root:

```powershell
.\gradlew.bat assembleDebug
```

The APK is generated at `app\build\outputs\apk\debug\app-debug.apk`.

## First-time setup

On the commitment screen:

1. Tap **Review and Enable Accessibility** and read the in-app disclosure. If you agree, Android Settings opens; select **ScrollGuard** and enable its service.
2. Return to ScrollGuard and tap **Enable Floating Counter**. Allow **Display over other apps**.
3. Choose the daily video limit and viewing hours.
4. Review the summary and tap **I COMMIT**, then confirm.

ScrollGuard refreshes the permission status when you return from Settings. If either permission is later revoked, the app shows the missing permission card again. Both permissions are needed for detection, counting, the floating counter, and restrictions to work as intended.

## Commitment and counting behavior

- The daily quota is shared across Instagram Reels and YouTube Shorts.
- Counting begins when ScrollGuard can identify a transition after establishing a baseline; opening a short-form viewer alone does not necessarily count as a viewed video.
- Counts are associated with the device's local date and reset on the next date.
- Start and end times use whole-hour values. The end must be later than the start and can be set to **24:00 (midnight)**.
- The commitment expires 30 days after confirmation. After it expires, the app allows a new commitment.

## Project layout

```
app/
  src/main/
    java/com/scrollguard/app/
      MainActivity.kt             # Commitment and permission UI
      ReelDetectionService.kt     # Accessibility detection, counting, bubble, restrictions
      CommitmentStorage.kt        # Locked commitment settings
      DailyCounterStorage.kt      # Local daily count and date reset
    res/
      xml/accessibility_service_config.xml
```

The app uses Kotlin and Jetpack Compose with Material 3. Its package/application ID is `com.scrollguard.app`.

## Sharing an APK

A debug APK is useful for development, but create a signed **release APK** before sharing a regular build. In Android Studio, use **Build > Generate Signed Bundle / APK > APK**, then create or select a release keystore. Keep the keystore and its passwords private and outside the repository. Back up the keystore securely: future updates to an installed copy must be signed with the same key.

Recipients must install the APK from a source they trust and may need to allow installation from that source in Android Settings. ScrollGuard supports Android 8.0 (API 26) and newer, but detection still depends on Android version, device behavior, and the current Instagram/YouTube interfaces; no single APK can be guaranteed to work identically on every phone.

## Important notes

- Accessibility event behavior and view identifiers can change when Instagram or YouTube updates. Detection should be validated against current app versions and devices.
- Android requires the user to enable the accessibility service and overlay access in Settings; ScrollGuard cannot grant these permissions itself. Users can turn the service off again in Android Settings.
- ScrollGuard is a self-control aid, not tamper-proof parental control or a security boundary. Users can disable the service, clear app data, uninstall the app, or use another device.
- ScrollGuard uses AccessibilityService for a self-control feature, not as a disability accessibility tool. Before publishing through Google Play, complete the required accessibility declaration and review the current Play policy for this service and its automatic Back action. Do not label it as an accessibility tool unless its primary purpose meets that definition.
