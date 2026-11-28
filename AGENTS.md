# EventPulse (P17) — Workspace Rules

## Architecture & Stack
- 100% Native Android in `android/` (Kotlin, Jetpack Compose, Material 3, MVVM, Hilt, Room, WorkManager, Retrofit, Google Play Services ML Kit OCR). NO React Native, NO Flutter, NO XML except the ported `activity_alarm.xml`.
- Backend in `backend/` (Node.js 26 LTS, Express, Zod, MongoDB or PostgreSQL, Gemini API via `process.env.GEMINI_API_KEY`).
- Android SDK config: `minSdk = 24`, `compileSdk = 36`, `targetSdk = 36` (Android 16 mandatory edge-to-edge).
- Reuse proven native logic from `legacy_reference/` (`AlarmScheduler`, `AlarmReceiver`, `AlarmActivity`, `BootReceiver`, `PlacementNotificationListener`, `DeadlineParser`) — refactor package name to `com.eventpulse.app`.

## Hard Play Store & Security Constraints
- ZERO hardcoded university names, LPU/UMS package IDs, or `ums.lpu.in` URLs anywhere in code, manifest, or strings.
- Remove `USE_EXACT_ALARM`. Use `SCHEDULE_EXACT_ALARM` with `canScheduleExactAlarms()` runtime checks and `WorkManager` fallback.
- Guard `USE_FULL_SCREEN_INTENT` with `canUseFullScreenIntent()` and always provide a rich heads-up notification fallback with Snooze/Cancel action buttons.
- NotificationListenerService MUST filter strictly by user-selected apps on-device, drop OTP/banking messages locally via regex, and remain 100% optional.
- NO mandatory login wall in v1.
- NEVER hardcode API keys or ngrok URLs in `android/`. Split `BuildConfig.BASE_URL` between debug (`http://10.0.2.2:3000/api/v1/`) and release (Render HTTPS URL).
- Every AI-extracted event review card MUST include a "Report AI Issue" button wired to `POST /api/v1/feedback`.
- Keep all DTOs strictly aligned with `docs/api-contract.json`.
