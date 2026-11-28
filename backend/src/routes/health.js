import { Router } from 'express';

export const healthRouter = Router();

const startTime = Date.now();

healthRouter.get('/', (req, res) => {
  res.json({
    status: 'ok',
    timestamp: new Date().toISOString(),
    version: '1.0.0',
    uptimeSeconds: Math.floor((Date.now() - startTime) / 1000)
  });
});
