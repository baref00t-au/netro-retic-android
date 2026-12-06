# Netro Retic

A clean, fast native Android app (Kotlin + Jetpack Compose + Material 3) for managing a **Netro Sprite** reticulation / irrigation controller via the **Netro Public API (v1 & v2)**.

## Features

- **Home Dashboard & Android Widget**
  - Live controller status card (`ONLINE`, `WATERING`, `STANDBY`, `OFFLINE`), firmware info, last-active timestamp, and daily API token budget (`token_remaining / token_limit`).
  - **Instant Startup Cache** — renders your last snapshot immediately on launch while refreshing in the background.
  - **Live Active Watering Card, Auto-Sync & Quick Settings Tile** — Appears instantly on manual start (with optimistic countdown + cloud confirmation), auto-syncs on app resume and scheduled start times, shows an ongoing notification with a shade **Stop** button, and includes an Android **Quick Settings Tile** for 1-tap Stop All from your pull-down shade.
  - **AI / Temperature Watering Advisor** — Uses Open-Meteo's free 7-day forecast (temperatures, **FAO-56 ET₀** evapotranspiration, wind, rainfall, sunrise) + live zone moisture + plant types to recommend optimal watering windows, per-zone minutes/frequency, rain delays, and optional **Gemini AI** briefings — plus a 1-tap **Sync Local Rain** banner when ≥ 2 mm of rain is detected.
  - **Home-Screen Widget** (`4×2` resizable) displaying live Sprite status, next scheduled run, **Refresh**, and **Stop All**.
  - One-tap **Standby / Resume** toggle, **Rain Delay** (skip 1–14 days), and **1-Tap Local Weather Sync** powered by Open-Meteo (zero API key required, with suburb/city search).
  - **Quick Presets with Per-Zone Durations** — Run and save multi-zone routines with individual durations per zone (e.g., *Lawn 12m, Veggies 6m, Trees 15m*) with safety confirmation.
- **Zones**
  - Quick `5m` and `10m` manual runs per zone (with optional pocket-tap confirmation & haptic feedback), or a custom duration (`1–60m`) + start delay sheet.
  - **Multi-Zone Run & Preset Builder** supporting shared or per-zone custom durations.
  - **Custom Local Zone Names, Icons & Flow Rates (L/min)** — assign friendly labels, icons (*Lawn*, *Garden Bed*, *Veggies*, *Trees*, *Verge*, *Pots*, *Drip*), and flow rates stored locally via DataStore.
- **Schedule & Watering Analytics**
  - **7-day / 14-day Watering Runtime, Litres & Cost Analytics** card showing total minutes, estimated Litres/kL & water cost (`$/kL`), Auto vs. Manual breakdown, and per-zone horizontal proportion bars.
  - Date-grouped **Upcoming** and **History** views with zone filter chips, Standby explanation with 1-tap Resume, and quick Rain Delay access.
- **Moisture, Weather & Whisperer Sensors**
  - Live **Netro Whisperer** soil sensor cards (`sensor_data.json`: moisture %, temperature °C, sunlight klux, battery %).
  - Per-zone soil moisture status (`Dry`, `Moderate`, `Healthy`), 7-day history bar charts, manual moisture override (`0–100%`), and Open-Meteo local rainfall/weather sync.
- **Multi-Controller, Theme & Auto-Updates**
  - Switch between **multiple Netro controllers** from the top bar, and toggle between **API v2 (API Key)** and **API v1 (Serial Number)** with a live **Test** check.
  - **Light / Dark / System** theme picker, pocket-tap protection toggle, notifications toggle, and offline **Demo Mode**.
  - **Automatic GitHub Updates** — checks GitHub Releases on app launch (and manually in Settings), downloads the new APK with a progress bar, and launches Android's installer in-app.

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

## Auto-Updates via GitHub Releases

On launch (and via **Settings → App Updates → Check**), Netro Retic checks the latest GitHub Release at:

```
https://api.github.com/repos/baref00t-au/netro-retic-android/releases/latest
```

When a release tag (e.g., `v1.2.0`) is newer than the installed `versionName` and includes an `.apk` asset, the app shows an **Update Available** banner on the Home screen and lets you download and install it directly.

### Publishing a new release

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`, commit, and push.
2. Push a matching tag (e.g. `git tag v1.2.0 && git push origin v1.2.0`) — the included [release workflow](.github/workflows/release.yml) runs unit tests, builds the APK, and creates the GitHub Release automatically.

> **Important (consistent APK signing for in-place updates):** Android only allows an APK to upgrade an existing install in-place if both APKs are signed with the **same keystore**.
> - **Option A (One-time setup script — recommended):** Run `powershell -ExecutionPolicy Bypass -File ".\scripts\setup-release-signing.ps1"` to generate a gitignored `release.keystore`, save `signing.*` into `local.properties`, and upload the 4 secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) to GitHub Actions automatically.
> - **Option B (Local release script):** Run `.\scripts\publish-release.ps1 -Version 1.2.0` to build with your consistent local keystore and publish via `gh release create`.

## API Coverage & Limitations

See [docs/NETRO_API.md](docs/NETRO_API.md) for the complete list of supported Netro Public API endpoints, rate-limit handling (2,000 calls/day), and known public API boundaries (such as recurring smart program editing and initial Wi-Fi provisioning remaining in Netro's official app/portal).
