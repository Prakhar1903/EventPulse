import { Router } from 'express';

export const privacyRouter = Router();

const PRIVACY_HTML = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>Privacy Policy - EventPulse</title>
  <style>
    body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; line-height: 1.6; color: #1E293B; max-width: 800px; margin: 40px auto; padding: 0 20px; }
    h1 { color: #0F172A; border-bottom: 2px solid #E2E8F0; padding-bottom: 12px; }
    h2 { color: #1E293B; margin-top: 28px; }
    .badge { display: inline-block; background: #E0F2FE; color: #0369A1; padding: 4px 10px; border-radius: 999px; font-size: 13px; font-weight: 600; margin-bottom: 20px; }
    .card { background: #F8FAFC; border: 1px solid #E2E8F0; border-radius: 12px; padding: 20px; margin: 20px 0; }
  </style>
</head>
<body>
  <h1>EventPulse Privacy Policy</h1>
  <div class="badge">Last Updated: November 2026 • Policy Version 1.0.0</div>

  <p>EventPulse is a student deadline and opportunity tracking application designed with privacy-first principles. We do not sell your personal data or track your browsing activity.</p>

  <div class="card">
    <h3>Key Privacy Commitments</h3>
    <ul>
      <li><strong>100% On-Device Notification Filtering:</strong> EventPulse only inspects notifications from apps you explicitly whitelist. All OTPs, two-factor authentication codes, and financial or banking texts are discarded immediately on-device via regular expressions before any network request is made.</li>
      <li><strong>No Account Required:</strong> EventPulse functions fully without requiring any account creation or personal identification in v1.</li>
      <li><strong>Transient AI Text Extraction:</strong> Text or flyer text shared explicitly by the user is processed transiently by the Gemini API solely to extract structured event dates and links. No notification text is retained for ad targeting.</li>
      <li><strong>Local Alarm Scheduling:</strong> Alarms and deadlines are scheduled and stored locally on your device using Android's native AlarmManager and Room database.</li>
    </ul>
  </div>

  <h2>1. Data We Access and Collect</h2>
  <p><strong>Notification Data (Optional):</strong> If you grant Notification Access, EventPulse reads incoming alerts only from your selected whitelist apps to identify event deadlines. This access is entirely optional.</p>
  <p><strong>Shared Content:</strong> When you use Android's Share Sheet or Photo Picker to share a notice or image flyer into EventPulse, text is extracted locally via Google Play Services ML Kit OCR.</p>
  <p><strong>Crash & Feedback Logs:</strong> If you use the "Report AI Issue" feature, you submit the snippet of the disputed text and chosen issue type to help tune extraction prompts.</p>

  <h2>2. Permissions Justification</h2>
  <ul>
    <li><code>SCHEDULE_EXACT_ALARM</code>: Allows the app to trigger loud reminder alarms at the exact pre-configured times (e.g. 2 hours and 1 hour before a critical deadline).</li>
    <li><code>USE_FULL_SCREEN_INTENT</code>: Allows the alarm ringing screen to display directly over the device lockscreen so you do not miss critical registration cutoffs.</li>
    <li><code>BIND_NOTIFICATION_LISTENER_SERVICE</code>: Allows optional detection of college portal or messaging alerts.</li>
  </ul>

  <h2>3. Contact Us</h2>
  <p>For questions or privacy inquiries, contact the EventPulse team at: <a href="mailto:privacy@eventpulse.app">privacy@eventpulse.app</a></p>
</body>
</html>`;

privacyRouter.get('/', (req, res) => {
  res.setHeader('Content-Type', 'text/html; charset=utf-8');
  res.send(PRIVACY_HTML);
});
