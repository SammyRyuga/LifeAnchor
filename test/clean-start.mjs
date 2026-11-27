import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { setTimeout as delay } from 'node:timers/promises';
import { chromium } from 'playwright-core';

const project = process.env.LIFEANCHOR_TEST_PROJECT || 'lifeanchor-check';
const projectDirectory = join(import.meta.dirname, '..');
const origin = process.env.LIFEANCHOR_TEST_ORIGIN || 'http://localhost:3000';
const demo = origin + '/demo';
const composeFiles = process.env.LIFEANCHOR_TEST_OVERRIDE
  ? ['-f', 'docker-compose.yml', '-f', process.env.LIFEANCHOR_TEST_OVERRIDE] : [];
const evidenceDirectory = process.env.LIFEANCHOR_TEST_EVIDENCE;
const scratch = mkdtempSync(join(tmpdir(), 'lifeanchor-'));
const question = 'Did I have lunch today?';
const cleanState = 'No questions have been shared today.';

function compose(...args) {
  return execFileSync('docker', ['compose', ...composeFiles, '-p', project, ...args], {
    cwd: projectDirectory, timeout: 30_000,
  });
}

async function get(path) {
  const response = await fetch(origin + path, { signal: AbortSignal.timeout(3000) });
  assert.ok(response.ok, path);
  return response.json();
}

async function until(check, label, timeout = 20_000) {
  const deadline = Date.now() + timeout;
  while (Date.now() < deadline) {
    if (await check()) return;
    await delay(150);
  }
  throw new Error(`Timed out waiting for ${label}.`);
}

async function text(page, selector, expected) {
  const element = page.locator(selector);
  await until(async () => {
    if (!await element.isVisible()) return false;
    const actual = await element.innerText();
    return typeof expected === 'string' ? actual === expected : expected.test(actual);
  }, selector);
  return element.innerText();
}

async function tabTo(page, selector) {
  const target = page.locator(selector);
  for (let i = 0; i < 18; i++) {
    if (await target.evaluate((element) => element === document.activeElement)) {
      assert.ok(await target.evaluate((element) => element.matches(':focus-visible')));
      return;
    }
    await page.keyboard.press('Tab');
  }
  throw new Error(`Could not reach ${selector} with Tab.`);
}

async function activate(page, selector) {
  await tabTo(page, selector);
  await page.keyboard.press('Enter');
}

async function expectFocus(page, selector) {
  await until(() => page.locator(selector).evaluate((element) => element === document.activeElement), `focus on ${selector}`);
}

async function checkReflow(page) {
  await page.setViewportSize({ width: 320, height: 750 });
  assert.ok(await fits(page), 'Page should fit a 320 CSS pixel viewport.');
  await page.setViewportSize({ width: 1100, height: 800 });
}

async function capture(page, name) {
  if (!evidenceDirectory) return;
  const sizes = [{ label: 'desktop', width: 1100 }, { label: '390px', width: 390 }];
  for (const { label, width } of sizes) {
    await page.setViewportSize({ width, height: 820 });
    assert.ok(await fits(page), `${name} should fit ${label}.`);
    await page.screenshot({ path: join(evidenceDirectory, `after-${name}-${label}.png`), fullPage: true });
  }
  await page.setViewportSize({ width: 1100, height: 800 });
}

function fits(page) {
  return page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth);
}

async function checkNativeZoom() {
  const profile = await chromium.launchPersistentContext(join(scratch, 'zoom-profile'), {
    channel: 'chrome', viewport: null, args: ['--window-size=660,800'],
  });
  try {
    const settings = profile.pages()[0];
    await settings.goto('chrome://settings/appearance');
    const asha = await profile.newPage();
    const priya = await profile.newPage();
    await asha.goto(demo);
    await priya.goto(origin + '/priya');
    await text(asha, '#source-name', /^Reported by Priya$/);
    await text(priya, '#saved-reply', /Reply saved/);
    const scale = await asha.evaluate(() => devicePixelRatio);
    await settings.locator('select#zoomLevel').selectOption({ label: '200%' });
    for (const page of [asha, priya]) {
      await page.waitForFunction((initial) => devicePixelRatio === initial * 2, scale);
      assert.ok(await fits(page), 'Page should reflow at Chrome’s native 200% zoom.');
    }
  } finally {
    await profile.close();
  }
}

