if (['localhost', '127.0.0.1', '[::1]'].includes(window.location.hostname)) {
  const primary = document.querySelector('[data-demo-primary]');
  primary.href = '/demo';
  primary.textContent = 'Open the browser version';
  for (const link of document.querySelectorAll('[data-local-demo]')) link.hidden = false;
}
