import { GoogleGenerativeAI } from '@google/generative-ai';
import { z } from 'zod';

const VALID_CATEGORIES = [
  'placement',
  'hackathon',
  'workshop',
  'exam',
  'assignment',
  'contest',
  'career_fair',
  'other'
];

const geminiOutputSchema = z.object({
  isEventOrDeadline: z.boolean().catch(true),
  title: z.string().nullable().optional(),
  organizer: z.string().nullable().optional(),
  category: z.string().nullable().optional(),
  eventStartIso: z.string().nullable().optional(),
  eventEndIso: z.string().nullable().optional(),
  registrationDeadlineIso: z.string().nullable().optional(),
  venue: z.string().nullable().optional(),
  applyUrl: z.string().nullable().optional(),
  eligibility: z.string().nullable().optional(),
  packageInfo: z.string().nullable().optional(),
  tags: z.array(z.string()).nullable().optional(),
  confidence: z.number().nullable().optional()
});

function sanitizeIsoString(value) {
  if (!value || typeof value !== 'string') return null;
  const parsed = new Date(value.trim());
  return Number.isNaN(parsed.getTime()) ? null : parsed.toISOString();
}

function stripTrailingUrlPunctuation(url) {
  if (!url || typeof url !== 'string') return null;
  const cleaned = url.trim().replace(/[.,;!?)\]]+$/, '');
  return cleaned || null;
}

function normalizeGeminiPayload(rawParsed, referenceDate) {
  const checked = geminiOutputSchema.parse(rawParsed);
  const fallbackDeadline = new Date(referenceDate.getTime() + 24 * 60 * 60 * 1000).toISOString();
  const normalizedCategory = checked.category?.toLowerCase().trim();
  const category = VALID_CATEGORIES.includes(normalizedCategory) ? normalizedCategory : 'other';
  const rawConfidence = typeof checked.confidence === 'number' ? checked.confidence : 0.8;

  return {
    isEventOrDeadline: checked.isEventOrDeadline,
    title: checked.title?.trim() || 'New Event Notification',
    organizer: checked.organizer?.trim() || 'Campus / Community Organizer',
    category,
    eventStartIso: sanitizeIsoString(checked.eventStartIso),
    eventEndIso: sanitizeIsoString(checked.eventEndIso),
    registrationDeadlineIso: sanitizeIsoString(checked.registrationDeadlineIso) ?? fallbackDeadline,
    venue: checked.venue?.trim() || null,
    applyUrl: stripTrailingUrlPunctuation(checked.applyUrl),
    eligibility: checked.eligibility?.trim() || null,
    packageInfo: checked.packageInfo?.trim() || null,
    tags: Array.isArray(checked.tags) ? checked.tags.filter((t) => typeof t === 'string' && t.trim()) : [],
    confidence: Math.max(0, Math.min(1, rawConfidence)),
    extractedVia: 'gemini'
  };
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
  const parsedRef = currentIsoTime ? new Date(currentIsoTime) : new Date();
  const referenceDate = Number.isNaN(parsedRef.getTime()) ? new Date() : parsedRef;

  const systemInstruction = `You are EventPulse AI, an intelligent event deadline parser and noise filter for college and university students.
Current Client Timestamp: ${referenceDate.toISOString()}
Client Timezone: ${timezone}
Source Type: ${sourceType}

TASKS:
1. NOISE DETECTION: Determine if the text actually describes an event, contest, hackathon, workshop, placement drive, exam, assignment, or deadline. If it is random chatter, OTP, social spam, banking alert, or non-actionable text, set "isEventOrDeadline": false and provide minimal defaults.
2. DATES & TIMES: Resolve all relative date references (e.g. "today", "tonight at 11:59 PM", "tomorrow 5 PM", "this Friday", "closes in 3 hours") relative to ${referenceDate.toISOString()} in timezone ${timezone}. Output ISO 8601 strings.
3. SEPARATION: Carefully distinguish "registrationDeadlineIso" (last date/time to apply/submit) from "eventStartIso" (when the actual hackathon/exam/interview begins) and "eventEndIso".
4. CATEGORIZATION: Choose category strictly from ["placement", "hackathon", "workshop", "exam", "assignment", "contest", "career_fair", "other"].
5. EXTRACT DETAILS: Extract clean title, organizer name, venue/platform (e.g. "Online / HackerEarth", "Auditorium 2"), normalized applyUrl, eligibility criteria, package/stipend info, and relevant tech tags (e.g. ["Python", "AI/ML", "Web3"]).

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

    let response;
    if (imageBase64 && imageBase64.trim().length > 0) {
      const cleanBase64 = imageBase64.replace(/^data:image\/\w+;base64,/, '').trim();
      const promptText = rawText && rawText.trim().length > 0
        ? `Analyze this event poster/screenshot and extract all structured event details. Supplemental on-device OCR/QR context:\n${rawText}`
        : 'Analyze this event poster/screenshot and extract all structured event details.';
      response = await model.generateContent([
        { inlineData: { data: cleanBase64, mimeType: imageMimeType || 'image/jpeg' } },
        { text: promptText }
      ]);
    } else {
      response = await model.generateContent(rawText);
    }

    const rawResponseText = response.response.text().trim()
      .replace(/^```(?:json)?\s*/i, '')
      .replace(/\s*```$/, '');
    const parsed = JSON.parse(rawResponseText);
    return normalizeGeminiPayload(parsed, referenceDate);
  } catch (error) {
    console.error('Gemini extraction error, using offline regex fallback:', error);
    return fallbackRegexExtraction(rawText, referenceDate);
  }
}

/**
 * Offline regex parser fallback when API key is missing or network fails.
 */
function fallbackRegexExtraction(rawText = '', referenceDate = new Date()) {
  const text = rawText || '';

  // Check if text looks like an event or notice
  const isLikelyEvent = /(?:deadline|apply|register|submission|hackathon|workshop|placement|drive|internship|contest|exam|quiz)/i.test(text);

  // Extract URL
  const urlMatch = text.match(/https?:\/\/[^\s<>"{}|\\^`]+/i);
  const applyUrl = urlMatch ? stripTrailingUrlPunctuation(urlMatch[0]) : null;

  // Extract Package / Stipend
  const pkgMatch = text.match(/(\d+(?:\.\d+)?\s*(?:LPA|lpa|CTC|ctc|k\/month|per month|Stipend))/i);
  const packageInfo = pkgMatch ? pkgMatch[0] : null;

  // Default deadline 24h from reference time
  const defaultDeadline = new Date(referenceDate.getTime() + 24 * 60 * 60 * 1000);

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
    title: text.slice(0, 50).trim() || 'New Event Notification',
    organizer: 'Campus / Community Organizer',
    category,
    eventStartIso: null,
    eventEndIso: null,
    registrationDeadlineIso: defaultDeadline.toISOString(),
    venue: /online/i.test(text) ? 'Online' : null,
    applyUrl,
    eligibility: null,
    packageInfo,
    tags: [category],
    confidence: isLikelyEvent ? 0.7 : 0.3,
    extractedVia: 'offline_regex'
  };
}