function audioFixture(filename, words) {
  const spoken = join(scratch, filename + '.aiff');
  execFileSync('say', ['-v', 'Samantha', '-r', '155', '-o', spoken, words]);
  const audio = execFileSync('docker', [
    'compose', ...composeFiles, '-p', project, 'exec', '-T', 'web', 'ffmpeg', '-hide_banner', '-loglevel', 'error',
    '-i', 'pipe:0', '-af', 'adelay=400,apad', '-t', '8', '-ar', '48000', '-ac', '1', '-f', 'wav', 'pipe:1',
  ], { input: readFileSync(spoken), cwd: projectDirectory, maxBuffer: 2_000_000 });
  audio.writeUInt32LE(audio.length - 8, 4);
  // ffmpeg includes a metadata chunk before data.
  const dataOffset = audio.indexOf('data', 36);
  assert.ok(dataOffset >= 36);
  audio.writeUInt32LE(audio.length - dataOffset - 8, dataOffset + 4);
  const path = join(scratch, filename);
  writeFileSync(path, audio);
  return path;
}

async function ask(page, expectedMessage) {
  await until(() => page.getByRole('button', { name: 'Ask aloud' }).isEnabled(), 'voice readiness');
  const playback = page.waitForResponse((response) => response.url() === origin + '/api/playback').catch(() => null);
  const transcribed = page.waitForResponse((response) => response.url() === origin + '/api/voice').catch(() => null);
  await activate(page, '#mic');
  await page.getByRole('button', { name: 'Finish speaking' }).waitFor();
  await text(page, '#mic-status', /^Listening/);
  assert.equal(await page.locator('#mic-meter').isVisible(), true);
  await expectFocus(page, '#mic');
  await delay(3500);
  const finishedAt = performance.now();
  await page.keyboard.press('Enter');
  await text(page, '#mic-status', /^Transcribing/);
  assert.equal(await page.locator('#mic-meter').isVisible(), false);

  const voice = await transcribed;
  assert.ok(voice, await page.locator('#mic-status').innerText());
  assert.equal(voice.status(), 200, await voice.text());
  const result = await voice.json();
  console.log(`VOICE  Finish to response ${Math.round(performance.now() - finishedAt)} ms · ${result.transcript}`);
  assert.equal(result.transcript.toLowerCase().replace(/[^a-z ]/g, ''), 'did i have lunch today');
  assert.equal(result.message, expectedMessage);
  await text(page, '#answer', expectedMessage);
  assert.equal(await page.locator('#answer-announcement').textContent(), expectedMessage);

  const spoken = await playback;
  assert.ok(spoken, await page.locator('#audio-status').innerText());
  assert.equal(spoken.status(), 200);
  assert.equal(spoken.request().postDataJSON().message, expectedMessage);
  const wave = await spoken.body();
  assert.equal(wave.toString('ascii', 0, 4), 'RIFF');
  assert.equal(wave.readUInt32LE(40), wave.length - 44);
  assert.ok(wave.subarray(44).some((byte) => byte !== 0));
  await text(page, '#audio-status', /^Playback finished\.$/);
  return result;
}

