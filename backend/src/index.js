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

// Trust first reverse-proxy hop (Render / Nginx) so express-rate-limit uses real client IPs
app.set('trust proxy', 1);

app.use(helmet());

const allowedOrigins = (process.env.ALLOWED_ORIGINS || '')
  .split(',')
  .map((o) => o.trim())
  .filter(Boolean);

app.use(cors({
  origin(origin, callback) {
    // Allow native mobile clients (no browser Origin header) and explicitly allowed origins
    if (!origin || allowedOrigins.includes(origin) || process.env.NODE_ENV !== 'production') {
      return callback(null, true);
    }
    return callback(new Error('Not allowed by CORS'));
  }
}));

// Scope 10mb JSON cap strictly to /api/v1/events/extract (multimodal image payloads);
// keep other JSON endpoints capped at 100kb.
const extractJsonParser = express.json({ limit: '10mb' });
const defaultJsonParser = express.json({ limit: '100kb' });

// Optional shared/attestation token gate when APP_API_TOKEN is configured in production
function verifyAppToken(req, res, next) {
  const expected = process.env.APP_API_TOKEN;
  if (!expected) return next();
  const provided = req.get('x-app-token');
  if (provided && provided === expected) return next();
  return res.status(401).json({
    success: false,
    error: 'Unauthorized client request'
  });
}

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
app.use('/api/v1/events/extract', extractLimiter, verifyAppToken, extractJsonParser, extractRouter);
app.use('/api/v1/events/discover', discoverRouter);
app.use('/api/v1/feedback', defaultJsonParser, feedbackRouter);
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
