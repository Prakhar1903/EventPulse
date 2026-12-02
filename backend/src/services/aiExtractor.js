import { GoogleGenerativeAI } from '@google/generative-ai';
import { z } from 'zod';

const geminiOutputSchema = z.object({
  isEventOrDeadline: z.boolean().nullish().transform((v) => v ?? true),
  title: z.string().nullish().transform((v) => (v && v.trim()) || 'New Event Notification'),
  organizer: z.string().nullish().transform((v) => (v && v.trim()) || 'Campus / Community Organizer'),
  category: z.enum([
    'placement', 'hackathon', 'workshop', 'exam',
    'assignment', 'contest', 'career_fair', 'other'
  ]).catch('other'),
  eventStartIso: z.string().nullable().optional().default(null),
  eventEndIso: z.string().nullable().optional().default(null),
  registrationDeadlineIso: z.string().nullish().transform((v) => v || new Date(Date.now() + 24 * 3600 * 1000).toISOString()),
  venue: z.string().nullable().optional().default(null),
  applyUrl: z.string().nullable().optional().default(null),
  eligibility: z.string().nullable().optional().default(null),
  packageInfo: z.string().nullable().optional().default(null),
  tags: z.array(z.string()).nullish().transform((v) => v ?? []),
  confidence: z.number().min(0).max(1).nullish().transform((v) => v ?? 0.8)
});

function buildFallbackTitle(text) {
  const firstLine = (text || '')
    .split(/\r?\n/)
    .map((line) => line.trim())
    .find(Boolean) || '';
  const stripped = firstLine
    .replace(/^(?:placement\s+alert|academic\s+notice|urgent\s+notice|update|reminder)\s*:\s*/i, '')
    .trim();
  const sentence = (stripped || firstLine).split(/[.!?](?:\s|$)/)[0].trim();
  if (!sentence) return 'New Event Notification';
  if (sentence.length <= 52) return sentence;
  const wordTrimmed = sentence.slice(0, 52).replace(/\s+\S*$/, '').trim();
  return wordTrimmed || sentence.slice(0, 52).trim();
}

function parseReferenceDate(currentIsoTime) {
  const parsed = new Date(currentIsoTime || Date.now());
  return Number.isNaN(parsed.getTime()) ? new Date() : parsed;
}

function stripJsonFences(text) {
  return text
    .trim()
    .replace(/^```(?:json)?\s*/i, '')
    .replace(/\s*```$/i, '')
    .trim();
}

let aiInstance = null;

function getAIClient() {
  if (!aiInstance && process.env.GEMINI_API_KEY) {
    aiInstance = new GoogleGenerativeAI(process.env.GEMINI_API_KEY);
  }
  return aiInstance;
}

/**
 * Extracts structured event data using Gemini with relative-date resolution.
 */