let browser;
let speechStopped = false;
try {
  assert.equal((await get('/api/request')).request, null, 'Use an empty lifeanchor-check volume.');
  compose('stop', 'speech');
  speechStopped = true;

  const fixture = audioFixture('lunch.wav', question);
  browser = await chromium.launch({
    channel: 'chrome',
    args: ['--use-fake-device-for-media-stream', `--use-file-for-fake-audio-capture=${fixture}`],
  });
  const context = await browser.newContext({ locale: 'en-US' });
  await context.grantPermissions(['microphone'], { origin });
  const asha = await context.newPage();
  await asha.goto(demo);
  await text(asha, '#page-title', /Check today’s lunch/);
  await text(asha, '#voice-status', /Local voice is unavailable/);
  assert.ok(await asha.getByRole('button', { name: 'Ask aloud' }).isDisabled());
  assert.equal((await get('/api/speech-status')).ready, false);
  await asha.keyboard.press('Tab');
  await expectFocus(asha, '.skip-link');
  await asha.keyboard.press('Enter');
  await expectFocus(asha, '#main');
  console.log('PASS  Asha’s screen loads while speech is unavailable.');

  const [priya] = await Promise.all([
    context.waitForEvent('page'),
    activate(asha, '.view-link'),
  ]);
  await text(priya, '#request-status', /^No questions have been shared/);
  const restartAt = performance.now();
  compose('start', 'speech');
  speechStopped = false;
  await until(() => asha.getByRole('button', { name: 'Ask aloud' }).isEnabled(), 'voice readiness');
  console.log(`VOICE  Service start to enabled button ${Math.round(performance.now() - restartAt)} ms`);
  await capture(asha, 'asha-ready');
  await capture(priya, 'priya-empty');

  const cdp = await browser.newBrowserCDPSession();
  const before = await cdp.send('Target.getBrowserContexts');
  const deniedContext = await browser.newContext();
  const after = await cdp.send('Target.getBrowserContexts');
  const [deniedId] = after.browserContextIds.filter((id) => !before.browserContextIds.includes(id));
  assert.ok(deniedId);
  await cdp.send('Browser.setPermission', {
    permission: { name: 'microphone' }, setting: 'denied', origin, browserContextId: deniedId,
  });
  const denied = await deniedContext.newPage();
  await denied.goto(demo);
  await until(() => denied.getByRole('button', { name: 'Ask aloud' }).isEnabled(), 'denied tab readiness');
  await activate(denied, '#mic');
  await text(denied, '#mic-status', /Microphone access was denied/);
  assert.ok(await denied.getByRole('textbox', { name: 'Your question' }).isVisible());
  await expectFocus(denied, '#question');
  assert.equal((await get('/api/request')).request, null);
  await deniedContext.close();
  console.log('PASS  Denied microphone shows the type fallback and leaves Priya’s view empty.');

  let cancelledUpload = false;
  const watchUpload = (request) => { if (request.url() === origin + '/api/voice') cancelledUpload = true; };
  asha.on('request', watchUpload);
  await activate(asha, '#mic');
  await asha.getByRole('button', { name: 'Cancel recording' }).waitFor();
  await asha.keyboard.press('Escape');
  await text(asha, '#mic-status', /^Recording canceled/);
  await expectFocus(asha, '#mic');
  assert.equal(cancelledUpload, false);
  asha.off('request', watchUpload);
  console.log('PASS  Keyboard cancellation discards microphone input and returns focus.');

  const unknownMessage = 'I don’t have a lunch record for today. Would you like to share the question?';
  await ask(asha, unknownMessage);
  await checkReflow(asha);
  await capture(asha, 'asha-consent');
  assert.equal((await get('/api/request')).request, null);
  await activate(asha, '#decline');
  await text(asha, '#answer', /Your question wasn’t shared/);
  await expectFocus(asha, '#mic');
  assert.equal(await text(priya, '#request-status', /No questions have been shared/), cleanState);
  assert.equal((await get('/api/request')).request, null);
  console.log('PASS  Browser microphone capture, local transcription, no-record lookup, playback, and declined sharing.');

  await ask(asha, unknownMessage);
  await activate(asha, '#share');
  await text(asha, '#answer', /Your question is shared/);
  await text(asha, '#answer-title', 'Question shared');
  await expectFocus(asha, '#mic');
  assert.equal(await text(priya, '#request-question', /Did I have lunch today/), question);
  await checkReflow(priya);
  await capture(priya, 'priya-question');
  assert.match(await priya.locator('main').ariaSnapshot(), /What time was lunch\?/);
  await priya.getByLabel('Your name').fill('Priya');
  const now = new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Asia/Kolkata', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).format(new Date());
  // At the last minute of the day every valid time is already eligible.
  if (now < '23:59') {
    await priya.getByLabel('What time was lunch?').fill('23:59');
    await activate(priya, '#save-reply');
    await text(priya, '#reply-error', /already passed today/);
    await expectFocus(priya, '#lunch-time');
    assert.equal((await get('/api/request')).request.reply, null);
    assert.equal(await priya.locator('#lunch-time').getAttribute('aria-invalid'), 'true');
    console.log('PASS  Future lunch time shows an inline error, returns focus, and leaves the request pending.');
  }
  const lunchTime = now >= '13:00' ? '13:00' : '00:00';
  const [hour, minute] = lunchTime.split(':');
  const typedHour = String(Number(hour) % 12 || 12).padStart(2, '0');
  await priya.getByLabel('What time was lunch?').fill('');
  await tabTo(priya, '#lunch-time');
  for (const key of [...typedHour, ...minute, hour === '13' ? 'P' : 'A']) await priya.keyboard.press(key);
  assert.equal(await priya.getByLabel('What time was lunch?').inputValue(), lunchTime);
  await activate(priya, '#save-reply');
  await text(priya, '#saved-reply', /Reply saved/);
  await expectFocus(priya, '#saved-reply');
  await capture(priya, 'priya-saved');

  const recordedMessage = `Priya recorded that you had lunch at ${hour === '13' ? '1 pm' : '12 am'}.`;
  const { source } = await ask(asha, recordedMessage);
  await text(asha, '#source-name', /^Reported by Priya$/);
  await text(asha, '#source-time', /IST$/);
  await asha.emulateMedia({ reducedMotion: 'reduce' });
  assert.equal(await asha.locator('#source').evaluate((element) => getComputedStyle(element).animationName), 'none');
  await asha.emulateMedia({ reducedMotion: 'no-preference' });
  const stored = (await get('/api/request')).request;
  assert.equal(source.recordedAt, stored.reply.recordedAt);
  assert.equal(await asha.locator('#source-time').getAttribute('datetime'), source.recordedAt);
  assert.match(await asha.locator('main').ariaSnapshot(), /button "Ask aloud"/);
  await checkReflow(asha);
  await capture(asha, 'asha-saved');
  console.log('PASS  Priya reviews and saves in a second tab. Asha repeats the same voice question and hears the attributed reply.');
  await checkNativeZoom();
  console.log('PASS  Both views reflow at 320 CSS pixels and at Chrome’s native 200% zoom, with native names and keyboard focus.');

  compose('restart', 'web');
  await until(async () => {
    try {
      return (await get('/api/request')).request?.reply?.recordedAt === source.recordedAt;
    } catch {
      return false;
    }
  }, 'persisted reply after web restart');
  await priya.reload();
  await text(priya, '#saved-reply', /Reply saved/);
  await asha.reload();
  await text(asha, '#answer', recordedMessage);
  assert.equal(await asha.locator('#source-time').getAttribute('datetime'), source.recordedAt);
  assert.deepEqual((await ask(asha, recordedMessage)).source, source);
  assert.equal(await asha.locator('#source-time').getAttribute('datetime'), source.recordedAt);
  console.log('PASS  The same reply and timestamp survive app restart and both tab reloads.');

  await tabTo(asha, '#speak-replies');
  await asha.keyboard.press('Space');
  await asha.reload();
  await text(asha, '#answer', recordedMessage);
  assert.equal(await asha.getByRole('checkbox', { name: 'Speak replies automatically' }).isChecked(), false);
  const replayed = asha.waitForResponse((response) => response.url() === origin + '/api/playback');
  await activate(asha, '#replay');
  assert.equal((await replayed).status(), 200);
  await text(asha, '#audio-status', /^Playback finished\.$/);
  console.log('PASS  The speech preference is keyboard accessible, survives reload, and leaves on-demand playback available.');

  for (const text of ['Did I have lunch before noon?', 'Did I have lunch at school today?', 'I think I had lunch today.']) {
    const response = await fetch(origin + '/api/question', {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ text }),
    });
    const result = await response.json();
    assert.equal(result.kind, 'unsupported', text);
    assert.equal(result.source, undefined);
    assert.equal(result.day, undefined);
  }
  console.log('PASS  Time and place qualifiers and uncertain statements do not reveal the saved reply.');

  async function sendFixture(wave) {
    const response = await fetch(origin + '/api/voice', {
      method: 'POST',
      headers: { 'Content-Type': 'audio/wav', Connection: 'close' },
      body: wave,
    });
    assert.equal(response.status, 200, await response.clone().text());
    return response.json();
  }
  const silent = readFileSync(fixture);
  silent.fill(0, silent.indexOf('data', 36) + 8);
  assert.equal((await sendFixture(silent)).kind, 'unheard');
  for (const [file, phrasing] of [
    ['eat.wav', 'Did I eat lunch today?'],
    ['had.wav', 'Have I had lunch today?'],
    ['already.wav', 'Have I already had my lunch today?'],
    ['time.wav', 'What time was lunch?'],
  ]) {
    const alternate = await sendFixture(readFileSync(audioFixture(file, phrasing)));
    assert.equal(alternate.message, recordedMessage, alternate.transcript);
    console.log(`VOICE  Alternate fixture transcribed · ${alternate.transcript}`);
  }
  console.log('PASS  Local speech lookup distinguishes silence from a question and handles supported alternate phrasings.');
} catch (error) {
  console.error(error);
  process.exitCode = 1;
} finally {
  await browser?.close();
  if (speechStopped) compose('start', 'speech');
  rmSync(scratch, { recursive: true, force: true });
}
