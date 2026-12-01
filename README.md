# EventPulse

A native Android deadline tracker, notice scanner, and multi-stage alarm engine built with **Jetpack Compose (Material 3)** and backed by a **Node.js / Express** extraction API powered by **Google Gemini** (with offline regex fallback).

---

## Features

- **2-Stage + Custom Alarms**
  - Schedules configurable **Early Warning** and **Final Warning** alarms derived from a single epoch cutoff timestamp (`deadlineTimestamp`), plus an optional **Custom 3rd Alarm** via time picker.
  - Uses `SCHEDULE_EXACT_ALARM` with runtime `canScheduleExactAlarms()` checks and automatic `WorkManager` fallback, plus guarded `USE_FULL_SCREEN_INTENT` lockscreen alerts.
  - Restores active alarms across device reboots via `BootReceiver`.
- **Mark as Applied & Post-Deadline Follow-Up**
  - Marking an event as **Applied** (or swiping right on a card) immediately silences pending registration-cutoff alarms while preserving CTC, eligibility, portal links, and personal notes.
  - Schedules a gentle WorkManager reminder 5 minutes after cutoff if an event is still unapplied, with a 1-tap **Mark Applied** notification action.
- **Hybrid AI Vision & On-Device ML Kit Scanner**
  - Captures full-resolution camera photos (`FileProvider` + `TakePicture`), gallery flyers, or shared text.
  - Runs **Google ML Kit Text Recognition (`19.0.2`)** and **ML Kit Barcode Scanning (`18.3.1`)** on-device to extract `http://`/`https://` QR registration links and local OCR text.
  - Compresses posters (max `1280px` JPEG) and sends them to **`POST /api/v1/events/extract`** where **Gemini 2.5 Flash Vision** reads stylized posters, multi-column flyers, and tables directly (with automatic offline regex fallback if no internet or API key is configured).
- **Optional Notification Capture**
  - Optional `NotificationListenerService` that filters strictly by user-selected apps (via a searchable installed-app picker in Settings) and drops OTP, 2FA, and banking alerts locally on-device via regex.
- **On-Device Student Profile & Eligibility Matcher**
  - Save Branch, CGPA, Graduation Batch, and Active Backlogs locally (never uploaded) to highlight **Eligible** or **Check Needed** indicators on drive cards.
- **Schedule Productivity & Material 3 UI**
  - Segmented **Drives / Events / All** tabs, day filters (**Today**, **Tomorrow**, **This Week**, **All**, specific dates), and persisted sorting (**Soonest**, **Highest CTC**, **Newest**).
  - Live countdown ticker, tag chips, 1-tap **Share Summary**, swipe-to-delete/apply, expandable detail `ModalBottomSheet` with persisted **Personal Notes**, and **Light / System / Dark** themes with Android 16 edge-to-edge support.
- **Discover Feed & AI Feedback**
  - Filterable curated opportunities feed (`GET /api/v1/events/discover`) and **Report AI Issue** workflow wired to `POST /api/v1/feedback`.

---

## Tech Stack

| Layer | Technologies |
|-------|-------------|
| **Android** | Kotlin, Jetpack Compose, Material 3, MVVM, Dagger Hilt, Room (v3), WorkManager, Retrofit, OkHttp, ML Kit OCR & Barcode Scanning (`minSdk 24`, `compileSdk 36`, `targetSdk 36`) |
| **Backend** | Node.js (`>= 22`), Express, Zod, Helmet, Rate Limit, `@google/generative-ai` (**`gemini-2.5-flash`** multimodal vision + text, with offline regex fallback) |

---

## System Architecture & AI Pipeline

