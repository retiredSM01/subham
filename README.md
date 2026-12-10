# Prime Task Manager

Standalone PrimeOS-inspired task manager for Primebook WiFi Gen 1 / Android 11.

This is an independent app, not an official Primebook product and not a system-app replacement. It uses public Android APIs only.

## Features
- Live RAM and storage overview.
- Best-effort CPU usage estimate.
- Battery level and uptime.
- Searchable list of launcher apps with app icons.
- Open apps and Android App Info screens.
- Last-24-hour app usage history after the user enables Usage Access.
- Requests termination of an app's background processes where Android permits it.

## Android limitations
A normal APK cannot replace PrimeOS's privileged Task Manager, force-stop other apps, inspect all private process memory, or control system processes. The app uses only public APIs and does not modify firmware, boot partitions, or system files.

## Build
The GitHub Actions workflow builds a debug APK. Open Actions → Build Prime Task Manager APK → Run workflow. Download the artifact named PrimeTaskManager-debug-apk from the completed run. It contains app-debug.apk.

Target SDK: 30 (Android 11). Minimum SDK: 26 (Android 8.0). Use for personal testing; this is a debug-signed APK.
