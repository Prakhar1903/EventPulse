# EventPulse Google Play Store Submission Checklist (Android 16 / API 36)

> Target: Google Play Console Release (Closed Testing & Production)  
> Application ID: `com.eventpulse.app`  
> SDK Target: `compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`

---

## 1. App Store Listing Metadata

| Field | Value |
|---|---|
| **App Name** | EventPulse: Student Deadlines |
| **Short Description** | Track college, hackathon, and placement deadlines with smart alarms & offline OCR. |
| **Full Description** | EventPulse ensures university students never miss critical opportunities. Capture hackathon registrations, campus placement drives, workshop deadlines, and assignment cutoffs with smart reminders.<br><br>Features:<br>• Automatic Notification & Share Sheet Capture: Share event flyers or notices from messaging apps directly into EventPulse.<br>• On-Device ML Kit OCR: Fast text recognition right on your phone without uploading your personal images.<br>• Gemini AI Date & Deadline Extraction: Resolves relative times ("this Friday 5 PM", "tomorrow midnight") into exact reminders.<br>• Dual-Stage Loud Alarms: Rings 2 hours and 1 hour before deadlines with lockscreen full-screen alarm ringing.<br>• Schedule Clash Warning: Detects conflicting deadlines within a 60-minute window.<br>• Google Calendar Integration: Add any event to your personal Google Calendar in 1 tap without requiring calendar permissions.<br>• 100% Privacy Safeguard: Filters out all OTPs and banking alerts on-device before any processing. |
| **Category** | Productivity |
| **Content Rating** | Everyone (PEGI 3 / ESRB Everyone) |
| **Privacy Policy URL** | `https://eventpulse-backend-8o5p.onrender.com/api/v1/privacy` |
| **Support Email** | `support@eventpulse.app` |

---

## 2. Google Play Data Safety Form Answers

| Question | Answer | Details / Justification |
|---|---|---|
| Does your app collect or share user data? | **Yes (Minimal)** | Only user-submitted event text is processed transiently. |
| Is all data encrypted in transit? | **Yes** | All network traffic uses HTTPS (TLS 1.3). |
| Can users request data deletion? | **Yes** | Local data is wiped on app uninstall or Clear Storage. No remote account exists. |
| Personal Info (Name, Email, Phone) | **No** | No user login or account required in v1. |
| Financial / Payment Info | **No** | OTPs and banking messages are strictly filtered on-device via regex. |
| Health / Fitness Info | **No** | None collected. |
| Photos and Videos | **Yes (Ephemeral poster images)** | Compressed poster images (`≤1280px` JPEG) are sent transiently to Gemini Vision for event extraction and never stored on the server. |
| App Activity / User Content | **Yes (Ephemeral text)** | Extracted text is sent transiently to Gemini AI for deadline parsing and not retained. |

---

## 3. High-Risk / Special Permissions Declarations

### A. `SCHEDULE_EXACT_ALARM`
- **Use Case**: Timed alarms before immutable event/registration submission cutoffs (2h and 1h).
- **Declaration Statement**:
  > *"EventPulse is a deadline reminder application. Users rely on exact alarms to be woken up or alerted before hard registration deadlines for competitive hackathons, scholarship applications, and campus placement drives where late submissions are strictly rejected."*
- **Failover**: If the user denies or revokes exact alarms, the app seamlessly falls back to `WorkManager` background tasks.

### B. `USE_FULL_SCREEN_INTENT`
- **Use Case**: AlarmActivity ringing over lockscreen to wake up the student when a deadline is imminent.
- **Runtime Guard**: Guarded with `notificationManager.canUseFullScreenIntent()` on Android 14+ (API 34+).
- **Declaration Statement**:
  > *"EventPulse utilizes full-screen intents exclusively when an active deadline alarm rings, allowing the user to view the event details, snooze, or dismiss the alarm from their lockscreen."*

### C. `BIND_NOTIFICATION_LISTENER_SERVICE` (Optional)
- **Use Case**: Reading incoming event announcements from user-whitelisted portal and communication apps.
- **Privacy Protections**:
  - Filtered exclusively against apps chosen by the user in Settings.
  - Sensitive regex filter (`SENSITIVE_EXCLUSION_PATTERN`) drops all OTPs, verification codes, and financial texts on-device before any network transfer.
  - App is 100% usable without this permission (users can paste text or use the Photo Picker).

---

## 4. Video Demo Script for Google Play Reviewers

Prepare a 60–90 second YouTube unlisted video demonstrating these 3 flows:

1. **Flow 1: In-App Test Simulator (0:00 - 0:25)**
   - Open EventPulse → Go to **Settings**.
   - Tap **"Simulate Sample Event & Ring Alarm"** (e.g. *Hackathon (MLH Global Hack)*).
   - Show the full-screen ringing alarm appearing over the lockscreen with the dual-direction slider (Slide left to Snooze, Slide right to Dismiss).
   - Tap **"Open Registration Portal"** to demonstrate dynamic apply URL routing.

2. **Flow 2: Share Sheet & On-Device OCR (0:25 - 0:50)**
   - Open Android Gallery or a messaging app with a sample event poster.
   - Tap **Share** → Choose **EventPulse**.
   - Show EventPulse opening to **CaptureScreen**, running ML Kit OCR locally, displaying the AI Review Card with confidence score, and checking for schedule clashes.
   - Tap **"Save & Set Alarms"**.

3. **Flow 3: Google Calendar & Schedule (0:50 - 1:15)**
   - Switch to **Schedule** tab.
   - Show the saved event countdown.
   - Tap **"Calendar"** to show Android's native Calendar event dialog populated with title and deadline.

---

## 5. 14-Day Closed Testing Protocol (Google Play Requirement)

- **Target Tester Count**: 18 active testers (exceeds Google Play's 12–20 requirement).
- **Track**: Closed Testing (Alpha).
- **Duration**: 14 consecutive days of active testing.
- **Tester Feedback Channels**: In-app **"Report AI Issue"** button wired to `POST /api/v1/feedback`.
- **Target Metrics**: Zero crash rate (`< 0.1%`), 100% compliance with Android 16 edge-to-edge system bars.
