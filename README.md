# Fingerprint's

[English](README.md) | [Русский](README.ru.md) | [Español](README.es.md)

Custom fingerprint unlock overlay and unlock animation engine for Android built with AccessibilityService and a custom View renderer (LiquidDropView).

## How It Works

Instead of modifying system firmware or relying on private lockscreen hooks, the app combines an Android AccessibilityService (TouchDetectorOverlayService) with a custom overlay View (LiquidDropView):

1. **Lockscreen & State Tracking:** Monitors screen wake/sleep (ACTION_SCREEN_ON, ACTION_SCREEN_OFF), keyguard unlock (ACTION_USER_PRESENT and KeyguardManager.isKeyguardLocked()), and accessibility events to track whether the device is locked, unlocking, or already on the home screen.
2. **Scanner Touch & Unlock Flow:** Watches lockscreen touches and scanner events using scanner configuration (SCANNER_OPTICAL and SCANNER_ULTRASONIC), coordinates (pos_x, pos_y), and sizes. Optical mode triggers on lockscreen touch and smoothly transitions on unlock without replaying a duplicate burst; ultrasonic mode handles touch/unlock bursts with dedicated timing.
3. **Non-Fingerprint Filtering:** Tracks camera usage and lockscreen credential/face UI events (PIN, password, pattern, bouncer, face indicators) so non-fingerprint unlocks do not trigger fingerprint animations.
4. **Overlay Rendering & Cleanup:** Renders waves, drops, emoji bursts/trails, icons, symbols, or GIFs inside a non-touchable accessibility overlay window (TYPE_ACCESSIBILITY_OVERLAY) synced with cached/system wallpapers and theme colors, then cleans up the view when the animation finishes or the screen locks/unlocks.

## Features

* **Optical & Ultrasonic Scanner Support:** Separate timing and transition handling for optical and ultrasonic fingerprint sensors.
* **Non-Fingerprint Unlock Suppression:** Suppresses animations during face unlock, PIN / password / pattern entry, and active camera usage.
* **Visual & Motion Customization:** Configurable scanner coordinates (pos_x, pos_y), icon size and effect size, animation speed (anim_speed_pct), animation modes (emoji bursts/trails and fullscreen mode), custom symbols, and custom GIF/icons (custom_fp_icon.gif).
* **Wallpaper & Theme Awareness:** Uses cached or system wallpapers (wallpaper_source.png / has_custom_wallpaper) and refreshes theme colors dynamically.

## Project Structure

- app/build/outputs/apk/debug/app-debug.apk - Built debug APK output
- app/src/main/AndroidManifest.xml - Service, receiver, and permission declarations
- app/src/main/java/com/custom/glassfp/TouchDetectorOverlayService.java - State machine, touch/unlock logic, filters, overlay lifecycle
- app/src/main/java/com/custom/glassfp/LiquidDropView.java - Custom view renderer, animations, icons, wallpaper/theme draw
- app/src/main/res/ - Layouts, drawables, strings, and themes
- gradlew.bat - Gradle wrapper for local builds
- README.md - Project documentation

## Installation

### Option 1: Install APK File Directly

1. Download the APK asset from the Releases section on GitHub (or use app\build\outputs\apk\debug\app-debug.apk).
2. Open the APK file on your Android device and allow installation from unknown sources if prompted.
3. Open Settings -> Accessibility, then enable or restart Fingerprint's.

### Option 2: Install via ADB

adb install -r app\build\outputs\apk\debug\app-debug.apk

After installing via ADB, enable or restart Fingerprint's in Settings -> Accessibility.

## Build From Source

.\gradlew.bat assembleDebug

The built APK is output to app\build\outputs\apk\debug\app-debug.apk.

## Known Issues & Status

* Active testing build (0.1.1-wip): lockscreen touch/unlock trigger timing and animation behavior may still have bugs depending on lockscreen state and device configuration.

## Release Notes

* **v0.1.1-wip:** Added System / English / Russian language switcher (LocaleManager, LanguagePickerHelper) and UI translations.
* **v0.1.0:** First release with optical and ultrasonic unlock animations, face/PIN/password/camera filtering, and visual customization.
