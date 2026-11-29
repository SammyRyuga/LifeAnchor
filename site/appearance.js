(() => {
  const key = 'lifeanchor-appearance';
  const system = matchMedia('(prefers-color-scheme: dark)');
  const choices = ['system', 'light', 'dark'];
  const read = () => {
    try {
      const saved = localStorage.getItem(key);
      return choices.includes(saved) ? saved : 'system';
    } catch {
      return 'system';
    }
  };
  let preference = read();

  function apply() {
    const dark = preference === 'dark' || (preference === 'system' && system.matches);
    document.documentElement.dataset.theme = dark ? 'dark' : 'light';
    document.querySelector('meta[name="theme-color"]')?.setAttribute('content', dark ? '#191e19' : '#f6f2e5');
    document.querySelectorAll('[data-appearance]').forEach(select => { select.value = preference; });
  }

  apply();
  system.addEventListener('change', apply);
  window.addEventListener('storage', event => {
    if (event.key === key || event.key === null) {
      preference = read();
      apply();
    }
  });
  document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('[data-appearance]').forEach(select => {
      select.addEventListener('change', () => {
        preference = choices.includes(select.value) ? select.value : 'system';
        try { localStorage.setItem(key, preference); } catch { /* Keep the preference for this page. */ }
        apply();
      });
    });
    apply();
  });
})();
