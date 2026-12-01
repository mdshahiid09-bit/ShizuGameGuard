# ShizuGameGuard

**ShizuGameGuard** is an open-source, rootless Android utility powered by **Shizuku** (`UID 2000`) that automatically restricts selected background apps while you are playing a game—and restores everything back to normal the moment you exit.

Built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, and **Shizuku UserService AIDL IPC**.

---

## Features

- **Select Your Games:** Choose any installed games (e.g., Free Fire, Free Fire MAX, BGMI, CODM) as triggers.
- **Custom App Blocklist:** Add any installed apps (Instagram, YouTube, Play Store, Chrome, etc.) with per-app toggles:
  - **Bg Exec (`AppOps`):** Sets `RUN_IN_BACKGROUND`, `RUN_ANY_IN_BACKGROUND`, and `WAKE_LOCK` to `ignore`.
  - **Bg Net (`NetPolicy`):** Restricts background network access (`cmd netpolicy`) to prevent ping spikes.
  - **Force Stop:** Stops already-running background processes (`am force-stop`) when your game launches.
- **Automatic Restore on Exit:** Saves an exact pre-game **Room snapshot** before restricting any app and automatically restores every app to its original state after you leave the game (with configurable exit debounce & boot recovery).
- **100% Ban-Safe:** Never touches or modifies any game files, memory, or OBBs—only manages standard Android OS background policies for your other apps.

---

## Requirements

1. Android 8.0+ (API 26+)
2. **[Shizuku](https://shizuku.rikka.app/)** installed and running (via Wireless Debugging, ADB, or Root)
3. **Usage Access** permission (ShizuGameGuard can auto-grant this to itself via Shizuku)

---

## Architecture

- **UI:** Jetpack Compose + Material 3 (`DashboardScreen`, `GamesScreen`, `BlockedAppsScreen`, `LogsScreen`) with animated `PulseShieldIndicator`.
- **IPC Layer:** `IShizuGuardService.aidl` + `ShizuGuardUserService` running in Shizuku's privileged shell process.
- **Persistence:** Room (`SelectedGameEntity`, `RestrictedAppEntity`, `ActiveSnapshotEntity`, `SessionLogEntity`) + DataStore Preferences.
- **Background Monitor:** `GameGuardService` (`ForegroundService` + `UsageStatsManager` + `GameGuardStateMachine`) and `BootRecoveryReceiver`.

---

## Build from Source

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug
```

## License

MIT License — see [LICENSE](LICENSE).
