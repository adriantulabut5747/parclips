/* parclips download page */
{
  const $ = (s, r = document) => r.querySelector(s);
  const cfg = window.PARCLIPS_CONFIG || {};

  // nav: solid once the orange hero has scrolled away
  const nav = $('#nav'), hero = $('.hero');
  if (nav && hero && 'IntersectionObserver' in window) {
    const navObs = new IntersectionObserver(([e]) => nav.classList.toggle('solid', !e.isIntersecting), { rootMargin: '-72px 0px 0px 0px' });
    navObs.observe(hero);
    // pause hero animations while off screen
    const art = $('.art');
    const artObs = new IntersectionObserver(([e]) => art && art.classList.toggle('paused', !e.isIntersecting));
    if (art) artObs.observe(art);
  }

  // mobile menu
  const mb = $('#menuB'), menu = $('#menu');
  if (mb && menu) {
    mb.addEventListener('click', () => {
      const on = menu.classList.toggle('on');
      mb.setAttribute('aria-expanded', String(on));
      mb.setAttribute('aria-label', on ? 'Close menu' : 'Open menu');
    });
    menu.addEventListener('click', e => { if (e.target.closest('a')) { menu.classList.remove('on'); mb.setAttribute('aria-expanded', 'false'); } });
  }

  // download buttons: real link when the APK is hosted, otherwise a friendly note
  const dlg = $('#dlDlg');
  let lastFocus = null;
  const close = () => { if (dlg) { dlg.hidden = true; lastFocus && lastFocus.focus(); } };
  document.querySelectorAll('[data-download]').forEach(a => {
    if (cfg.androidApkUrl) { a.href = cfg.androidApkUrl; a.setAttribute('download', 'parclips.apk'); return; }
    a.addEventListener('click', e => {
      if (!dlg) return;
      e.preventDefault(); lastFocus = a; dlg.hidden = false;
      const f = dlg.querySelector('a,button'); f && f.focus();
    });
  });
  if (dlg) {
    dlg.addEventListener('click', e => { if (e.target === dlg || e.target.closest('[data-close]')) close(); });
    document.addEventListener('keydown', e => { if (e.key === 'Escape' && !dlg.hidden) close(); });
  }

  const yr = $('#yr'); if (yr) yr.textContent = new Date().getFullYear();
}
