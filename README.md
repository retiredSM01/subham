# Task Manager Desktop (Primebook WiFi Gen 1)

Windows 11-inspired standalone Task Manager for Android 11.

## Interface
- Desktop-style left navigation rail and compact layout for narrower screens.
- Performance page with live CPU and RAM history graphs, storage, battery, network throughput and thermal state.
- Processes page showing process names, PIDs, importance where exposed and process PSS memory.
- Applications page with installed-package inventory, system/user filters, app icons, per-UID network counters when available, launch and Android App Info actions.
- App history using UsageStatsManager after Usage Access is enabled.
- Storage page with device partition usage and per-app app/data/cache breakdown when Android returns it.
- Network page with live device-wide receive/transmit throughput and byte counters.
- Device info page with board, hardware string, ABI, CPU core count/frequency where exposed, Android build, kernel, screen and battery readings.

## Android and device limits
This is an ordinary sideloaded APK for Android 11, not a privileged PrimeOS system component. It uses public Android APIs and does not modify firmware, partitions, kernel settings, CPU governors, thermal limits or system security.

Android restricts third-party visibility of unrelated processes and process memory on newer versions. The Processes page shows only data the device exposes. The app can request termination of background processes through Android, but cannot perform privileged Force Stop, reliably terminate foreground/system apps, or guarantee that a task will end.

CPU frequency files, thermal state, battery current and per-UID traffic counters may be hidden by the Primebook firmware; when unavailable, the app indicates that rather than inventing values. No CPU overclocking or thermal-protection bypass is attempted.

## Permissions and setup
- Usage Access: required for app history and per-app storage queries. Enable it in Android Settings → Special app access → Usage access → Task Manager.
- Package visibility: the app requests visibility of installed packages so its application inventory can show them.
- Background-process request: Android may limit or ignore it depending on process importance and device policy.

## Build
GitHub Actions builds a debug APK on each source push. The build artifact is named PrimeTaskManager-Windows11-v3-apk; the workflow also publishes a copy at distribution/PrimeTaskManager.apk.

Target SDK 30; minimum SDK 26. Built for personal sideloading and testing on Primebook WiFi Gen 1. Physical device validation is still required.
