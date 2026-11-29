# Netro Public API Reference & Integration Notes

Netro Retic communicates with Netro controllers via the **Netro Public API (NPA)** over HTTPS. Once joined to home Wi-Fi, the Netro Sprite connects outbound to Netro's cloud and does not expose a local LAN HTTP API for regular daily control.

## Base URLs & Authentication

| Version | Base URL | Auth (`key`) | How to obtain |
| --- | --- | --- | --- |
| **API v2** (recommended) | `https://api.netrohome.com/npa/v2/` | 32-character encrypted API Key | `https://www.netrohome.com/shop` → **Log In** → **Account** → **API Key** → **Generate API Key** |
| **API v1** | `https://api.netrohome.com/npa/v1/` | Controller Serial Number | Netro app → Settings → Controller Info (or back of unit) |

## Endpoints Used by Netro Retic

| Endpoint | Method | Purpose |
| --- | --- | --- |
| `info.json` | `GET` | Fetch controller status (`ONLINE`, `WATERING`, `STANDBY`, `OFFLINE`), firmware version, `last_active`, zone list (`ith`, `name`, `enabled`, `smart`), and daily token quota. |
| `schedules.json` | `GET` | Fetch upcoming (`VALID`), active (`EXECUTING`), and past (`EXECUTED`) watering schedules over a date range (`start_date` .. `end_date`). |
| `moistures.json` | `GET` | Fetch daily soil moisture estimates (`0–100%`) per zone. |
| `water.json` | `POST` | Start manual watering for one or more zones (`zones`, `duration` in minutes, optional `delay` in minutes). |
| `stop_water.json` | `POST` | Immediately stop all active watering and pending manual runs. |
| `no_water.json` | `POST` | Pause/skip scheduled watering for `days` (1–30). |
| `set_status.json` | `POST` | Enable controller (`status: 1` → `ONLINE`) or set to Standby (`status: 0` → `STANDBY`). |
| `set_moisture.json` | `POST` | Override Netro's estimated soil moisture (`0–100`) for selected zones. |
| `report_weather.json` | `POST` | Report local weather conditions (`condition`, `rain` in mm, `t_max`, `t_min`) to improve smart scheduling. |

## Rate Limiting (2,000 calls/day)

Netro enforces a daily limit of **2,000 API calls per device**, resetting at `00:00:00 UTC`. Every response returns `meta.token_remaining`, `meta.token_limit`, and `meta.token_reset`.

To stay well within quota:
- A manual refresh performs 3 parallel `GET` requests (`info`, `schedules`, `moistures`).
- When idle, Netro Retic performs **no background polling** — data updates on launch, pull-to-refresh, or after sending a control command.
- When actively watering (`WATERING` / `EXECUTING`), the 1-second countdown timer ticks purely on-device (0 API calls), and the app performs a gentle status sync every 30 seconds until watering stops.

## Known Netro Public API Boundaries

The following configuration actions are not exposed by Netro's Public API and remain managed via the official Netro app or web portal:
- Initial Wi-Fi setup / AP provisioning
- Creating or editing recurring Smart / Fixed programs
- Editing physical plant, soil, slope, or sprinkler nozzle profiles
- Renaming zones on Netro's cloud (Netro Retic works around this by supporting local custom zone names stored on-device)
