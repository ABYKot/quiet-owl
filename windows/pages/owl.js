/* The living owl on the home page, and what drifts behind it. One owl and one sky are kept for as long as the page lives; draw() in app.js puts them back in place. */
const OWL = (() => {
  const calmly = matchMedia('(prefers-reduced-motion: reduce)');
  const perch = document.createElement('div'), sky = document.createElement('canvas'), g = sky.getContext('2d');
  perch.className = 'perch'; sky.className = 'sky'; sky.setAttribute('aria-hidden', 'true');
  perch.innerHTML = `<button class="owl" type="button" aria-label="Pet the owl"><svg viewBox="17 15 74 72" aria-hidden="true"><g class="all"><path class="b" d="M27 30C34 31 39 34 42 38H66C69 34 74 31 81 30C83 38 83 44 81 49V60C81 76 69 85 54 85C39 85 27 76 27 60V49C25 44 25 38 27 30z"/><circle class="h" cx="42" cy="54" r="12.5"/><circle class="h" cx="66" cy="54" r="12.5"/><g class="e"><circle class="b" cx="42" cy="54" r="5.5"/></g><g class="e"><path class="b r" d="M62.5 47.5v13L73 54z"/></g><g class="smile"><path d="M36 56q6-8 12 0"/><path d="M60 56q6-8 12 0"/></g><circle class="lid" cx="42" cy="54" r="13"/><circle class="lid" cx="66" cy="54" r="13"/><g class="arc"><path d="M35 55q7 6 14 0"/><path d="M59 55q7 6 14 0"/></g><path class="h k" d="M50.5 66h7L54 73z"/><g class="phones"><path d="M25 54C22 12 86 12 83 54"/><rect x="20" y="47" width="8" height="17" rx="4"/><rect x="80" y="47" width="8" height="17" rx="4"/></g></g></svg></button><p class="says" aria-live="polite"></p>`;
  const owl = perch.querySelector('.owl'), says = perch.querySelector('.says'), eyes = perch.querySelectorAll('.e');
  let level = 2, kind = 1, dark = true, colour = '#f4b544', focus = 0, bits = [], w = 0, h = 0, mx = 0, my = 0, near = false, ex = 0, ey = 0, moved = Date.now(), asleep = false, frame = 0, last = 0, quiet = 0, busy = false;

  const pulse = (c, ms) => { owl.classList.remove(c); void owl.offsetWidth; owl.classList.add(c); setTimeout(() => owl.classList.remove(c), ms); };
  const tell = (s) => { clearTimeout(quiet); says.textContent = s; says.classList.add('on'); quiet = setTimeout(() => says.classList.remove('on'), 5000); };
  const nap = () => { asleep = true; owl.classList.add('shut'); };
  const wake = () => { moved = Date.now(); if (asleep) { asleep = false; owl.classList.remove('shut'); if (level === 2) pulse('hop', 500); } go(); };
  const happy = (ms) => { owl.classList.add('happy'); setTimeout(() => owl.classList.remove('happy'), ms); };

  function size() {
    const k = 1, a = innerWidth, b = innerHeight;
    if (a === w && b === h && sky.width === Math.round(a * k)) return;
    w = a; h = b; sky.width = Math.round(w * k); sky.height = Math.round(h * k); g.setTransform(k, 0, 0, k, 0, 0); seed();
  }
  function seed() {
    const n = !kind || !level ? 0 : Math.round(Math.min(1.6, w * h / 1e6) * [0, 34, 90, 80][kind]);
    bits = Array.from({ length: n }, () => ({ x: Math.random() * w, y: Math.random() * h, r: kind === 1 ? 1.5 + Math.random() * 1.8 : .6 + Math.random() * 1.6, a: Math.random() * 6.3, s: .3 + Math.random() * .7 }));
  }
  function paint(d) {
    g.clearRect(0, 0, w, h);
    const v = d * (level === 2 ? 1 : .4); g.fillStyle = kind === 1 ? colour : dark ? '#f1efea' : '#6d7f95';
    for (const p of bits) {
      p.a += .02 * v; let x = p.x;
      if (kind === 1) {
        p.x += Math.cos(p.a) * p.s * v; p.y += Math.sin(p.a * 1.3) * p.s * .7 * v;
        if (near && level === 2) { const q = mx - p.x, z = my - p.y, l = Math.hypot(q, z); if (l < 150 && l > 18) { p.x += q / l * .7 * d; p.y += z / l * .7 * d; } }
      } else if (kind === 3) { p.y += p.s * v; p.x += Math.cos(p.a) * .3 * v; }
      p.x = (p.x + w) % w; p.y = (p.y + h) % h; if (kind === 2 && near && level === 2) x = p.x - (mx - w / 2) * .012 * p.r; else x = p.x;
      g.globalAlpha = kind === 3 ? .65 : .3 + .6 * Math.abs(Math.sin(p.a)); g.beginPath(); g.arc(x, p.y, p.r, 0, 7); g.fill();
    }
    g.globalAlpha = 1;
  }
  function look() {
    let x = 0, y = 0;
    if (near && !asleep) { const r = owl.getBoundingClientRect(), a = mx - r.left - r.width / 2, b = my - r.top - r.height * .54, l = Math.hypot(a, b) || 1, m = Math.min(5, l / 22); x = a / l * m; y = b / l * m; }
    if (Math.abs(x - ex) + Math.abs(y - ey) < .05) return;
    ex += (x - ex) * .3; ey += (y - ey) * .3;
    eyes[0].setAttribute('transform', `translate(${ex.toFixed(2)} ${ey.toFixed(2)})`); eyes[1].setAttribute('transform', `translate(${(ex * .7).toFixed(2)} ${(ey * .7).toFixed(2)})`);
  }
  /* 30 pictures a second while the pointer moves, half of that when it rests, 9 while the owl naps; none while hidden, and none 45 seconds after the last movement */
  const idle = () => !level || document.hidden || !perch.isConnected || Date.now() - moved > 45000;
  function step(t) { frame = 0; if (idle()) return; const d = Math.min(8, (t - last) / 16); last = t; if (bits.length) paint(d); look(); next(); }
  /* a timer sets the pace, because fast screens would otherwise wake this up to 240 times a second */
  const next = () => { frame = setTimeout(() => { frame = requestAnimationFrame(step); }, asleep ? 110 : Date.now() - moved > 1500 ? 60 : 30); };
  function go() { if (!frame && !idle()) next(); }

  function catchAds(n) {
    const text = 'Caught ' + n.toLocaleString() + (n === 1 ? ' ad or tracker' : ' ads and trackers') + ' since you were last here';
    wake();
    if (level < 2 || busy) { tell(text); if (level) happy(900); return; }
    busy = true; const ad = document.createElement('span'); ad.className = 'ad'; ad.textContent = 'AD'; ad.setAttribute('aria-hidden', 'true'); perch.append(ad);
    setTimeout(() => ad.classList.add('go'), 350);
    setTimeout(() => { ad.remove(); pulse('gulp', 400); happy(900); tell(text); busy = false; }, 1050);
  }

  addEventListener('pointermove', (e) => { mx = e.clientX; my = e.clientY; near = true; if (level) wake(); }, { passive: true });
  addEventListener('keydown', () => { if (level) wake(); });
  document.documentElement.addEventListener('pointerleave', () => { near = false; });
  owl.addEventListener('click', () => { wake(); happy(1100); if (level === 2) pulse('hop', 500); });
  addEventListener('resize', () => { if (perch.isConnected) { size(); if (level) go(); } });
  document.addEventListener('visibilitychange', () => { if (!document.hidden && level && perch.isConnected) wake(); });
  setInterval(() => {
    if (owl.classList.contains('focus') && focus <= Date.now()) rest(0);
    if (!level || document.hidden || !perch.isConnected) return;
    if (asleep) { if (level === 2 && Date.now() - moved < 45000) { const z = document.createElement('span'); z.className = 'z'; z.textContent = 'z'; z.setAttribute('aria-hidden', 'true'); perch.append(z); setTimeout(() => z.remove(), 2400); } }
    else if (Date.now() - moved > 15000) nap();
    else if (!owl.classList.contains('happy')) { owl.classList.add('shut'); setTimeout(() => { if (!asleep) owl.classList.remove('shut'); }, 170); }
  }, 2800);

  /** The owl wears headphones until this moment. */
  function rest(end) { focus = end || 0; const on = focus > Date.now(); owl.classList.toggle('focus', on); let c = perch.querySelector('.left'); if (!on) { if (c) c.remove(); return; } if (!c) { c = document.createElement('p'); c.className = 'left'; perch.append(c); } c.innerHTML = `Focus time <b data-end="${focus}">${clock((focus - Date.now()) / 1000)}</b>`; }
  return {
    level: (m) => m == null || m < 0 ? (calmly.matches ? 0 : 2) : m,
    perch, sky,
    /** Puts the owl and the sky into the freshly drawn home page. */
    place(root, s) {
      const was = level + ' ' + kind; level = this.level(s.motion); kind = s.sky; dark = s.wall ? !s.pale : !s.light;
      root.querySelector('.home').prepend(sky); root.querySelector('.in').prepend(perch); owl.dataset.level = level; root.querySelector('.home').dataset.motion = level;
      colour = getComputedStyle(root.querySelector('.home')).getPropertyValue('--mark').trim() || colour; sky.hidden = !level || !kind;
      size(); if (was !== level + ' ' + kind) seed(); if (!level) { asleep = false; near = false; owl.classList.remove('shut'); ex = ey = 0; for (const e of eyes) e.setAttribute('transform', 'translate(0.00 0.00)'); }
      rest(s.focus); if (s.caught) catchAds(s.caught); go();
    },
    /** Nothing on the page changed: only the owl may have something to say. */
    news(s) { rest(s.focus); if (s.caught) catchAds(s.caught); go(); },
    rest, tilt() { if (level === 2 && perch.isConnected) pulse('tilt', 700); }
  };
})();
