import { Router } from 'express';
import { z } from 'zod';
import { extractEventDetails } from '../services/aiExtractor.js';

export const extractRouter = Router();

function isValidIanaTimezone(tz) {
  try {
    Intl.DateTimeFormat(undefined, { timeZone: tz });
    return true;
  } catch {
    return false;
  }
}

const extractSchema = z.object({
  rawText: z.string().max(32_000, 'rawText exceeds 32KB limit').optional().default(''),
  imageBase64: z.string().max(8_000_000, 'imageBase64 exceeds limit').optional(),
  imageMimeType: z.enum(['image/jpeg', 'image/png', 'image/webp', 'image/heic']).default('image/jpeg'),
  sourceType: z.enum(['notification', 'poster', 'paste']).default('paste'),
  currentIsoTime: z.string().datetime({ offset: true }).optional(),
  timezone: z.string().min(1).max(64).refine(isValidIanaTimezone, {
    message: 'Invalid IANA timezone'
  }).default('Asia/Kolkata')
}).refine(
  (data) => data.rawText.trim().length > 0 || (data.imageBase64 && data.imageBase64.trim().length > 0),
  { message: 'Either rawText or imageBase64 must be provided' }
);

extractRouter.post('/', async (req, res) => {
  const parseResult = extractSchema.safeParse(req.body);
  if (!parseResult.success) {
    return res.status(400).json({
      success: false,
      error: 'Invalid request payload',
      details: parseResult.error.flatten()
    });
  }

  const { rawText, imageBase64, imageMimeType, sourceType, currentIsoTime, timezone } = parseResult.data;

  try {
    const data = await extractEventDetails({
      rawText,
      imageBase64,
      imageMimeType,
      sourceType,
      currentIsoTime,
      timezone
    });

    return res.json({
      success: true,
      data
    });
  } catch (err) {
    console.error('Error extracting event details:', err);
    return res.status(500).json({
      success: false,
      error: 'Failed to extract event data'
    });
  }
});
