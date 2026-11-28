import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import dotenv from 'dotenv';
import rateLimit from 'express-rate-limit';

import { extractRouter } from './routes/extract.js';
import { discoverRouter } from './routes/discover.js';
import { feedbackRouter } from './routes/feedback.js';
import { privacyRouter } from './routes/privacy.js';
import { healthRouter } from './routes/health.js';

dotenv.config();

const app = express();
const PORT = process.env.PORT || 3000;

app.use(helmet());
app.use(cors());
app.use(express.json({ limit: '10mb' }));

// Rate limiters
const extractLimiter = rateLimit({
  windowMs: 60 * 1000, // 1 minute
  max: 30, // 30 requests per minute per IP for AI calls
  standardHeaders: true,
  legacyHeaders: false,
  message: {
    success: false,
    error: 'Too many extraction requests. Please wait a moment before trying again.'
  }
});

const generalLimiter = rateLimit({
  windowMs: 60 * 1000,
  max: 100, // 100 requests per minute per IP
  standardHeaders: true,
  legacyHeaders: false
});

app.use(generalLimiter);

// API v1 Routes
app.use('/api/v1/events/extract', extractLimiter, extractRouter);
app.use('/api/v1/events/discover', discoverRouter);
app.use('/api/v1/feedback', feedbackRouter);
app.use('/api/v1/privacy', privacyRouter);
app.use('/api/v1/health', healthRouter);

app.get('/', (req, res) => {
  res.json({
    name: 'EventPulse API',
    version: '1.0.0',
    documentation: '/docs/api-contract.json',
    endpoints: [
      'POST /api/v1/events/extract',
      'GET /api/v1/events/discover',
      'POST /api/v1/feedback',
      'GET /api/v1/privacy',
      'GET /api/v1/health'
    ]
  });
});

// Central error handler
app.use((err, req, res, next) => {
  console.error('Unhandled server error:', err);
  res.status(500).json({
    success: false,
    error: 'Internal server error'
  });
});

if (process.env.NODE_ENV !== 'test') {
  app.listen(PORT, '0.0.0.0', () => {
    console.log(`EventPulse backend running on http://0.0.0.0:${PORT}`);
  });
}

export default app;
