# Pixel AppLock

A lightweight, clean App Lock for Android (Android 8.0+ / Pixel devices) supporting **4-digit PIN** and **Fingerprint (`BiometricPrompt`)** unlock with **custom relock timing**.

## Features
- **PIN & Fingerprint Unlock:** Salted SHA-256 PIN storage + AndroidX `BiometricPrompt` fingerprint authentication.
- **Instant App Detection:** Event-driven `AccessibilityService` (`Pixel AppLock Guard`) with zero polling overhead.
- **Custom Relock Timing:**
  - Immediately on app exit
  - 30 seconds / 1 minute / 5 minutes after exit
  - Until screen turns off
  - Custom timer (seconds or minutes)
- **Self-Protected:** Opening Pixel AppLock itself requires your PIN or Fingerprint, and auto-locks as soon as you leave it.
- **Prevent Uninstall:** Optional Device Admin protection blocks uninstalling Pixel AppLock and automatically locks Settings.
- **Searchable App List:** Quickly lock or unlock any installed app.

## Download
Download the latest APK from the **[Releases](https://github.com/shakib-diu-436/pixel-applock/releases)** page.

## Setup on Android
1. Install the APK and open **Pixel AppLock**.
2. Set and confirm your **4-digit PIN**.
3. Tap **Enable** and turn on **Pixel AppLock Guard** in Accessibility settings.
   - *Note for Android 13+:* If Accessibility says *"Restricted setting"*, open **App Info → ⋮ (top right) → Allow restricted settings** first, then enable Accessibility.
4. Toggle the apps you want to lock.

## Build from Source
```bash
./gradlew assembleDebug
```
