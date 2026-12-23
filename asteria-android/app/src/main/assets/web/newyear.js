'use strict';
/* Новогоднее оформление: снег, гирлянда, счётчик дней, салют на поздравление.
   Работает с 23 декабря по 14 января; выключается в «Оформлении». */
(() => {
  const now = new Date();
  if (!((now.getMonth() === 11 && now.getDate() >= 23) || (now.getMonth() === 0 && now.getDate() <= 14))) return;
  const KEY = 'asteria.newyear';
  const calm = window.matchMedia('(prefers-reduced-motion: reduce)');
  let on = true;
  try { on = localStorage.getItem(KEY) !== 'off'; } catch (e) {}

  const canvas = (id) => {
    const c = document.createElement('canvas');
    c.id = id; c.setAttribute('aria-hidden', 'true'); document.body.appendChild(c);
    return c;
  };
  const fit = (c) => {
    if (c.width !== innerWidth || c.height !== innerHeight) { c.width = innerWidth; c.height = innerHeight; }
    return c.getContext('2d');
  };

  const snow = canvas('nySnow');
  const flakes = Array.from({ length: innerWidth < 700 ? 35 : 70 }, () => ({
    x: Math.random(), y: Math.random(), r: 1 + Math.random() * 2.2, v: 18 + Math.random() * 30, p: Math.random() * 6.28,
  }));
  let raf = 0, last = 0;
  function frame(t) {
    raf = requestAnimationFrame(frame);
    if (t - last < 33) return; // 30 кадров/с — бережём батарею
    const dt = Math.min((t - last) / 1000, .1); last = t;
    const g = fit(snow), light = /light/.test(document.documentElement.dataset.theme || 'light');
    g.clearRect(0, 0, snow.width, snow.height);
    g.fillStyle = light ? 'rgba(120,160,225,.55)' : 'rgba(255,255,255,.65)';
    for (const f of flakes) {
      f.y = (f.y + f.v * dt / snow.height) % 1;
      g.beginPath();
      g.arc(f.x * snow.width + Math.sin(t / 1400 + f.p) * 14, f.y * snow.height, f.r, 0, 6.29);
      g.fill();
    }
  }

  const days = document.createElement('span');
  days.className = 'ny-days';
  days.textContent = '🎄 С Новым годом!';
  document.querySelector('.sidebar-top-title-wrap')?.appendChild(days);

  function apply() {
    document.documentElement.classList.toggle('ny', on);
    days.hidden = !on;
    cancelAnimationFrame(raf);
    snow.hidden = !on || calm.matches;
    if (!snow.hidden) raf = requestAnimationFrame(frame);
  }

  function fireworks() {
    if (!on || calm.matches || document.getElementById('nyFire')) return;
    const c = canvas('nyFire'), g = fit(c), colors = ['#ff4d5e', '#ffc233', '#37c978', '#479dff', '#b47bff'];
    const parts = [];
    for (let k = 0; k < 4; k++) {
      const x = c.width * (.15 + Math.random() * .7), y = c.height * (.15 + Math.random() * .35);
      for (let i = 0; i < 40; i++) {
        const a = Math.random() * 6.29, s = 40 + Math.random() * 150;
        parts.push({ x, y, vx: Math.cos(a) * s, vy: Math.sin(a) * s, c: colors[(k + i % 2) % 5], d: k * .35 });
      }
    }
    const start = performance.now();
    (function step(t) {
      const el = Math.max(0, (t - start) / 1000);
      g.clearRect(0, 0, c.width, c.height);
      for (const p of parts) {
        const a = el - p.d;
        if (a < 0 || a > 1.4) continue;
        g.globalAlpha = 1 - a / 1.4; g.fillStyle = p.c;
        g.fillRect(p.x + p.vx * a, p.y + p.vy * a + 60 * a * a, 3, 3);
      }
      if (el < 2.6) requestAnimationFrame(step); else c.remove();
    })(start);
  }
  const input = document.getElementById('messageInput');
  const check = () => { if (/с нов(ым|ый) год|с наступающим|happy new year/i.test(input.textContent)) fireworks(); };
  // capture: читаем текст до того, как app.js очистит поле
  document.getElementById('sendBtn')?.addEventListener('click', check, true);
  input?.addEventListener('keydown', (e) => { if (e.key === 'Enter' && !e.shiftKey && !e.isComposing && matchMedia('(pointer: fine)').matches) check(); }, true);

  const before = document.getElementById('apModeSeg')?.closest('.ap-card');
  if (before) {
    const row = document.createElement('label');
    row.className = 'ap-card ap-card-pad ny-row';
    row.innerHTML = '<span>Новогоднее оформление</span><input type="checkbox">';
    const box = row.querySelector('input');
    box.checked = on;
    box.addEventListener('change', () => {
      on = box.checked;
      try { localStorage.setItem(KEY, on ? 'on' : 'off'); } catch (e) {}
      apply();
    });
    before.parentNode.insertBefore(row, before.previousElementSibling);
  }
  calm.addEventListener?.('change', apply);
  apply();
})();
