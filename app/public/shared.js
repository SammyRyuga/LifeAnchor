export const byId = (id) => document.getElementById(id);

const timestamp = new Intl.DateTimeFormat('en-IN', {
  dateStyle: 'medium',
  timeStyle: 'short',
  timeZone: 'Asia/Kolkata',
});

export function showTimestamp(element, iso) {
  element.dateTime = iso;
  element.textContent = `${timestamp.format(new Date(iso))} IST`;
}

export async function api(path, options = {}) {
  const response = await fetch(`/api/${path}`, { cache: 'no-store', ...options });
  if (!response.ok) {
    const body = await response.json().catch(() => ({}));
    const error = new Error(body.error || 'Could not reach Life Anchor. Try again.');
    error.status = response.status;
    throw error;
  }
  return response;
}

export function post(path, body, options = {}) {
  return api(path, {
    ...options,
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
}
