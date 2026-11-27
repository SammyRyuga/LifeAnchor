import { randomUUID } from 'node:crypto';
import { mkdirSync, readFileSync, renameSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';

const zone = 'Asia/Kolkata';
const calendar = new Intl.DateTimeFormat('sv-SE', { timeZone: zone });
const clock = new Intl.DateTimeFormat('en-GB', { timeZone: zone, hour: '2-digit', minute: '2-digit', hourCycle: 'h23' });
export const today = (now = new Date()) => calendar.format(now);
export const question = 'Did I have lunch today?';

export function lunchTimeError(time, now = new Date()) {
  if (typeof time !== 'string' || !/^(?:[01]\d|2[0-3]):[0-5]\d$/.test(time)) {
    return 'Enter a lunch time.';
  }
  if (time > clock.format(now)) return 'Choose a lunch time that has already passed today (IST).';
  return null;
}

export function formatLunchTime(time) {
  const [hour, minutes] = time.split(':').map(Number);
  return `${hour % 12 || 12}${minutes ? ':' + String(minutes).padStart(2, '0') : ''} ${hour < 12 ? 'am' : 'pm'}`;
}

export function openLunchStore(directory) {
  mkdirSync(directory, { recursive: true });
  const file = join(directory, 'lunch.json');
  let days = {};
  try {
    days = JSON.parse(readFileSync(file, 'utf8'));
  } catch (error) {
    if (error.code !== 'ENOENT') throw error;
  }

  return {
    get(day) {
      return days[day] ?? null;
    },
    set(day, request) {
      const next = { ...days, [day]: request };
      // Publish a complete snapshot before replacing the in-memory view.
      const temporary = file + '.tmp';
      writeFileSync(temporary, JSON.stringify(next), { mode: 0o600 });
      renameSync(temporary, file);
      days = next;
      return request;
    },
  };
}

export function answerLunch(text, store, now = new Date()) {
  const words = text.toLowerCase().replace(/[^a-z ]/g, ' ').replace(/\s+/g, ' ').trim();
  if (!words) {
    return { kind: 'unheard', message: 'I didn’t hear you. Please try again.' };
  }
  const asksAboutLunch = /^(?:(?:did i (?:already )?(?:have|eat)|have i (?:already )?(?:had|eaten)) (?:my )?lunch|what time (?:was lunch|did i (?:have|eat) lunch))(?: today)?$/.test(words);
  if (!asksAboutLunch) {
    return { kind: 'unsupported', message: 'I heard you. I can check whether you had lunch today and what time it was.' };
  }

  const day = today(now);
  const entry = store.get(day);
  if (entry?.reply) {
    const { lunchTime, recordedBy, recordedAt } = entry.reply;
    const source = { recordedBy, recordedAt };
    if (entry.reply.outcome === 'unconfirmed' || lunchTimeError(lunchTime, new Date(recordedAt))) {
      return { kind: 'unconfirmed', message: `${recordedBy}’s reply does not confirm that you had lunch.`, day, source };
    }
    const message = `${recordedBy} recorded that you had lunch at ${formatLunchTime(lunchTime)}.`;
    return { kind: 'recorded', message, day, source };
  }

  const message = 'I don’t have a lunch record for today.';
  if (entry) return { kind: 'pending', message: `${message} Your question is waiting for a reply.` };
  return { kind: 'unknown', message: `${message} Would you like to share the question?`, day };
}

export function requestLunchReview(store, day) {
  const entry = store.get(day);
  return entry ?? store.set(day, {
    id: randomUUID(),
    question,
    sentAt: new Date().toISOString(),
    reply: null,
  });
}
