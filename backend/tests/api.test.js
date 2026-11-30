import { test, describe } from 'node:test';
import assert from 'node:assert';
import http from 'node:http';
import app from '../src/index.js';

describe('EventPulse Backend API Tests', () => {
  let server;
  let baseUrl;

  test('Start test server', async () => {
    await new Promise((resolve) => {
      server = http.createServer(app);
      server.listen(0, '127.0.0.1', () => {
        const port = server.address().port;
        baseUrl = `http://127.0.0.1:${port}/api/v1`;
        resolve();
      });
    });
  });

  test('GET /health returns status ok', async () => {
    const res = await fetch(`${baseUrl}/health`);
    assert.strictEqual(res.status, 200);
    const body = await res.json();
    assert.strictEqual(body.status, 'ok');
  });

  test('GET /privacy returns HTML policy', async () => {
    const res = await fetch(`${baseUrl}/privacy`);
    assert.strictEqual(res.status, 200);
    const text = await res.text();
    assert.ok(text.includes('EventPulse Privacy Policy'));
  });

  test('GET /events/discover returns 15 curated opportunities', async () => {
    const res = await fetch(`${baseUrl}/events/discover`);
    assert.strictEqual(res.status, 200);
    const body = await res.json();
    assert.strictEqual(body.success, true);
    assert.ok(Array.isArray(body.events));
    assert.ok(body.events.length >= 10);
  });

  test('GET /events/discover?tags=AI/ML ranks AI/ML events first', async () => {
    const res = await fetch(`${baseUrl}/events/discover?tags=AI/ML`);
    assert.strictEqual(res.status, 200);
    const body = await res.json();
    assert.strictEqual(body.success, true);
    assert.ok(body.events[0].tags.includes('AI/ML'));
  });

  test('POST /events/extract rejects empty rawText with 400', async () => {
    const res = await fetch(`${baseUrl}/events/extract`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ rawText: '' })
    });
    assert.strictEqual(res.status, 400);
  });

  test('POST /events/extract handles valid text with offline fallback', async () => {
    const res = await fetch(`${baseUrl}/events/extract`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        rawText: 'Smart India Hackathon registration deadline tomorrow at 5:00 PM. Apply at https://sih.gov.in',
        sourceType: 'paste',
        currentIsoTime: new Date().toISOString(),
        timezone: 'Asia/Kolkata'
      })
    });
    assert.strictEqual(res.status, 200);
    const body = await res.json();
    assert.strictEqual(body.success, true);
    assert.ok(body.data.title);
    assert.ok(body.data.registrationDeadlineIso);
    assert.ok(body.data.applyUrl);
  });

  test('POST /feedback accepts report and returns feedbackId', async () => {
    const res = await fetch(`${baseUrl}/feedback`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        rawContentSnippet: 'Hackathon deadline test snippet',
        reportedIssue: 'wrong_deadline',
        extractedData: { title: 'Test Hackathon' }
      })
    });
    assert.strictEqual(res.status, 200);
    const body = await res.json();
    assert.strictEqual(body.success, true);
    assert.ok(body.feedbackId);
  });

  test('POST /events/extract accepts null image fields and malformed currentIsoTime', async () => {
    const res = await fetch(`${baseUrl}/events/extract`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        rawText: 'Campus workshop deadline tomorrow at 5:00 PM',
        imageBase64: null,
        imageMimeType: null,
        sourceType: 'paste',
        currentIsoTime: 'not-a-valid-iso-date'
      })
    });
    assert.strictEqual(res.status, 200);
    const body = await res.json();
    assert.strictEqual(body.success, true);
    assert.ok(body.data.registrationDeadlineIso);
  });

  test('GET /events/discover?page=0 clamps to page 1 instead of negative slice', async () => {
    const res = await fetch(`${baseUrl}/events/discover?page=0&limit=5`);
    assert.strictEqual(res.status, 200);
    const body = await res.json();
    assert.strictEqual(body.success, true);
    assert.strictEqual(body.events.length, 5);
    assert.strictEqual(body.events[0].id, 'disc-001');
  });

  test('Stop test server', async () => {
    await new Promise((resolve) => server.close(resolve));
  });
});