```text
  [Camera / Gallery / Share / Notification]
                     │
                     ▼
   On-Device Pre-Processing (Android)
   ├── ML Kit Barcode Scanning  ──► QR Registration URLs
   ├── ML Kit Text Recognition  ──► Supplemental OCR Text
   └── JPEG Compression (≤1280px) ► Base64 Image Payload
                     │
                     ▼  POST /api/v1/events/extract
   Backend AI Extraction (Node.js + Express + Zod)
   ├── Gemini 2.5 Flash (Multimodal Vision + Text + Relative-Date Resolution)
   └── Offline Regex Fallback (when offline or GEMINI_API_KEY unset)
                     │
                     ▼
   Android Review & Alarm Engine
   ├── Review Card + Clash Detection + "Report AI Issue" (POST /api/v1/feedback)
   ├── Local Eligibility Matcher (CGPA / Branch / Batch / Backlogs)
   └── Room DB (v3) + AlarmManager (SCHEDULE_EXACT_ALARM) + WorkManager
```

### Key API Endpoints ([`docs/api-contract.json`](docs/api-contract.json))

| Method | Endpoint | Purpose |
|--------|----------|---------|
| `POST` | `/api/v1/events/extract` | Extract structured event/deadline JSON from `rawText`, `imageBase64`, or both |
| `GET` | `/api/v1/events/discover` | Paginated, tag/category-filterable curated opportunities feed |
| `POST` | `/api/v1/feedback` | Submit "Report AI Issue" corrections for extraction quality |
| `GET` | `/api/v1/health` | Backend health probe |
| `GET` | `/api/v1/privacy` | Privacy policy page |

---

## Project Structure

```text
EventPulse/
├── android/                  # Native Kotlin + Jetpack Compose Android app
├── backend/                  # Express API (extract, discover, feedback, privacy, health)
├── docs/
│   ├── api-contract.json     # Shared API request/response contract
│   └── play-store-checklist.md
└── scripts/
    ├── audit.sh              # Pre-launch security & Play Store compliance checks
    └── launch-eventpulse.sh  # One-click backend + Android emulator launcher
```

---

## Getting Started

### 1. Backend

```bash
cd backend
npm install
cp .env.example .env
# Optional: set GEMINI_API_KEY in .env (falls back to offline regex extraction if omitted)
npm start
```

Health check: `GET http://localhost:3000/api/v1/health`

### 2. Android App

Debug builds default `BuildConfig.BASE_URL` to `http://10.0.2.2:3000/api/v1/` (Android Emulator) and can be overridden for physical devices in gitignored `android/local.properties` (`DEBUG_BASE_URL=http://<LAN_IP>:3000/api/v1/`). Release builds point to `https://eventpulse-api.onrender.com/api/v1/`.

```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```

Run the Play Store compliance audit:

```bash
bash scripts/audit.sh
```

### 3. One-Click Dev Launcher (Linux)

Start both the backend server and the Android Emulator (`Pixel_7_Pro`) together:

```bash
./scripts/launch-eventpulse.sh          # Start backend + emulator + launch app
./scripts/launch-eventpulse.sh --status # Check running state
./scripts/launch-eventpulse.sh --stop   # Stop both cleanly
```

---

## Privacy & Permissions

- **No mandatory login** is required.
- **Notification Access** is 100% optional, strictly limited to user-whitelisted packages, and filters out OTP/banking messages locally before any processing.
- **Student Profile** data used for eligibility matching stays strictly on-device.

---

## Screenshots

### Light Mode
| Schedule | Event Detail Sheet | Student Profile & Settings | App Picker |
|---|---|---|---|
| <img src="docs/screenshots/01_schedule.png" width="200" alt="Schedule (Light)" /> | <img src="docs/screenshots/02_detail_sheet.png" width="200" alt="Detail Sheet (Light)" /> | <img src="docs/screenshots/06_settings_profile.png" width="200" alt="Settings & Profile (Light)" /> | <img src="docs/screenshots/07_app_picker.png" width="200" alt="App Picker (Light)" /> |

### Dark Mode
| Capture | AI Review | Discover | Full-Screen Alarm |
|---|---|---|---|
| <img src="docs/screenshots/03_capture.png" width="200" alt="Capture (Dark)" /> | <img src="docs/screenshots/04_capture_review.png" width="200" alt="AI Review (Dark)" /> | <img src="docs/screenshots/05_discover.png" width="200" alt="Discover (Dark)" /> | <img src="docs/screenshots/08_alarm_lockscreen.png" width="200" alt="Alarm Lockscreen (Dark)" /> |
