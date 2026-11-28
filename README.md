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
- **Visual Notice & QR Scanner (On-Device)**
  - Captures full-resolution camera photos (`FileProvider` + `TakePicture`) or gallery flyers.
  - Runs **Google ML Kit Text Recognition (`19.0.2`)** and **ML Kit Barcode Scanning (`18.3.1`)** locally on-device to extract announcement text and `http://`/`https://` QR registration links.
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
| **Backend** | Node.js (`>= 22`), Express, Zod, Helmet, Rate Limit, `@google/generative-ai` (`gemini-1.5-flash` with offline regex fallback) |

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

Debug builds point `BuildConfig.BASE_URL` to `http://10.0.2.2:3000/api/v1/` for the Android Emulator.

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
