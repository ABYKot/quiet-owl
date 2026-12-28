/* Runs before the page's own scripts. `X` = {on, s: scriptlet calls, c: css, p: popup guard}; `V` = link to the app, or null */
function qsRun(X, F, more, V) {
  const time = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'currentTime');
  if (X.on) try { qsAdVideo(); } catch (e) { }
  qsPlayer(X.on, V, time);
  if (!X.on) return;
  if (X.f) try { qsPrint(X.f, X.n, X.w); } catch (e) { }
  for (const a of X.s) { try { F[a[0]].apply(null, a.slice(1)); } catch (e) { } }
  const add = (css) => {
    if (!css) return;
    try {
      const sh = new CSSStyleSheet();
      sh.replaceSync(css);
      document.adoptedStyleSheets = [...document.adoptedStyleSheets, sh];
    } catch (e) {
      const put = () => { const s = document.createElement('style'); s.textContent = css; (document.head || document.documentElement).appendChild(s); };
      if (document.documentElement) put(); else document.addEventListener('DOMContentLoaded', put, { once: true });
    }
  };
  add(X.c);
  if (X.p) {
    const here = location.hostname.split('.').slice(-2).join('.');
    const foreign = (u) => { try { const h = new URL(u, location.href); return !/^https?:$/.test(h.protocol) || h.hostname.split('.').slice(-2).join('.') !== here; } catch (e) { return true; } };
    const win = () => { // looks like a normal popup that opened
      const f = document.createElement('iframe');
      f.style.cssText = 'position:absolute;width:1px;height:1px;left:-9999px;top:-9999px;border:0';
      (document.body || document.documentElement).appendChild(f);
      const w = f.contentWindow;
      try { Object.defineProperty(w, 'opener', { value: window }); w.close = function close() { f.remove(); }; } catch (e) { }
      setTimeout(() => f.remove(), 15000);
      return w;
    };
    window.open = new Proxy(window.open, { apply(t, s, a) { return !a[0] || foreign(a[0]) ? win() : Reflect.apply(t, s, a); } });
    document.addEventListener('click', (e) => {
      const l = e.target && e.target.closest && e.target.closest('a[target="_blank"]');
      if (l && !e.isTrusted && foreign(l.href)) { e.preventDefault(); e.stopImmediatePropagation(); }
    }, true);
  }
  if (!more) return;
  const seen = new Set();
  let todo = [], timer = 0;
  const flush = () => {
    timer = 0;
    if (!todo.length) return;
    const t = todo; todo = [];
    try { const r = more(t.join(' ')); if (r && r.then) r.then(add, () => { }); else add(r); } catch (e) { }
  };
  const look = (el) => {
    if (el.id && typeof el.id === 'string' && !seen.has('#' + el.id)) { seen.add('#' + el.id); if (!/\s/.test(el.id)) todo.push('#' + el.id); }
    if (el.classList) for (const c of el.classList) if (!seen.has('.' + c)) { seen.add('.' + c); todo.push('.' + c); }
  };
  const start = () => {
    for (const el of document.querySelectorAll('[id],[class]')) look(el);
    flush();
    new MutationObserver((ms) => {
      for (const m of ms) for (const n of m.addedNodes) if (n.nodeType === 1) { look(n); if (n.firstElementChild) for (const el of n.querySelectorAll('[id],[class]')) look(el); }
      if (todo.length && !timer) timer = setTimeout(flush, 120);
    }).observe(document, { childList: true, subtree: true });
  };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start, { once: true }); else start();
}