export async function extractEventDetails({
  rawText = '',
  imageBase64 = null,
  imageMimeType = 'image/jpeg',
  sourceType = 'paste',
  currentIsoTime = new Date().toISOString(),
  timezone = 'Asia/Kolkata'
}) {
  const ai = getAIClient();
  const referenceDate = parseReferenceDate(currentIsoTime);

  const systemInstruction = `You are EventPulse AI, an intelligent event deadline parser and noise filter for college and university students.
Current Client Timestamp: ${referenceDate.toISOString()}
Client Timezone: ${timezone}
Source Type: ${sourceType}

TASKS:
1. NOISE DETECTION: Determine if the text actually describes an event, contest, hackathon, workshop, placement drive, exam, assignment, or deadline. If it is random chatter, OTP, social spam, banking alert, or non-actionable text, set "isEventOrDeadline": false and provide minimal defaults.
2. DATES & TIMES: Resolve all relative date references (e.g. "today", "tonight at 11:59 PM", "tomorrow 5 PM", "this Friday", "closes in 3 hours") relative to ${referenceDate.toISOString()} in timezone ${timezone}. Output ISO 8601 strings.
3. SEPARATION: Carefully distinguish "registrationDeadlineIso" (last date/time to apply/submit) from "eventStartIso" (when the actual hackathon/exam/interview begins) and "eventEndIso".
4. CATEGORIZATION: Choose category strictly from ["placement", "hackathon", "workshop", "exam", "assignment", "contest", "career_fair", "other"].
5. EXTRACT DETAILS & LINKS: Extract clean title, organizer name, venue/platform (e.g. "Online / HackerEarth", "Auditorium 2"), applyUrl (MUST normalize printed links, shortlinks like forms.gle/bit.ly/unstop.com, or www.* domains into a full "https://..." URL, or null if none present), eligibility criteria, package/stipend info, and relevant tech tags (e.g. ["Python", "AI/ML", "Web3"]).

OUTPUT FORMAT: Strict JSON matching this schema:
{
  "isEventOrDeadline": boolean,
  "title": string,
  "organizer": string,
  "category": "placement" | "hackathon" | "workshop" | "exam" | "assignment" | "contest" | "career_fair" | "other",
  "eventStartIso": string | null,
  "eventEndIso": string | null,
  "registrationDeadlineIso": string,
  "venue": string | null,
  "applyUrl": string | null,
  "eligibility": string | null,
  "packageInfo": string | null,
  "tags": string[],
  "confidence": number
}
No markdown formatting, just pure JSON.`;

  if (!ai) {
    return fallbackRegexExtraction(rawText, referenceDate);
  }

  try {
    const model = ai.getGenerativeModel({
      model: 'gemini-2.5-flash',
      systemInstruction,
      generationConfig: {
        responseMimeType: 'application/json'
      }
    });

    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), 15_000);
    let response;
    try {
      const requestOptions = { signal: controller.signal };
      if (imageBase64 && imageBase64.trim().length > 0) {
        const cleanBase64 = imageBase64.replace(/^data:image\/\w+;base64,/, '').trim();
        const promptText = rawText && rawText.trim().length > 0
          ? `Analyze this event poster/screenshot and extract all structured event details. Supplemental on-device OCR/QR context:\n${rawText}`
          : 'Analyze this event poster/screenshot and extract all structured event details.';
        response = await model.generateContent(
          [
            { inlineData: { data: cleanBase64, mimeType: imageMimeType || 'image/jpeg' } },
            { text: promptText }
          ],
          requestOptions
        );
      } else {
        response = await model.generateContent(rawText, requestOptions);
      }
    } finally {
      clearTimeout(timeoutId);
    }

    const cleaned = stripJsonFences(response.response.text());
    const validated = geminiOutputSchema.parse(JSON.parse(cleaned));
    return {
      ...validated,
      applyUrl: normalizeExtractedUrl(validated.applyUrl) || extractUrlFromText(rawText),
      extractedVia: 'gemini'
    };
  } catch (error) {
    console.error('Gemini extraction error, using offline regex fallback:', error);
    return fallbackRegexExtraction(rawText, referenceDate);
  }
}

