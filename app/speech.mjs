import { spawn } from 'node:child_process';

const speechUrl = process.env.SPEECH_URL || 'http://speech:8080';
const warmupDeadline = performance.now() + 10_000;
let hasBeenReady = false;

function run(program, args, input) {
  return new Promise((resolve, reject) => {
    const child = spawn(program, args, { timeout: 10_000, stdio: ['pipe', 'pipe', 'ignore'] });
    const chunks = [];
    child.stdout.on('data', (chunk) => chunks.push(chunk));
    child.stdin.on('error', reject);
    child.on('error', reject);
    child.on('close', (code) => {
      if (code === 0) resolve(Buffer.concat(chunks));
      else reject(new Error(`${program} exited with code ${code}`));
    });
    child.stdin.end(input);
  });
}

export async function speechStatus() {
  const warmingUp = !hasBeenReady && performance.now() < warmupDeadline;
  try {
    const response = await fetch(speechUrl + '/health', { signal: AbortSignal.timeout(1_500) });
    if (response.ok && (await response.json()).status === 'ok') {
      hasBeenReady = true;
      return 'ready';
    }
  } catch {
    // The engine can be unreachable while the model loads or the service restarts.
  }
  return warmingUp ? 'loading' : 'unavailable';
}

function wav(pcm) {
  const header = Buffer.alloc(44);
  header.write('RIFF', 0);
  header.writeUInt32LE(pcm.length + 36, 4);
  header.write('WAVEfmt ', 8);
  header.writeUInt32LE(16, 16);
  header.writeUInt16LE(1, 20);
  header.writeUInt16LE(1, 22);
  header.writeUInt32LE(16000, 24);
  header.writeUInt32LE(32000, 28);
  header.writeUInt16LE(2, 32);
  header.writeUInt16LE(16, 34);
  header.write('data', 36);
  header.writeUInt32LE(pcm.length, 40);
  return Buffer.concat([header, pcm]);
}

export async function transcribe(audio) {
  const pcm = await run('ffmpeg', [
    '-hide_banner', '-loglevel', 'error', '-i', 'pipe:0', '-vn', '-t', '13',
    '-ac', '1', '-ar', '16000', '-f', 's16le', 'pipe:1',
  ], audio);
  if (pcm.length < 6_400) return '';

  // Quiet clips can yield invented words in a speech model. Skip silent input.
  let peak = 0;
  for (let i = 0; i < pcm.length; i += 2) {
    peak = Math.max(peak, Math.abs(pcm.readInt16LE(i)));
  }
  if (peak < 160) return '';

  const form = new FormData();
  form.set('file', new Blob([wav(pcm)], { type: 'audio/wav' }), 'question.wav');
  form.set('temperature_inc', '0');
  const response = await fetch(speechUrl + '/inference', {
    method: 'POST',
    body: form,
    signal: AbortSignal.timeout(30_000),
  });
  if (!response.ok) throw new Error(`Whisper returned ${response.status}`);
  const { text } = await response.json();
  if (typeof text !== 'string') throw new Error('Whisper returned no transcript field.');
  return text.replace(/\[[^\]]*\]|\([^)]*\)/g, '').trim();
}

export async function speak(message) {
  const audio = await run('espeak-ng', ['--stdout', '--stdin', '-v', 'en-us', '-s', '150'], message);
  // eSpeak streams an open-ended WAV. Supply the actual lengths for browser playback.
  audio.writeUInt32LE(audio.length - 8, 4);
  audio.writeUInt32LE(audio.length - 44, 40);
  return audio;
}
