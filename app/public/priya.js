import { api, byId, post, showTimestamp } from './shared.js';

const requestStatus = byId('request-status');
const card = byId('request-card');
const form = byId('reply-form');
const responder = byId('responder-name');
const lunchTime = byId('lunch-time');
const save = byId('save-reply');
const unconfirmed = byId('unconfirmed-reply');
const saved = byId('saved-reply');
const error = byId('reply-error');
const announcement = byId('reply-announcement');
const timeLabel = new Intl.DateTimeFormat('en-IN', { hour: 'numeric', minute: '2-digit', timeZone: 'UTC' });

let current;
let saving = false;

function render(entry) {
  if (current?.id !== entry?.id) {
    lunchTime.value = '';
    announcement.textContent = entry && !entry.reply ? 'A lunch question was shared.' : '';
  }
  current = entry;
  card.hidden = !entry;
  requestStatus.textContent = entry ? '' : 'No questions have been shared today.';
  if (!entry) return;
  byId('request-question').textContent = entry.question;
  showTimestamp(byId('request-time'), entry.sentAt);
  form.hidden = Boolean(entry.reply);
  saved.hidden = !entry.reply;
  if (entry.reply) {
    saved.textContent = 'Reply saved without confirming lunch.';
    if (entry.reply.lunchTime) {
      const meal = timeLabel.format(new Date(`2000-01-01T${entry.reply.lunchTime}:00Z`));
      saved.textContent = `Reply saved with a lunch time of ${meal}.`;
    }
  }
}

async function refresh() {
  try {
    if (saving) return;
    const before = current;
    const response = await api('request', { signal: AbortSignal.timeout(3000) });
    const { request } = await response.json();
    if (!saving && current === before) render(request);
  } catch {
    requestStatus.textContent = 'Couldn’t check for questions. Retrying…';
  } finally {
    setTimeout(refresh, 1500);
  }
}

form.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (!current || current.reply || saving) return;
  if (!responder.value.trim()) {
    error.textContent = 'Enter the name to show with your reply.';
    responder.focus();
    return;
  }
  saving = true;
  save.disabled = true;
  unconfirmed.disabled = true;
  error.textContent = '';
  lunchTime.removeAttribute('aria-invalid');
  try {
    const outcome = event.submitter?.value || 'confirmed';
    const response = await post('reply', { id: current.id, lunchTime: lunchTime.value, recordedBy: responder.value, outcome });
    const { request } = await response.json();
    render(request);
    saved.focus();
  } catch (failure) {
    error.textContent = failure.message;
    if (failure.status === 422) {
      lunchTime.setAttribute('aria-invalid', 'true');
      lunchTime.focus();
    }
  } finally {
    save.disabled = false;
    unconfirmed.disabled = false;
    saving = false;
  }
});
lunchTime.addEventListener('input', () => {
  lunchTime.removeAttribute('aria-invalid');
  error.textContent = '';
});

void refresh();
