(function () {
  var d = document, root = d.documentElement, calm = matchMedia('(prefers-reduced-motion: reduce)').matches;
  function $(s, e) { return (e || d).querySelector(s); } function $$(s, e) { return [].slice.call((e || d).querySelectorAll(s)); }
  function icon(btn, id) { $('use', btn).setAttribute('href', '#i-' + id); }

  /* owls */
  var OWL = '<path class="b" d="M27 30C34 31 39 34 42 38H66C69 34 74 31 81 30C83 38 83 44 81 49V60C81 76 69 85 54 85C39 85 27 76 27 60V49C25 44 25 38 27 30z"/><circle class="h" cx="42" cy="54" r="12.5"/><circle class="h" cx="66" cy="54" r="12.5"/><g class="e e1"><circle cx="42" cy="54" r="5.5"/></g><g class="e e2"><path d="M62.5 47.5v13L73 54z" stroke="var(--owl)" stroke-width="2" stroke-linejoin="round"/></g><circle class="lid l1" cx="42" cy="54" r="12.8"/><circle class="lid l2" cx="66" cy="54" r="12.8"/><path class="arc a1" d="M34 55q8 7 16 0"/><path class="arc a2" d="M58 55q8 7 16 0"/><path class="h" d="M50.500 66h7L54 73z" stroke="var(--hole)" stroke-linejoin="round"/>';
  var live = $$('[data-owl]').filter(function (o) { o.innerHTML = OWL; o.setAttribute('aria-hidden', 'true'); if (o.dataset.owl === 'rest') o.classList.add('rest'); return !o.dataset.owl; });
  function flick(o, c, ms) { o.classList.add(c); setTimeout(function () { o.classList.remove(c); }, ms || 170); }
  if (!calm) {
    var wait = 0; addEventListener('pointermove', function (e) { if (wait) return; wait = requestAnimationFrame(function () { wait = 0;
      live.forEach(function (o) { var r = o.getBoundingClientRect(); if (r.bottom < 0 || r.top > innerHeight) return; var x = e.clientX - r.left - r.width / 2, y = e.clientY - r.top - r.height / 2, m = Math.hypot(x, y) || 1, k = Math.min(1, m / 160) * 4.6 / m;
        $$('.e', o).forEach(function (g) { g.style.transform = 'translate(' + x * k + 'px,' + y * k + 'px)'; }); }); }); }, { passive: true });
    setInterval(function () { if (!d.hidden) live.forEach(function (o) { if (!o.classList.contains('rest')) flick(o, 'blink'); }); }, 5200);
  }
  live.forEach(function (o) { o.addEventListener('click', function () { flick(o, 'winkl', 420); }); });
  $$('.perch .owl,.lost .owl').forEach(function (o) { o.addEventListener('pointerenter', function () { o.classList.remove('rest'); }); o.addEventListener('pointerleave', function () { o.classList.add('rest'); }); });

  /* theme */
  function theme(t) { root.dataset.theme = t; try { localStorage.setItem('theme', t); } catch (e) { } paint(); }
  function paint() { var t = root.dataset.theme, b = $('#theme'); if (b) icon(b, t === 'light' ? 'moon' : 'sun'); $$('[data-t]').forEach(function (x) { x.setAttribute('aria-pressed', x.dataset.t === t); }); var m = $('meta[name=theme-color]'); if (m) m.content = t === 'light' ? '#f3f3f1' : '#151617'; }
  paint(); if (!$('#stage')) return;
  $('#theme').onclick = function () { theme(root.dataset.theme === 'light' ? 'dark' : 'light'); }; $$('[data-t]').forEach(function (b) { b.onclick = function () { theme(b.dataset.t); }; });
  addEventListener('scroll', function () { $('#bar').classList.toggle('on', scrollY > 20); }, { passive: true });

  /* hero: the noisy page */
  var ADS = [['5%', '15%', '42%', '20%', '#e8261c', '#fff200', 'YOU ARE VISITOR 1,000,000!!!<small>Claim your free toaster</small>', -4], ['52%', '27%', '46%', '17%', '#00c2ff', '#06224a', 'HOT DEAL 99% OFF<small>Ends in 00:00:03</small>', 3], ['-4%', '42%', '36%', '27%', '#ffe600', '#c1121f', 'Your PC has 47 viruses!<small>Clean now</small>', 5], ['36%', '50%', '40%', '25%', '#fff', '#222', '<span>Allow notifications?</span><small>Allow &nbsp; Also allow</small>', -2], ['71%', '49%', '32%', '29%', '#ff2bd1', '#fff', 'Spin to WIN<small>Everyone wins!*</small>', 6], ['2%', '73%', '45%', '21%', '#28c840', '#fff', 'DOWNLOAD<small>(not the real button)</small>', 2], ['50%', '77%', '44%', '19%', '#7a1fff', '#fff200', 'One weird trick for owls<small>Birds hate it</small>', -5], ['24%', '30%', '34%', '15%', '#ff7a00', '#fff', 'SUBSCRIBE!<small>Or close in 5</small>', 7], ['12%', '90%', '78%', '11%', '#111', '#0f0', 'Your video will start after 4 ads', 0]];
  var stage = $('#stage'), box = $('#ads'), count = $('#count'), big = $('.owl.big'), btn = $('#noise'), noisy = false, timers = [];
  function later(f, ms) { timers.push(setTimeout(f, ms)); } function clear() { timers.forEach(clearTimeout); timers = []; }
  function loud() { clear(); noisy = true; stage.classList.add('noisy'); big.classList.add('rest'); count.textContent = '0'; box.innerHTML = '';
    ADS.forEach(function (a, i) { var e = d.createElement('div'); e.className = 'ad in' + (i % 3 ? '' : ' jig'); e.innerHTML = '<u>x</u>' + a[6]; e.style.cssText = 'left:' + a[0] + ';top:' + a[1] + ';width:' + a[2] + ';height:' + a[3] + ';background:' + a[4] + ';color:' + a[5] + ';--t:' + a[7] + 'deg;--s:' + (i % 2 ? 1 : -1) * (30 + i * 9) + 'deg;--x:' + (i % 2 ? 1 : -1) * (12 + i * 7) + 'px;--d:' + (i * 0.09) + 's;animation-delay:' + i * 0.07 + 's'; box.appendChild(e); }); label(); }
  function quiet() { clear(); noisy = false; big.classList.remove('rest'); label(); if (calm) { box.innerHTML = ''; count.textContent = ADS.length; stage.classList.remove('noisy'); return; }
    stage.classList.remove('noisy'); later(function () { $$('.ad', box).forEach(function (e, i) { e.style.animationDelay = ''; e.className = 'ad off'; later(function () { count.textContent = i + 1; }, i * 90 + 200); }); }, 420); later(function () { flick(big, 'winkl', 420); }, 1900); later(function () { box.innerHTML = ''; }, 2600); }
  function label() { btn.textContent = noisy ? 'Make it quiet' : 'Bring the noise back'; btn.setAttribute('aria-pressed', noisy); }
  btn.onclick = function () { noisy ? quiet() : loud(); if (stage.getBoundingClientRect().top > innerHeight - 160) stage.scrollIntoView({ behavior: calm ? 'auto' : 'smooth', block: 'center' }); };
  if (calm) quiet(); else { loud(); later(quiet, 1900); }

  /* right download for this device */
  var ua = navigator.userAgent, os = /Android/.test(ua) ? 'android' : /Windows/.test(ua) ? 'windows' : '';
  if (os) { var g = $('#get'); $('span', g).textContent = os === 'android' ? 'Download for Android' : 'Download for Windows'; $('#' + os).classList.add('yours'); }

  /* video */
  var LEN = 4734, pos = 1936, run = !calm, speeds = [1, 1.25, 1.5, 2, .5], sp = 0, dist = 0, boost = 0, seen = false, last = 0, sleepAt = 0, seek = $('#seek'), night = $('#night'), play = $('[data-v=play]');
  function clock(s) { s = Math.floor(s); var h = Math.floor(s / 3600), m = Math.floor(s / 60) % 60, x = ('0' + s % 60).slice(-2); return h ? h + ':' + ('0' + m).slice(-2) + ':' + x : m + ':' + x; }
  function show() { $('#time').textContent = clock(pos) + ' / ' + clock(LEN); seek.value = pos; seek.style.setProperty('--p', pos / LEN * 100 + '%'); seek.setAttribute('aria-valuetext', clock(pos)); icon(play, run ? 'pause' : 'play'); play.setAttribute('aria-label', run ? 'Pause' : 'Play'); trainAt(dist, pos / LEN); }
  function flash(t, x) { var f = $('#flash'); f.textContent = t; f.style.left = x; f.classList.remove('go'); void f.offsetWidth; f.classList.add('go'); }
  function hop(s) { wake(); pos = Math.max(0, Math.min(LEN, pos + s)); boost = calm ? 0 : (s > 0 ? 1 : -1) * 2600; flash((s > 0 ? '+' : '−') + '10', s > 0 ? '76%' : '24%'); show(); start(); }
  function wake() { night.classList.remove('on'); if (sleepAt) { sleepAt = 0; } $('#sleep').textContent = 'Sleep timer'; $('[data-v=sleep]').classList.remove('set'); }
  function toggle() { if (night.classList.contains('on')) { wake(); run = true; } else run = !run; if (pos >= LEN) pos = 0; show(); start(); }
  play.onclick = toggle; $('#screen').onclick = toggle; $('[data-v=back]').onclick = function () { hop(-10); }; $('[data-v=fwd]').onclick = function () { hop(10); };
  $('[data-v=speed]').onclick = function () { sp = (sp + 1) % speeds.length; this.textContent = speeds[sp] + '×'; flash(speeds[sp] + '×', '50%'); };
  $('[data-v=sleep]').onclick = function () { if (sleepAt || night.classList.contains('on')) { wake(); run = true; show(); start(); return; } run = true; sleepAt = performance.now() + 5000; this.classList.add('set'); show(); start(); };
  seek.oninput = function () { pos = +seek.value; if (night.classList.contains('on')) wake(); show(); };
  var ticking = false, shown = 0;
  function start() { if (!ticking) { ticking = true; last = performance.now(); requestAnimationFrame(tick); } }
  function tick(t) { var dt = Math.min(.05, Math.max(0, (t - last) / 1000)); last = t;
    if (run) { pos = Math.min(LEN, pos + dt * speeds[sp]); if (pos >= LEN) run = false; if (!calm) dist += dt * 150 * speeds[sp]; }
    if (boost) { dist += boost * dt; boost *= Math.pow(.004, dt); if (Math.abs(boost) < 8) boost = 0; }
    if (sleepAt) { var left = Math.ceil((sleepAt - t) / 1000); if (left <= 0) { sleepAt = 0; run = false; night.classList.add('on'); $('#sleep').textContent = 'Wake up'; } else $('#sleep').textContent = 'Sleeping in ' + left + ' s'; }
    if (t - shown > 200 || !run) { shown = t; show(); } else trainAt(dist, pos / LEN);
    if (seen && (run || boost || sleepAt)) requestAnimationFrame(tick); else ticking = false; }
  new IntersectionObserver(function (e) { seen = e[0].isIntersecting; if (seen && run) start(); }, { threshold: .1 }).observe($('#player')); show();

  /* spot the copy: the same rules the app uses, with a shorter list of names */
  var REAL = { google: 'google.com', youtube: 'youtube.com', facebook: 'facebook.com', instagram: 'instagram.com', whatsapp: 'whatsapp.com', telegram: 'telegram.org', twitter: 'twitter.com', linkedin: 'linkedin.com', microsoft: 'microsoft.com', netflix: 'netflix.com', hotstar: 'hotstar.com', amazon: 'amazon.in', flipkart: 'flipkart.com', myntra: 'myntra.com', spotify: 'spotify.com', github: 'github.com', swiggy: 'swiggy.com', paypal: 'paypal.com', paytm: 'paytm.com', phonepe: 'phonepe.com', hdfcbank: 'hdfcbank.com', icicibank: 'icicibank.com', axisbank: 'axisbank.com', onlinesbi: 'onlinesbi.sbi', zerodha: 'zerodha.com' };
  var MONEY = /^(paypal|paytm|phonepe|hdfcbank|icicibank|axisbank|onlinesbi|zerodha)$/, BAIT = /^(login|signin|verify|kyc|ekyc|secure|update|support|reward|rewards|refund|netbanking|care|account|unlock|offer|cashback|claim|alert)$/, CHEAP = /\.(xyz|top|online|site|info|live|icu|shop|club|vip|click|link|store|website|fun)$/, FINE = /^(paypay|goggle|googles|instagrams|facebooks|amazona|amazone|amazons|amazing|telegrams|telegraf|telegra|youtubes|youtuber|githubs)$/;
  function shape(s) { return s.replace(/rn/g, 'm').replace(/vv/g, 'w').replace(/0/g, 'o').replace(/[1i]/g, 'l').replace(/5/g, 's').replace(/3/g, 'e').replace(/-/g, ''); }
  function near(a, b) { var n = a.length, m = b.length, i = 0; if (Math.abs(n - m) > 1) return false; while (i < n && i < m && a[i] === b[i]) i++; if (n === m) return i < n && (a.slice(i + 1) === b.slice(i + 1) || a[i] === b[i + 1] && a[i + 1] === b[i] && a.slice(i + 2) === b.slice(i + 2)); return n > m ? a.slice(i + 1) === b.slice(i) : a.slice(i) === b.slice(i + 1); }
  function copyOf(host) { var p = host.split('.'), two = p.length > 2 && /^(co|com|org|net|gov|ac|bank)$/.test(p[p.length - 2]) && p[p.length - 1].length === 2, site = p.slice(two ? -3 : -2), lab = site[0], k;
    for (k in REAL) if (host === REAL[k] || host.endsWith('.' + REAL[k])) return null; for (k in REAL) if (('.' + host).indexOf('.' + REAL[k] + '.') >= 0) return REAL[k]; if (FINE.test(lab)) return null;
    for (k in REAL) { if (lab === k) { if (MONEY.test(k) && CHEAP.test(host)) return REAL[k]; continue; } if (shape(lab) === shape(k)) return REAL[k]; if (k.length > 5 && lab.length > 5 && lab[0] === k[0] && near(lab, k)) return REAL[k]; if (MONEY.test(k) && lab.indexOf('-') > 0) { var w = lab.split('-'); if (w.indexOf(k) >= 0 && w.some(function (x) { return BAIT.test(x); })) return REAL[k]; } } return null; }
  var addr = $('#addr'), out = $('#verdict'), was = '';
  function say(c, h, t, m, e) { if (was === c + h + t + m) return; was = c + h + t + m; out.className = 'verdict ' + c; void out.offsetWidth; out.classList.add('new'); out.textContent = ''; var b = d.createElement('b'), s = d.createElement('span'); b.textContent = h; s.textContent = t; if (m) { var k = d.createElement('mark'); k.textContent = m; s.append(k, e || ''); } out.append(b, s); }
  function check() { var h = addr.value.trim().toLowerCase().replace(/^[a-z]+:\/\//, '').replace(/[\/?#].*$/, '').replace(/^www\./, '').replace(/:\d+$/, ''); if (!/^[^\s.]+(\.[^\s.]+)+$/.test(h)) return say('', 'Type a web address', 'For example gooogle.com'); var r = copyOf(h); r ? say('bad', 'This looks like a copy', 'The real site is ', r, '. Quiet Owl stops here and asks you first.') : say('good', 'No warning for this one', 'The name does not imitate a site we watch. The app also checks it against the danger lists.'); }
  addr.oninput = check; $('#spot').onsubmit = function (e) { e.preventDefault(); check(); }; $$('#eg button').forEach(function (b) { b.onclick = function () { addr.value = b.textContent; check(); }; }); check();

  /* wash a link */
  var link = $('#link'), wash = $('#wash');
  function dirty() { link.className = 'link'; link.innerHTML = 'https://news.example/owls-at-night?page=2'; ['&utm_source=chat', '&utm_medium=social', '&utm_campaign=winter', '&fbclid=IwAR0q7Zk', '&gclid=Cj0KCQ', '&igshid=MzRlOD'].forEach(function (t, i) { var e = d.createElement('i'); e.textContent = t; e.style.cssText = '--d:' + i * .08 + 's;--x:' + (i % 2 ? 40 : -30) + 'px;--s:' + (i % 2 ? 50 : -40) + 'deg'; link.append(e, d.createElement('wbr')); }); wash.textContent = 'Wash it'; }
  wash.onclick = function () { if (link.classList.contains('done')) return dirty(); if (link.classList.contains('clean')) return; link.classList.add('clean'); setTimeout(function () { $$('i,wbr', link).forEach(function (e) { e.remove(); }); link.classList.add('done'); wash.textContent = 'Make it dirty again'; }, calm ? 0 : 1100); }; dirty();

  /* number that counts up once */
  var num = $('[data-n]'); if (!calm) { new IntersectionObserver(function (e, o) { if (!e[0].isIntersecting) return; o.disconnect(); var end = +num.dataset.n, t0 = performance.now(); (function f(t) { var p = Math.max(0, Math.min(1, (t - t0) / 1300)); num.textContent = Math.round(end * (1 - Math.pow(1 - p, 4))).toLocaleString('en-US'); if (p < 1) requestAnimationFrame(f); })(t0); }, { threshold: .6 }).observe(num); }

  /* features */
  var A = 'a', W = 'w', F = [['Blocking', ['Ads, pop-ups and forced redirects', 'Trackers and hidden scripts', 'Filters that update by themselves', 'Hide anything on a page with a tap', 'Report an ad that got through', ['Blocker for Chrome, Brave, Opera and others', A]]],
    ['Safety', ['Warnings for dangerous and copycat sites', 'Secure connections first', 'Clean links when you open, copy or share', 'Download guard', 'Fingerprint protection with three levels', 'Forget chosen sites when their tab closes', 'Private tabs', ['App lock', A]]],
    ['Watching', ['10-second skip on any video', 'Playback speed', 'Watch later and Continue watching', 'Sleep timer', ['Picture in picture and background play', A], ['Floating window for any video or site', W]]],
    ['Browsing', ['Reader view', 'History you can clear in one tap', 'Find in page', 'Translate any page into your language', 'Bookmarks with a name or only an icon', ['Downloads listed in the app', A], ['Long pull down to reload', A], ['Tab groups', A], ['Pages saved for offline', A], ['QR scanner and voice search', A], ['Drag tabs and full keyboard shortcuts', W], ['Bookmarks bar', W], ['Split view', W], ['Quick notes', W], ['Focus timer', W], ['Weekly report, kept on your PC', W]]],
    ['Made yours', ['Dark and light, matching your device', 'Home screen wallpapers', 'A living owl and moving backgrounds', 'Text size slider', 'Search in Settings', 'Arrange your own site tiles', 'Backup file to move to a new device']]];
  var cols = $('#cols'); F.forEach(function (g) { var b = d.createElement('div'), h = d.createElement('h3'), u = d.createElement('ul'); h.textContent = g[0]; g[1].forEach(function (x) { var l = d.createElement('li'), p = Array.isArray(x) ? x[1] : ''; l.textContent = p ? x[0] : x; if (p) { l.dataset.p = p; var s = d.createElement('span'); s.textContent = p === A ? 'Android only' : 'Windows only'; l.append(s); } u.append(l); }); b.append(h, u); cols.append(b); });
  $$('[data-f]').forEach(function (b) { b.onclick = function () { $$('[data-f]').forEach(function (x) { x.setAttribute('aria-pressed', x === b); }); $$('li', cols).forEach(function (l) { l.classList.toggle('no', b.dataset.f !== 'all' && !!l.dataset.p && l.dataset.p !== b.dataset.f); }); }; });
})();