/* Video ad lists (VAST/VMAP) read as valid but empty, so players go straight to the programme. */
function qsAdVideo() {
  const isAd = (t) => typeof t === 'string' && /<(VAST|vmap:VMAP|VideoAdServingTemplate)[\s>]/.test(t.slice(0, 3000));
  const none = '<VAST version="3.0"></VAST>';
  DOMParser.prototype.parseFromString = new Proxy(DOMParser.prototype.parseFromString, {
    apply(t, s, a) { return isAd(a[0]) ? Reflect.apply(t, s, [none, a[1]]) : Reflect.apply(t, s, a); }
  });
  const d = Object.getOwnPropertyDescriptor(XMLHttpRequest.prototype, 'responseXML');
  Object.defineProperty(XMLHttpRequest.prototype, 'responseXML', {
    ...d, get: new Proxy(d.get, {
      apply(t, s, a) {
        const x = Reflect.apply(t, s, a);
        const r = x && x.documentElement;
        if (r && /^(VAST|vmap:VMAP)$/.test(r.nodeName)) while (r.firstChild) r.firstChild.remove();
        return x;
      }
    })
  });
  // players that take their ads as a setting
  const strip = (o) => { if (o && typeof o === 'object') for (const k of ['advertising', 'vastOptions', 'adTagUrl', 'vastUrl', 'preroll', 'midroll']) if (k in o) try { delete o[k]; } catch (e) { } return o; };
  let jw;
  try {
    Object.defineProperty(window, 'jwplayer', {
      configurable: true, enumerable: true, get() { return jw; },
      set(v) {
        jw = typeof v !== 'function' ? v : new Proxy(v, {
          apply(t, s, a) {
            const p = Reflect.apply(t, s, a);
            if (p && typeof p.setup === 'function' && !p.setup.__q) {
              const f = p.setup;
              const g = function setup(c) { if (c && c.playlist && Array.isArray(c.playlist)) c.playlist.forEach((i) => { delete i.adschedule; }); return f.call(this, strip(c)); };
              Object.defineProperty(g, '__q', { value: true });
              try { p.setup = g; } catch (e) { }
            }
            return p;
          }
        });
      }
    });
  } catch (e) { }
}

/* Fewer details for recognising this phone. Level 1 gives common answers; level 2 also blurs drawing and sound tests. */
function qsPrint(level, seed, pc) {
  const get = (C, k, val) => {
    const p = window[C] && window[C].prototype, d = p && Object.getOwnPropertyDescriptor(p, k);
    if (d && d.get) Object.defineProperty(p, k, { ...d, get: new Proxy(d.get, { apply(t, s, a) { const r = Reflect.apply(t, s, a); return typeof val === 'function' ? val(r) : val; } }) });
  };
  get('Navigator', 'hardwareConcurrency', 8);
  get('Navigator', 'deviceMemory', 8);
  get('BatteryManager', 'charging', true);
  get('BatteryManager', 'level', 1);
  get('BatteryManager', 'chargingTime', 0);
  get('BatteryManager', 'dischargingTime', Infinity);
  if (!('globalPrivacyControl' in Navigator.prototype)) Object.defineProperty(Navigator.prototype, 'globalPrivacyControl', { configurable: true, enumerable: true, get() { return true; } });
  else get('Navigator', 'globalPrivacyControl', true);
  if (level < 2) return;
  const one = Object.freeze([navigator.language]);
  get('Navigator', 'languages', one);
  for (const C of ['WebGLRenderingContext', 'WebGL2RenderingContext']) {
    const p = window[C] && window[C].prototype;
    if (p) p.getParameter = new Proxy(p.getParameter, { apply(t, s, a) { const r = Reflect.apply(t, s, a); return r && a[0] === 37445 ? (pc ? 'Google Inc. (Intel)' : 'Qualcomm') : r && a[0] === 37446 ? (pc ? 'ANGLE (Intel, Intel(R) UHD Graphics 620 Direct3D11 vs_5_0 ps_5_0, D3D11)' : 'Adreno (TM) 640') : r; } });
  }
  // recognition tests draw small pictures; larger ones are real content and stay exact
  const SMALL = 300000, C2 = CanvasRenderingContext2D.prototype, H = HTMLCanvasElement.prototype;
  const read = C2.getImageData, put = C2.putImageData, draw = C2.drawImage, ctx = H.getContext;
  const blur = (d) => {
    let x = seed | 1;
    for (let i = 0; i < d.length; ) {
      x = (Math.imul(x, 1103515245) + 12345) & 0x7fffffff;
      if (d[i + 3] === 255) d[i + x % 3] ^= 1;
      i += 4 * (17 + (x >> 8) % 60);
    }
  };
  C2.getImageData = new Proxy(read, { apply(t, s, a) { const r = Reflect.apply(t, s, a); try { if (r.width * r.height <= SMALL) blur(r.data); } catch (e) { } return r; } });
  const copy = (c) => {
    const w = c.width, h = c.height;
    if (!w || !h || w * h > SMALL) return c;
    try {
      const o = document.createElement('canvas');
      o.width = w; o.height = h;
      const g = ctx.call(o, '2d');
      draw.call(g, c, 0, 0);
      const d = read.call(g, 0, 0, w, h);
      blur(d.data);
      put.call(g, d, 0, 0);
      return o;
    } catch (e) { return c; }
  };
  for (const k of ['toDataURL', 'toBlob']) H[k] = new Proxy(H[k], { apply(t, s, a) { return Reflect.apply(t, s instanceof HTMLCanvasElement ? copy(s) : s, a); } });
  if (window.OfflineAudioContext) {
    const done = new WeakSet(), chan = AudioBuffer.prototype.getChannelData;
    const soft = (b) => { if (b && !done.has(b)) { done.add(b); const n = 1 + (seed % 997) / 1e7; for (let c = 0; c < b.numberOfChannels; c++) { const d = chan.call(b, c); for (let i = seed % 13; i < d.length; i += 13) d[i] *= n; } } return b; };
    const P = OfflineAudioContext.prototype;
    P.startRendering = new Proxy(P.startRendering, { apply(t, s, a) { return Reflect.apply(t, s, a).then(soft); } });
    get('OfflineAudioCompletionEvent', 'renderedBuffer', soft);
  }
}

