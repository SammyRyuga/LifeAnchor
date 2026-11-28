import assert from 'node:assert/strict';
import { chromium } from 'playwright-core';

const origin = process.env.LIFEANCHOR_TEST_ORIGIN || 'http://localhost:3000';
assert.match(origin, /^http:\/\/(?:localhost|127\.0\.0\.1):\d+$/, 'Use an isolated local Compose origin.');
const question = 'Did I have lunch today?';

async function readRequest() {
  const response = await fetch(origin + '/api/request', { signal: AbortSignal.timeout(5000) });
  assert.equal(response.status, 200);
  return (await response.json()).request;
}

assert.equal(await readRequest(), null, 'Use a fresh disposable Compose volume.');
const browser = await chromium.launch({ channel: 'chrome' });
try {
  const ask = await browser.newPage();
  const reply = await browser.newPage();
  await ask.goto(origin + '/demo');
  await ask.getByRole('checkbox', { name: 'Speak replies automatically' }).uncheck();
  async function typeQuestion() {
    await ask.getByRole('button', { name: 'Type instead' }).click();
    await ask.getByRole('textbox', { name: 'Your question' }).fill(question);
    await ask.getByRole('button', { name: 'Ask', exact: true }).click();
  }
  await typeQuestion();
  await ask.getByRole('button', { name: 'Share question' }).click();
  await reply.goto(origin + '/reply');
  await reply.getByLabel('Your name').fill('Test caregiver');
  await reply.getByRole('button', { name: 'I can’t confirm' }).click();
  await reply.getByText(/Reply saved/).waitFor();
  await typeQuestion();
  await ask.getByText('Lunch unconfirmed', { exact: true }).waitFor();
  assert.equal(await ask.locator('#answer').innerText(), 'Test caregiver’s reply does not confirm that you had lunch.');
  assert.equal(await ask.locator('#source-name').innerText(), 'Reply from Test caregiver');
  await ask.reload();
  await ask.getByText('Lunch unconfirmed', { exact: true }).waitFor();
  assert.equal(await ask.locator('#source-name').innerText(), 'Reply from Test caregiver');
  console.log('PASS  Unconfirmed lunch remains uncertain and attributed after reload.');
} finally {
  await browser.close();
}
