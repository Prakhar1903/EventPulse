import { Router } from 'express';
import { z } from 'zod';
import { extractEventDetails } from '../services/aiExtractor.js';

export const extractRouter = Router();

const extractSchema = z.object({
  rawText: z.string().nullable().optional().transform((v) => v ?? ''),
  imageBase64: z.string().nullable().optional(),
  imageMimeType: z
    .enum(['image/jpeg', 'image/png', 'image/webp'])
    .nullable()
    .optional()
    .transform((v) => v ?? 'image/jpeg'),
  sourceType: z.enum(['notification', 'poster', 'paste']).default('paste'),
  currentIsoTime: z.string().nullable().optional(),
  timezone: z.string().nullable().optional().transform((v) => (v && v.trim()) ? v : 'Asia/Kolkata')
}).refine(
  (data) => data.rawText.trim().length > 0 || (typeof data.imageBase64 === 'string' && data.imageBase64.trim().length > 0),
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
