/* Runs first in every frame of every site. @K@ is a random word made each time the app starts, @O@ the name of the app's rule object. */
const W = window.chrome && window.chrome.webview;
if (!W) return;
let u = location.href, h = location.hostname;
if (h === 'quiet.owl') return;                       // the app's own pages keep their link to the app
if (!h) { try { u = parent.location.href; h = parent.location.hostname; } catch (e) { } }
const post = W.postMessage.bind(W), send = (o) => { o.k = '@K@'; try { post(o); } catch (e) { } };
const sync = W.hostObjects && W.hostObjects.sync, soon = W.hostObjects;
const hear = W.addEventListener.bind(W);
let X = null, line = '', pick = false, late = null, box = '';
if (h) try { const s = sync['@O@'].cfg(u, h); if (typeof s === 'string') X = JSON.parse(s); } catch (e) { }
hear('message', (e) => {
  const d = e.data;
  if (!d || d.k !== '@K@') return;
  if (d.c) line += (line ? ';' : '') + d.c;
  if (d.pick !== undefined) pick = d.pick;
  if (d.cfg && late) { const f = late; late = null; f(JSON.parse(d.cfg)); }
});
// the page must not find a way to talk to the app
try { delete window.chrome.webview; } catch (e) { }
if (window.chrome && window.chrome.webview) try { Object.defineProperty(window.chrome, 'webview', { value: undefined, configurable: true }); } catch (e) { }
if (!h) return;
const V = {
  video(id, s) { send({ t: 'v', id, s }); const r = line; line = ''; return r; },
  frame(s) { if (s !== box) { box = s; send({ t: 'f', s }); } },
  picking() { return pick; },
  picked(host, sel) { pick = false; send({ t: 'p', host, sel }); }
};
// tells the app which link was really clicked, so a new tab for it is not mistaken for a pop-up
const clicked = (e) => {
  if (!e.isTrusted) return;
  const a = e.composedPath().find((n) => n.nodeType === 1 && n.localName === 'a' && n.href);
  if (!a || !/^https?:/.test(a.href)) return;
  const r = a.getBoundingClientRect(), big = r.width * r.height > innerWidth * innerHeight * 0.35;
  const seen = a.innerText.trim() || a.querySelector('img,svg,picture,video');
  if (big && !seen || getComputedStyle(a).opacity < 0.1) return;
  send({ t: 'l', h: a.href, b: e.button });
};
addEventListener('click', clicked, true);
addEventListener('auxclick', clicked, true);
