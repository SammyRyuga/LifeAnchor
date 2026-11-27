import assert from 'node:assert/strict';
import test from 'node:test';
import { answerLunch, lunchTimeError, today } from '../app/lunch.mjs';

const beforeMidnight = new Date('2026-11-27T18:29:59Z');
const atMidnight = new Date('2026-11-27T18:30:00Z');
const saved = {
  lunchTime: '13:00',
  recordedBy: 'Priya',
  recordedAt: '2026-11-27T18:28:00Z',
};
const storeFor = (reply) => ({ get: (day) => day === '2026-11-27' ? { reply } : null });

test('checks meal time against the current local minute at the IST day boundary', () => {
  assert.equal(today(beforeMidnight), '2026-11-27');
  assert.equal(today(atMidnight), '2026-11-28');
  assert.equal(lunchTimeError('23:59', beforeMidnight), null);
  assert.equal(lunchTimeError('00:00', atMidnight), null);
  assert.match(lunchTimeError('00:01', atMidnight), /already passed/);
  assert.match(lunchTimeError('23:59', new Date('2026-11-27T18:24:00Z')), /already passed/);
  assert.equal(answerLunch('What time was lunch?', storeFor(saved), atMidnight).kind, 'unknown');
});

test('rejects requested qualifiers and uncertain statements before reading the record', () => {
  const store = { get: () => assert.fail('Unsupported input should not look up a record.') };
  for (const question of [
    'Did I have lunch before noon?',
    'Did I have lunch at school today?',
    'Did I have lunch yesterday?',
    'Did I have lunch today or yesterday?',
    'I think I had lunch today.',
    'I am not sure whether I did I have lunch today.',
  ]) {
    assert.equal(answerLunch(question, store, beforeMidnight).kind, 'unsupported', question);
  }
});

test('answers the supported questions with their source', () => {
  for (const question of [
    'Did I have lunch today?',
    'Did I eat lunch today?',
    'Have I had lunch today?',
    'Have I already had my lunch today?',
    'What time was lunch?',
  ]) {
    const result = answerLunch(question, storeFor(saved), beforeMidnight);
    assert.equal(result.message, 'Priya recorded that you had lunch at 1 pm.', question);
    assert.deepEqual(result.source, { recordedBy: 'Priya', recordedAt: saved.recordedAt });
  }
});

test('a reply without confirmation and a legacy future entry never assert that lunch happened', () => {
  for (const reply of [
    { outcome: 'unconfirmed', recordedBy: 'Priya', recordedAt: saved.recordedAt },
    { ...saved, lunchTime: '23:59' },
  ]) {
    const result = answerLunch('Did I have lunch today?', storeFor(reply), beforeMidnight);
    assert.equal(result.kind, 'unconfirmed');
    assert.match(result.message, /does not confirm/);
  }
});
