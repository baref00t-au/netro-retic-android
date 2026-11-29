# Netro Retic

A clean, fast native Android app (Kotlin + Jetpack Compose + Material 3) for managing a **Netro Sprite** reticulation / irrigation controller via the **Netro Public API (v1 & v2)**.

## Features

- **Home Dashboard**
  - Live controller status card (`ONLINE`, `WATERING`, `STANDBY`, `OFFLINE`), firmware info, last-active timestamp, and daily API token budget (`token_remaining / token_limit`).
  - **Live Active Watering Card** with a 1-second local countdown timer, progress bar, source badge (`MANUAL`, `FIX`, `SMART`), and a prominent **Stop All Watering** button.
  - One-tap **Standby / Resume** toggle, **Rain Delay** (skip 1–14 days), and **Report Local Weather** dialog.
  - **Quick Presets** strip with safety confirmation before starting multi-zone runs, plus **Next Scheduled Run** and a 6-zone overview grid.
- **Zones**
  - Quick `5m` and `10m` manual runs per zone, or a custom duration (`1–60m`) + start delay sheet.
  - **Multi-Zone Run & Preset Builder** to run multiple zones sequentially or save reusable quick presets.
  - **Custom Local Zone Names** — give hardware zones friendly labels (*Front Lawn*, *Backyard*, *Veggie Patch*) stored locally via DataStore.
- **Schedule**
  - Date-grouped **Upcoming** and **History** views with zone filter chips and quick Rain Delay access.
- **Moisture & Weather**
  - Per-zone soil moisture status (`Dry`, `Moderate`, `Healthy`), 7-day history bar charts, manual moisture override (`0–100%`), and local rainfall/weather reporting.
- **Settings & Demo Mode**
  - Switch seamlessly between **Netro Public API v2 (API Key)** and **v1 (Serial Number)** with a live **Test Connection** check.
  - Built-in **Demo Mode** simulating a 6-zone Sprite so you can test every button without opening real valves.

## Prerequisites

- **JDK 17+** (or Android Studio's bundled JBR)
- **Android SDK 36** (`minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`)
- A **Netro v2 API Key** (recommended, generated at `https://www.netrohome.com/shop` → **Account** → **API Key**) or your controller's **Serial Number** (API v1)

## Quick Start

### 1. Configure your Netro API key securely (optional)

Never commit your API key or serial number to Git. Use the bundled PowerShell helper to prompt securely (masked input), verify read-only connectivity, and write only to the gitignored `local.properties` file:

```powershell
powershell -ExecutionPolicy Bypass -File ".\scripts\set-netro-key.ps1"
```

Alternatively, skip this step and enter your API key directly inside the app's **Settings** sheet on your phone.

### 2. Build & run unit tests

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

The debug APK is written to:
```
app/build/outputs/apk/debug/app-debug.apk
```

### 3. Deploy to an Android phone over USB

Enable **USB debugging** on your phone, connect via USB, and run:

```powershell
adb install -r "app\build\outputs\apk\debug\app-debug.apk"
adb shell am start -n com.netroretic.app/.MainActivity
```

## Architecture

```text
app/src/main/kotlin/com/netroretic/app/
├── MainActivity.kt                 # Edge-to-edge Compose host
├── data/
│   ├── api/
│   │   ├── NetroApiClient.kt       # OkHttp + kotlinx.serialization client (NPA v1 & v2)
│   │   └── MockNetroApiClient.kt   # Interactive offline Demo Mode controller
│   ├── model/NetroModels.kt        # API DTOs, flexible v1/v2 ID serializer, presets
│   ├── prefs/NetroPreferences.kt   # Jetpack DataStore persistence (credentials, zone names, presets)
│   └── repository/NetroRepository.kt
└── ui/
    ├── NetroViewModel.kt           # StateFlow UI state, 1s local countdown, 30s active-watering refresh
    ├── NetroReticApp.kt            # Material 3 Scaffold, pull-to-refresh, 4-tab navigation, dialogs
    ├── screens/
    │   ├── DashboardScreen.kt
    │   ├── ZonesScreen.kt
    │   ├── SchedulesScreen.kt
    │   ├── MoistureScreen.kt
    │   └── ActionSheets.kt         # Run zone, multi-zone/presets, rain delay, weather, moisture, settings
    ├── theme/                      # Botanical emerald & hydro sky light/dark Material 3 theme
    └── util/NetroTimeUtils.kt      # UTC/local time parsing, duration & countdown formatting
```

## API Coverage & Limitations

See [docs/NETRO_API.md](docs/NETRO_API.md) for the complete list of supported Netro Public API endpoints, rate-limit handling (2,000 calls/day), and known public API boundaries (such as recurring smart program editing and initial Wi-Fi provisioning remaining in Netro's official app/portal).
