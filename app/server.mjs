import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { answerLunch, lunchTimeError, openLunchStore, question, requestLunchReview, today } from './lunch.mjs';
import { speak, speechStatus, transcribe } from './speech.mjs';

const store = openLunchStore(process.env.DATA_DIR || '/data');
const staticFiles = new Map([
  ['/', ['../site/index.html', 'text/html; charset=utf-8']],
  ['/plans.html', ['../site/plans.html', 'text/html; charset=utf-8']],
  ['/product.css', ['../site/product.css', 'text/css; charset=utf-8']],
  ['/appearance.css', ['../site/appearance.css', 'text/css; charset=utf-8']],
  ['/appearance.js', ['../site/appearance.js', 'text/javascript; charset=utf-8']],
  ['/demo-links.js', ['../site/demo-links.js', 'text/javascript; charset=utf-8']],
  ['/favicon.svg', ['../site/favicon.svg', 'image/svg+xml']],
  ...['home', 'guide', 'account', 'rc4-home', 'rc4-guide', 'rc4-region', 'rc4-welcome', 'rc4-quick-memory',
    'rc4-voice-memory-draft', 'rc4-update-location', 'rc4-detailed-memory', 'rc4-agenda', 'rc4-natural-query',
    'rc4-answer-language', 'rc4-tutorial', 'rc4-optional-name', 'rc4-remember', 'rc4-phone-quick-memory',
    'rc4-phone-routine', 'rc4-phone-appointment', 'rc4-dark-home', 'rc4-dark-routine',
    'ui-qa-3-home', 'ui-qa-3-settings-dark', 'ui-qa-3-remember', 'ui-qa-3-guide', 'ui-qa-3-tutorial',
    'qa-1-home', 'qa-1-transcript-dark', 'qa-1-remember', 'qa-1-routine-editor', 'qa-1-family-invitation'].map((name) => [
    `/screenshots/${name}.webp`, [`../site/screenshots/${name}.webp`, 'image/webp'],
  ]),
  ['/demo', ['public/index.html', 'text/html; charset=utf-8']],
  ['/reply', ['public/priya.html', 'text/html; charset=utf-8']],
  ['/priya', ['public/priya.html', 'text/html; charset=utf-8']],
  ['/asha.js', ['public/asha.js', 'text/javascript; charset=utf-8']],
  ['/priya.js', ['public/priya.js', 'text/javascript; charset=utf-8']],
  ['/shared.js', ['public/shared.js', 'text/javascript; charset=utf-8']],
  ['/styles.css', ['public/styles.css', 'text/css; charset=utf-8']],
]);

function send(response, status, body, type = 'application/json; charset=utf-8') {
  response.writeHead(status, {
    'Content-Type': type,
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff',
    'Permissions-Policy': 'microphone=(self)',
    'Content-Security-Policy': "default-src 'self'; media-src 'self' blob:; object-src 'none'; frame-ancestors 'none'",
  });
  response.end(Buffer.isBuffer(body) ? body : JSON.stringify(body));
}

class RequestError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

async function readBody(request, maxBytes) {
  if (Number(request.headers['content-length']) > maxBytes) {
    throw new RequestError(413, 'That input is too long.');
  }
  const chunks = [];
  let length = 0;
  for await (const chunk of request) {
    length += chunk.length;
    if (length > maxBytes) throw new RequestError(413, 'That input is too long.');
    chunks.push(chunk);
  }
  return Buffer.concat(chunks);
}

async function readJson(request) {
  if (request.headers['content-type']?.split(';')[0] !== 'application/json') {
    throw new RequestError(415, 'Expected a JSON request.');
  }
  const body = await readBody(request, 4096);
  try {
    const parsed = JSON.parse(body);
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) return parsed;
  } catch {
    // Report malformed input the same way as a non-object body.
  }
  throw new RequestError(400, 'That request could not be read.');
}

function requireText(text, max) {
  if (typeof text !== 'string' || !text.trim() || text.length > max) {
    throw new RequestError(400, 'Enter a short question or answer.');
  }
  return text.trim();
}

async function route(request, response) {
  const { method, url } = request;
  const file = staticFiles.get(url);
  if (method === 'GET' && file) {
    const [path, type] = file;
    const body = await readFile(new URL(path, import.meta.url));
    return send(response, 200, body, type);
  }
  if (method === 'GET' && url === '/api/speech-status') {
    const state = await speechStatus();
    return send(response, 200, { state, ready: state === 'ready' });
  }
  if (method === 'GET' && url === '/api/request') {
    return send(response, 200, { request: store.get(today()) });
  }
  if (method === 'GET' && url === '/api/lunch') {
    const result = answerLunch(question, store);
    return send(response, 200, { result: result.source ? result : null });
  }
  if (method === 'POST' && url === '/api/voice') {
    if (!request.headers['content-type']?.startsWith('audio/')) {
      throw new RequestError(415, 'Expected a microphone recording.');
    }
    if (await speechStatus() !== 'ready') {
      throw new RequestError(503, 'Local voice is unavailable. You can type your question.');
    }
    const audio = await readBody(request, 2_000_000);
    let transcript;
    try {
      transcript = audio.length ? await transcribe(audio) : '';
    } catch (error) {
      console.error('Local transcription failed:', error.message);
      throw new RequestError(502, 'The recording could not be transcribed. Try again or type your question.');
    }
    return send(response, 200, { transcript, ...answerLunch(transcript, store) });
  }
  if (method === 'POST' && url === '/api/question') {
    const { text } = await readJson(request);
    return send(response, 200, answerLunch(requireText(text, 240), store));
  }
  if (method === 'POST' && url === '/api/request') {
    const { consent, day } = await readJson(request);
    if (consent !== true) throw new RequestError(400, 'You must agree before sharing the question.');
    if (day !== today()) throw new RequestError(409, 'The day changed. Ask your question again.');
    return send(response, 200, { request: requestLunchReview(store, day) });
  }
  if (method === 'POST' && url === '/api/reply') {
    const { id, lunchTime, recordedBy, outcome = 'confirmed' } = await readJson(request);
    const now = new Date();
    const day = today(now);
    const entry = store.get(day);
    if (!entry || entry.id !== id) throw new RequestError(404, 'That request is no longer open.');
    if (entry.reply) throw new RequestError(409, 'A reply is already saved.');
    if (outcome !== 'confirmed' && outcome !== 'unconfirmed') {
      throw new RequestError(400, 'Choose whether you can confirm lunch.');
    }
    if (typeof recordedBy !== 'string' || !recordedBy.trim() || recordedBy.trim().length > 40) {
      throw new RequestError(422, 'Enter the name to show with your reply.');
    }
    const reply = { outcome, recordedBy: recordedBy.trim(), recordedAt: now.toISOString() };
    if (outcome === 'confirmed') {
      const error = lunchTimeError(lunchTime, now);
      if (error) throw new RequestError(422, error);
      reply.lunchTime = lunchTime;
    }
    return send(response, 200, { request: store.set(day, { ...entry, reply }) });
  }
  if (method === 'POST' && url === '/api/playback') {
    const { message } = await readJson(request);
    return send(response, 200, await speak(requireText(message, 300)), 'audio/wav');
  }
  return send(response, 404, { error: 'Page not found.' });
}

createServer((request, response) => {
  route(request, response).catch((error) => {
    if (!error.status) console.error(error);
    send(response, error.status || 500, { error: error.status ? error.message : 'Life Anchor could not finish that action. Try again.' });
  });
}).listen(3000, '0.0.0.0', () => console.log('Life Anchor is listening on port 3000.'));
