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

ScrollGuard uses an Android Accessibility Service to identify supported short-form video screens and observe transitions between videos. Instagram Reels are counted from Reel pager transitions. YouTube Shorts are counted when the detected Short identity changes. A separate overlay permission allows the counter bubble to appear above Instagram and YouTube.

When the selected time window is closed or the daily limit has been reached, ScrollGuard uses the accessibility service's Back action to leave the short-form viewer. The restriction is applied while the supported viewer is detected; it does not block the entire Instagram or YouTube app.

The count is stored locally using Android preferences. The current implementation does not require a backend account or network connection.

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

1. Tap **Enable Accessibility Service**. In Android Settings, select **ScrollGuard** and enable its service.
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

## Important notes

- Accessibility event behavior and view identifiers can change when Instagram or YouTube updates. Detection should be validated against current app versions and devices.
- Android requires the user to enable the accessibility service and overlay access in Settings; ScrollGuard cannot grant these permissions itself.
- The 30-day lock is enforced by the app's local preference storage. It is a self-control aid, not tamper-proof parental control or a security boundary.
