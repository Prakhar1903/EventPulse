import { Router } from 'express';
import { z } from 'zod';
import { randomUUID } from 'crypto';

export const feedbackRouter = Router();

const feedbackSchema = z.object({
  eventId: z.string().max(128).nullable().optional(),
  rawContentSnippet: z.string().min(1).max(2000),
  reportedIssue: z.enum([
    'wrong_deadline',
    'wrong_company',
    'missed_link',
    'wrong_event_type',
    'not_an_event',
    'other'
  ]),
  extractedData: z.record(z.any()),
  userCorrections: z.record(z.any()).nullable().optional(),
  comments: z.string().max(1000).nullable().optional()
});

feedbackRouter.post('/', (req, res) => {
  const result = feedbackSchema.safeParse(req.body);
  if (!result.success) {
    return res.status(400).json({
      success: false,
      error: 'Invalid feedback data',
      details: result.error.flatten()
    });
  }

  const feedbackId = randomUUID();
  console.log(`[Feedback Logged #${feedbackId}]`, JSON.stringify(result.data, null, 2));

  res.json({
    success: true,
    message: 'Feedback received. Thank you for helping improve EventPulse AI extraction accuracy!',
    feedbackId
  });
});
