import { Router } from 'express';
import { z } from 'zod';
import { extractEventDetails } from '../services/aiExtractor.js';

export const extractRouter = Router();

const extractSchema = z.object({
  rawText: z.string().min(1, 'rawText cannot be empty'),
  sourceType: z.enum(['notification', 'poster', 'paste']).default('paste'),
  currentIsoTime: z.string().optional(),
  timezone: z.string().default('Asia/Kolkata')
});

extractRouter.post('/', async (req, res) => {
  const parseResult = extractSchema.safeParse(req.body);
  if (!parseResult.success) {
    return res.status(400).json({
      success: false,
      error: 'Invalid request payload',
      details: parseResult.error.flatten()
    });
  }

  const { rawText, sourceType, currentIsoTime, timezone } = parseResult.data;

  try {
    const data = await extractEventDetails({
      rawText,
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
