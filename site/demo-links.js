if (['localhost', '127.0.0.1', '[::1]'].includes(window.location.hostname)) {
  const primary = document.querySelector('[data-demo-primary]');
  primary.href = '/demo';
  primary.textContent = 'Open the browser version';
  for (const link of document.querySelectorAll('[data-local-demo]')) link.hidden = false;
}

const copyCommand = document.querySelector('[data-copy-command]');
if (copyCommand && navigator.clipboard?.writeText) {
  const command = document.querySelector('#try-command');
  const status = document.querySelector('.try-copy-status');
  copyCommand.hidden = false;
  copyCommand.addEventListener('click', async () => {
    status.textContent = '';
    try {
      await navigator.clipboard.writeText(command.textContent);
      status.textContent = 'Command copied.';
    } catch {
      status.textContent = 'Select the command to copy it manually.';
    }
  });
}