function normalizeExtractedUrl(rawUrl) {
  if (!rawUrl || typeof rawUrl !== 'string') return null;
  const cleaned = rawUrl.trim().replace(/[.,;:!?)\]>'"]+$/, '');
  if (!cleaned || /\s/.test(cleaned)) return null;
  if (/^(mailto:|tel:|ftp:|wifi:|smsto:)/i.test(cleaned)) return null;
  if (cleaned.includes('@') && !/^https?:\/\//i.test(cleaned)) return null;
  const candidate = /^https?:\/\//i.test(cleaned)
    ? cleaned
    : (cleaned.includes('://') ? null : `https://${cleaned}`);
  if (!candidate) return null;
  try {
    const parsed = new URL(candidate);
    if (parsed.hostname && (parsed.hostname.includes('.') || parsed.hostname === 'localhost')) {
      return candidate;
    }
  } catch {
    return null;
  }
  return null;
}

function extractUrlFromText(text = '') {
  const explicitMatch = text.match(/https?:\/\/[^\s<>"{}|\\^`]+/i);
  if (explicitMatch) {
    const normalized = normalizeExtractedUrl(explicitMatch[0]);
    if (normalized) return normalized;
  }
  const domainMatch = text.match(
    /(?<![@.\w-])((?:www\.(?:[a-z0-9-]+\.)+[a-z]{2,}(?:\/[^\s<>"{}|\\^`]*)?)|(?:[a-z0-9-]+\.)+(?:com|org|io|in|edu|gov|dev|ai|co|net|app|me|gle|ly|gg)\/[^\s<>"{}|\\^`]*)/i
  );
  if (domainMatch) {
    return normalizeExtractedUrl(domainMatch[1]);
  }
  return null;
}

/**
 * Offline regex parser fallback when API key is missing or network fails.
 */
function fallbackRegexExtraction(rawText = '', referenceDate = new Date()) {
  const text = rawText || '';

  // Check if text looks like an event or notice
  const isLikelyEvent = /(?:deadline|apply|register|submission|hackathon|workshop|placement|drive|internship|contest|exam|quiz)/i.test(text);

  // Extract and normalize full URLs, www.* domains, and shortlinks
  const applyUrl = extractUrlFromText(text);

  // Extract Package / Stipend
  const pkgMatch = text.match(/(\d+(?:\.\d+)?\s*(?:LPA|lpa|CTC|ctc|k\/month|per month|Stipend))/i);
  const packageInfo = pkgMatch ? pkgMatch[0] : null;

  // Parse basic relative day/time cues before defaulting +24h
  const defaultDeadline = new Date(referenceDate.getTime() + 24 * 60 * 60 * 1000);
  const resolvedDeadline = new Date(referenceDate.getTime());
  let matchedDateCue = false;
  if (/\btomorrow\b/i.test(text)) {
    resolvedDeadline.setDate(resolvedDeadline.getDate() + 1);
    matchedDateCue = true;
  } else if (/\btoday\b|\btonight\b/i.test(text)) {
    matchedDateCue = true;
  }
  const timeMatch = text.match(/\b(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b/i);
  if (timeMatch) {
    let hour = parseInt(timeMatch[1], 10);
    const minute = timeMatch[2] ? parseInt(timeMatch[2], 10) : 0;
    const ampm = timeMatch[3].toLowerCase();
    if (ampm === 'pm' && hour < 12) hour += 12;
    if (ampm === 'am' && hour === 12) hour = 0;
    resolvedDeadline.setHours(hour, minute, 0, 0);
    if (!matchedDateCue && resolvedDeadline.getTime() <= referenceDate.getTime()) {
      resolvedDeadline.setDate(resolvedDeadline.getDate() + 1);
    }
    matchedDateCue = true;
  }
  const finalDeadline = matchedDateCue ? resolvedDeadline : defaultDeadline;

  // Determine category
  let category = 'other';
  if (/placement|drive|hiring|ctc|lpa/i.test(text)) category = 'placement';
  else if (/hackathon/i.test(text)) category = 'hackathon';
  else if (/workshop|webinar|bootcamp/i.test(text)) category = 'workshop';
  else if (/exam|quiz|midterm/i.test(text)) category = 'exam';
  else if (/assignment|project/i.test(text)) category = 'assignment';
  else if (/contest|challenge/i.test(text)) category = 'contest';

  return {
    isEventOrDeadline: isLikelyEvent,
    title: buildFallbackTitle(text),
    organizer: 'Campus / Community Organizer',
    category,
    eventStartIso: null,
    eventEndIso: null,
    registrationDeadlineIso: finalDeadline.toISOString(),
    venue: /online/i.test(text) ? 'Online' : null,
    applyUrl,
    eligibility: null,
    packageInfo,
    tags: [category],
    confidence: isLikelyEvent ? 0.7 : 0.3,
    extractedVia: 'offline_regex'
  };
}