/* Everything that needs to know about the video on screen. */
function qsPlayer(on, V, time) {
  const site = (h) => h.split('.').slice(-2).join('.');
  const here = site(location.hostname);
  const foreign = (u) => { try { const h = new URL(u, location.href); return /^https?:$/.test(h.protocol) && site(h.hostname) !== here; } catch (e) { return false; } };
  const id = Math.random().toString(36).slice(2);
  const now = (v) => time.get.call(v);
  const visible = (el) => { const r = el.getBoundingClientRect(); return r.width >= 160 && r.height >= 90 && r.bottom > 0 && r.top < innerHeight ? r.width * r.height : 0; };
  let cur = null, since = 0, loop = 0, fast = 0, buttons = false, broken = false, learned = false, checked = 0, fail = 0, swept = 0;

  const WORDS = new RegExp([
    '(rewind|replay|back(ward)?|forward|seek|skip|jump)[\\s_-]*(by|for)?[\\s_-]*(5|10|15|20|30)(\\D|$)',
    '(^|\\D)(5|10|15|20|30)[\\s_-]*(s|sec|secs|second|seconds)?[\\s_-]*(rewind|back|backward|forward|replay)',
    '(seek|skip|fast|step|jump)[_-]?(back|backward|forward|rewind)',
    'jw-icon-rewind|vjs-(seek|skip)-|(^|[\\s_-])rewind([\\s_-]|$)'].join('|'), 'i');
  // players that skip by double tap or keys have no button, only the picture they flash up when it happens
  const FLASH = /(seek|skip|forward|rewind)[_-]?(overlay|indicator|ripple|feedback|animation|gesture)|double-?tap|tap-?to-?seek/i;
  // well-known players that always have their own 10-second skipping
  const KNOWN = /(^|\.)(youtube(-nocookie)?|netflix|primevideo|hotstar|jiohotstar|disneyplus|sonyliv|zee5|hulu|max|hbomax|crunchyroll)\.(com|in)$/;
  // "+10", "-10s", "10 sec", or the same in a label in any language: "Avancer de 10 secondes"
  const NUMBER = /^\W{0,3}(5|10|15|20|30)\s*(s|sec|secs|seconds?)?\W{0,3}$/i, LABEL = /(^|\D)(5|10|15|20|30)[\s-]*(s\b|se[ck]|seg|сек|秒|초|ثان|सेक|সেক|விநாடி|సెక|ಸೆಕ|സെക്ക)/i, NOT = /\bads?\b|minute|:\d\d|\/|speed|timer|autoplay|next (video|episode)/i;
  const words = (el) => {
    let s = '';
    for (const a of ['aria-label', 'title', 'data-title', 'data-tooltip', 'data-plyr', 'data-testid', 'data-icon', 'icon', 'name', 'src', 'class', 'id', 'href', 'xlink:href']) { const v = el.getAttribute && el.getAttribute(a); if (v && v.length < 200) s += v + ' | '; }
    return s;
  };
  const isSkip = (el) => WORDS.test(words(el));
  const box = (v) => {
    const r = v.getBoundingClientRect();
    let b = v.parentElement || v;
    const full = document.fullscreenElement;
    if (full && full !== v && full.contains(v)) return full;
    for (let p = b; p && p !== document.body && p !== document.documentElement; p = p.parentElement) {
      const q = p.getBoundingClientRect();
      if (q.height > r.height * 1.5 + 60 || q.width > r.width * 1.3 + 40) break;
      b = p;
    }
    return b;
  };
  // a button the site took away does not count; a whole row of controls that is only hidden for now does
  const shown = (el, top) => { for (let e = el; e && e !== top; e = e.parentElement) if (getComputedStyle(e).display === 'none' && (e === el || e.querySelectorAll('button,[role="button"],[role="slider"],input[type="range"]').length < 3)) return false; return true; };
  const pressable = (el) => el.matches('button,[role="button"],a[href^="#"],a:not([href])') || !el.closest('button,[role="button"],a') && getComputedStyle(el).cursor === 'pointer';
  const hasButtons = (v) => {
    const top = box(v);
    const scan = (root, depth) => {
      let n = 0; const bare = [];
      for (const el of root.querySelectorAll('*')) {
        if (++n > 3000) break;
        if (el.shadowRoot && depth < 3 && scan(el.shadowRoot, depth + 1)) return true;
        if (el === v || el.contains(v)) continue;
        if (isSkip(el) && shown(el, top)) return true;
        if (FLASH.test(el.getAttribute('class') || '')) return true;
        const label = (el.getAttribute('aria-label') || el.getAttribute('title') || ''), text = el.textContent.length < 24 ? el.textContent.trim() : '';
        if (!label && !text || !pressable(el) || !shown(el, top)) continue;
        if (label.length < 60 && LABEL.test(label) && !NOT.test(label)) return true;
        if (NUMBER.test(text)) { const d = text.match(/\d+/)[0]; if (bare.includes(d)) return true; bare.push(d); }       // one back and one forward
      }
      return false;
    };
    return scan(top, 0) || !!(top.getRootNode().host && scan(top.getRootNode(), 1));
  };

  const range = (v) => {
    const s = v.seekable, n = s.length;
    const a = n ? s.start(0) : 0;
    const e = n ? s.end(n - 1) : v.duration;
    return [a, isFinite(e) ? e : now(v)];
  };
  let goal = 0, turn = 0, asked = 0;

  /* The site's player jumped by a round number of seconds right after a tap, a click or a key. When it does that
     twice, it has its own skipping, whatever it looks like. Dragging the site's time bar does not count. */
  let act = null, jumps = 0, last = 0;
  const acted = (e) => { if (e.isTrusted && cur && !e.repeat && !/^Arrow/.test(e.key || '')) { const p = e.composedPath()[0]; act = p && p.nodeType === 1 && p.closest('input[type="range"],[role="slider"],[class*="progress" i],[class*="timeline" i],[class*="scrub" i],[class*="seek-?bar" i]') ? null : { t: Date.now(), at: now(cur) }; } };
  addEventListener('pointerdown', acted, true);
  addEventListener('keydown', acted, true);
  addEventListener('seeking', (e) => {
    const v = e.target, t = Date.now();
    if (v !== cur || !act || learned || t - act.t > 900 || t - asked < 1500 || t - last < 60) return;
    last = t;
    const d = Math.abs(now(v) - act.at);
    if ([5, 10, 15, 20, 30].some((x) => Math.abs(d - x) < 0.7)) { if (++jumps > 1) learned = true; } else jumps = 0;
    act = null;
  }, true);
  const seek = (v, by, exact) => {
    const from = exact ? 0 : Date.now() - asked < 900 ? goal : now(v), [a, e] = range(v);   // quick taps add up
    const to = goal = Math.max(a, Math.min(e - 0.3, from + by));
    const mine = ++turn;
    asked = Date.now();
    if (Math.abs(to - now(v)) < 0.5) return;
    const set = () => { try { time.set.call(v, to); } catch (x) { } };
    const ok = () => mine !== turn || Math.abs(now(v) - to) < 4 + 1.5 * (v.playbackRate || 1);
    set();
    setTimeout(() => { if (ok()) return; set(); setTimeout(() => { if (!ok()) fail++; }, 900); }, 700);
  };

  // where the video sits, in parts of the screen's width; only the main page knows
  const where = (r) => {
    const w = window.visualViewport;
    return window === window.top && w ? [r.left - w.offsetLeft, r.top - w.offsetTop, r.width, r.height].map((x) => (x / w.width).toFixed(4)) : [0, 0, 0, 0];
  };

  const pickVideo = () => {
    let best = null, size = 0;
    for (const v of vids) {
      if (!v.isConnected) { vids.delete(v); continue; }
      const s = visible(v) * (v.paused ? 0.2 : 1);
      if (s > size) { size = s; best = v; }
    }
    return best;
  };

  const sweep = (v) => {
    const r = v.getBoundingClientRect();
    const seen = new Set();
    for (const x of [0.2, 0.5, 0.8]) for (const y of [0.15, 0.5, 0.85]) {
      const px = r.left + r.width * x, py = r.top + r.height * y;
      if (px < 0 || py < 0 || px >= innerWidth || py >= innerHeight) continue;
      for (const el of document.elementsFromPoint(px, py)) {
        if (el === v || el.contains(v)) break;
        if (seen.has(el)) continue;
        seen.add(el);
        const q = el.getBoundingClientRect(), cs = getComputedStyle(el);
        const adFrame = el.tagName === 'IFRAME' && v.tagName !== 'IFRAME' && foreign(el.src) && !/captcha|challenge/i.test(el.src);
        const adLink = el.tagName === 'A' && el.href && foreign(el.href) && q.width * q.height > r.width * r.height * 0.08;
        const trap = +cs.zIndex >= 2147483000 && !el.textContent.trim() && !el.querySelector('video,button,input,svg,iframe') && q.width * q.height > r.width * r.height * 0.5;
        if (adFrame || adLink || trap) el.style.setProperty('display', 'none', 'important');
      }
    }
  };
  const SKIP_AD = /^\W*(skip|close)( this)? (ad|ads|advert|advertisement)\b/i;
  const pressSkip = (v) => {
    for (const el of box(v).querySelectorAll('button,[role="button"],[class*="skip" i],[id*="skip" i]')) {
      const t = (el.innerText || el.getAttribute('aria-label') || '').trim();
      if (t.length > 40 || el.disabled || !(SKIP_AD.test(t) || /^skip\W*$/i.test(t) && /(^|[^a-z])ads?([^a-z]|$)/i.test(words(el))) || !el.offsetParent) continue;
      if (/\d\s*s?$/.test(t)) continue;       // still counting down
      el.click();
      return;
    }
  };

  const tick = () => {
    loop = 0;
    const v = pickVideo();
    if (v !== cur) { cur = v; since = Date.now(); checked = 0; buttons = broken = false; }
    if (!v) { if (V) try { V.video(id, ''); } catch (e) { } return; }
    const t = Date.now();
    if (!buttons && t - checked > (t - since < 3000 ? 700 : 2500)) { checked = t; try { buttons = KNOWN.test(location.hostname) || hasButtons(v); } catch (e) { } }
    if (on && t - swept > 1200) { swept = t; try { sweep(v); pressSkip(v); } catch (e) { } }
    if (V) {
      const [a, e] = range(v);
      const r = v.getBoundingClientRect();
      let c = '';
      try { c = V.video(id, [Math.round(r.width * r.height), v.paused ? 1 : 0, now(v).toFixed(1), a.toFixed(1), e.toFixed(1), v.duration === Infinity ? 1 : 0, v.playbackRate, learned ? 2 : buttons && !broken || t - since < 1800 ? 1 : 0, fail, ...where(r)].join(' ')) || ''; } catch (x) { }
      for (const m of c.split(';')) {
        if (m[0] === 's') seek(v, +m.slice(1));
        else if (m[0] === 't') seek(v, +m.slice(1), true);
        else if (m[0] === 'r') v.playbackRate = +m.slice(1);
        else if (m === 'h') { fast = t; v.pause(); }
        else if (m === 'p') { if (v.paused) v.play(); else v.pause(); }
        if (m) fast = t;
      }
    }
    loop = setTimeout(tick, v.paused && t - fast > 5000 ? 600 : 250);
  };
  const vids = new Set();
  const wake = (e) => { const v = e.target; if (v && v.tagName === 'VIDEO') { vids.add(v); if (!loop) loop = setTimeout(tick, 60); } };
  // players may keep the element out of the page or in a shadow root, so listen at the source
  HTMLMediaElement.prototype.play = new Proxy(HTMLMediaElement.prototype.play, { apply(t, s, a) { try { if (s && s.tagName === 'VIDEO') wake({ target: s }); } catch (e) { } return Reflect.apply(t, s, a); } });
  addEventListener('play', wake, true);
  addEventListener('playing', wake, true);

  // a skip button that is there but does nothing: bring ours in
  addEventListener('click', (e) => {
    const v = cur;
    if (!v || !buttons || broken || learned || KNOWN.test(location.hostname)) return;
    if (!e.composedPath().slice(0, 6).some((el) => el.nodeType === 1 && el !== v && !el.contains(v) && isSkip(el))) return;
    const from = now(v), [a, end] = range(v);
    if (from - a < 4 || end - from < 4) return;
    setTimeout(() => { if (v === cur && Math.abs(now(v) - from) < 3.5) broken = true; }, 1200);
  }, true);

  // pages that show the player in a frame can still lay ads over that frame
  if (window === top) setInterval(() => {
    if (document.hidden) return;
    if (V && V.frame) {
      let big = null, most = 0;
      for (const f of document.querySelectorAll('iframe')) {
        const r = f.getBoundingClientRect(), k = r.width / r.height;
        if (r.width >= innerWidth * 0.6 && k > 1.2 && k < 2.5 && r.width * r.height > most) { most = r.width * r.height; big = r; }
      }
      try { V.frame(big ? where(big).join(' ') : ''); } catch (e) { }
    }
    if (!on) return;
    for (const f of document.querySelectorAll('iframe[allowfullscreen],iframe[allow*="fullscreen"]')) if (visible(f) > innerWidth * 120) try { sweep(f); } catch (e) { }
  }, 1500);

  if (!V || !V.picking) return;
  let picking = false;
  const path = (el) => {
    const good = (c) => /^[a-zA-Z][\w-]{2,40}$/.test(c) && !/\d{3,}|[a-z][A-Z][a-z][A-Z]/.test(c);
    const part = (n) => {
      if (n.id && good(n.id)) return '#' + CSS.escape(n.id);
      const c = [...n.classList].filter(good).slice(0, 3);
      if (c.length) return n.localName + c.map((x) => '.' + CSS.escape(x)).join('');
      return n.localName + ':nth-of-type(' + (1 + [...n.parentElement.children].filter((x) => x.localName === n.localName).indexOf(n)) + ')';
    };
    let s = part(el), n = el;
    for (let i = 0; i < 5 && document.querySelectorAll(s).length > 1 && n.parentElement && n.parentElement !== document.documentElement; i++) { n = n.parentElement; s = part(n) + ' > ' + s; }
    return s;
  };
  const stop = (e) => { e.preventDefault(); e.stopImmediatePropagation(); };
  const down = (e) => { if (!e.isTrusted) return; try { picking = V.picking(); } catch (x) { picking = false; } if (picking) stop(e); };
  addEventListener('pointerdown', down, { capture: true, passive: false });
  for (const n of ['touchstart', 'touchend', 'mousedown', 'mouseup', 'pointerup']) addEventListener(n, (e) => { if (picking) stop(e); }, { capture: true, passive: false });
  addEventListener('click', (e) => {
    if (!picking) return;
    stop(e);
    picking = false;
    let el = e.target;
    const same = (a, b) => { const x = a.getBoundingClientRect(), y = b.getBoundingClientRect(); return Math.abs(x.width - y.width) < 12 && Math.abs(x.height - y.height) < 12; };
    while (el.parentElement && el.parentElement !== document.body && el.parentElement !== document.documentElement && same(el, el.parentElement) && !el.parentElement.querySelector('video')) el = el.parentElement;
    if (el === document.body || el === document.documentElement || el.tagName === 'VIDEO' || el.querySelector('video')) { V.picked(location.hostname, ''); return; }
    const s = path(el);
    if (document.querySelectorAll(s).length > 40) { V.picked(location.hostname, ''); return; }
    for (const x of document.querySelectorAll(s)) x.style.setProperty('display', 'none', 'important');
    V.picked(location.hostname, s);
  }, { capture: true, passive: false });
}
