/* The app's own pages. Everything shown comes from the app as text and is escaped here. */
const W = window.chrome && chrome.webview, box = document.getElementById('app');
const ask = (o) => W.postMessage(o);
const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, (c) => '&#' + c.charCodeAt(0) + ';');
const COLORS = ['#2d5e8c', '#2f6b57', '#a33b35', '#8c5a6a', '#7a5a1e', '#4b5563'];
const tint = (s) => { let h = 0; for (const c of s) h = (h * 31 + c.charCodeAt(0)) & 0xffffff; return COLORS[h % COLORS.length]; };
const clock = (s) => { s = Math.max(0, Math.floor(s)); const h = Math.floor(s / 3600), m = Math.floor(s / 60) % 60, p = (x) => String(x).padStart(2, '0'); return h ? h + ':' + p(m) + ':' + p(s % 60) : m + ':' + p(s % 60); };
const left = (r) => r.len <= 0 ? '' : r.pos >= r.len - 1 ? 'Watched, ' : r.pos < 30 ? '' : Math.max(1, Math.round((r.len - r.pos) / 60)) + ' min left, ';
const num = (n) => Number(n || 0).toLocaleString();
const day = (t) => t ? new Date(t).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' }) : '';
const line = (d) => `<svg viewBox="0 0 24 24"><path d="${d}" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg>`;
Object.assign(ICON, { timer: line('M12,6a7,7 0,1 1,0,14a7,7 0,1 1,0,-14M12,9.5v3.5l2.5,1.5M9.5,3h5'), chart: line('M6,19v-7M12,19V5M18,19v-10') });
const LOG = [['1.6', ['Translate any page: the new button beside the floating video button', 'Bookmarks with an icon and a name, or only the icon', 'Search and a text size slider in Settings', 'Our video controls stay away where the player has its own 10-second skipping', 'A steady loading line, and the weekly count in the bottom left corner']], ['1.5.1', ['Sharp site icons on the home page, bookmarks and tabs', 'New tabs open at once, and Quiet Owl starts quicker', 'The expand button of a floating video opens its page in the browser']], ['1.5', ['A living owl on the home page: it watches your pointer, naps, and catches ads', 'Fireflies, stars or snow behind your home page', 'Choose how much moves: Off, Calm or Playful']], ['1.4', ['Real 4K wallpapers, free to use', 'Quiet Owl takes its colours from your wallpaper']], ['1.3', ['Float any video or whole site over your other apps, at any size', 'Bookmarks bar under the address bar', 'Split view: two sites side by side', 'Quick notes in a side panel', 'Focus timer that rests the sites you choose', 'Weekly owl report', 'Quiet Owl can now update itself', 'Plain pages are readable in the dark theme', 'Menus close when you click anywhere']], ['1.2', ['Sharp text on screens with display scaling']], ['1.1', ['Clear all history, and a cross on the Continue watching card']]];
const icon = (n) => ICON[n] || '';
let S = null, editing = false, q = '', timer = 0;

const fav = (r, cls) => `<span class="${cls}" style="background:${tint(r.host)}">${esc((r.title || r.host || '?').trim()[0] || '?').toUpperCase()}<img alt="" data-fav src="/icon/${esc(encodeURIComponent(r.host))}?${r.pic || 0}"></span>`;
const row = (r, sub, kill, more) => `<div class="r">${fav(r, 'fav')}<a class="t" href="${esc(r.url)}" data-open="${esc(r.url)}" title="${esc(r.url)}"><div>${esc(r.title)}</div><div class="small dim">${esc(sub)}</div></a>${more || ''}<button class="icon" data-do="${kill}" data-url="${esc(r.url)}" aria-label="Remove ${esc(r.title)}" title="Remove">${icon('close')}</button></div>`;
const empty = (s) => `<div class="empty">${icon('rest')}<p>${s}</p></div>`;

const NAV = [['home', 'home', 'Home'], ['later', 'later', 'Watch later'], ['bookmarks', 'star', 'Bookmarks'], ['history', 'clock', 'History'], ['focus', 'timer', 'Focus timer'], ['report', 'chart', 'Weekly report'], ['safety', 'shield', 'Safety check'], ['settings', 'settings', 'Settings'], ['support', 'heart', 'Support us']];
const shell = (title, sub, body, side) => `<div class="shell"><nav aria-label="Quiet Owl"><div class="name">${icon('mark')}Quiet Owl</div>${NAV.map((n) => `<button data-page="${n[0]}" class="${n[0] === S.page ? 'on' : ''}"${n[0] === S.page ? ' aria-current="page"' : ''}>${icon(n[1])}${n[2]}</button>`).join('')}</nav><main><header><div><h1>${title}</h1>${sub ? `<p class="dim">${sub}</p>` : ''}</div>${side || ''}</header>${body}</main></div>`;

const VIEW = {
  home() {
    if (S.priv) return `<div class="home private"><div class="in"><form class="find" id="find">${icon('private')}<input type="text" name="q" autocomplete="off" spellcheck="false" placeholder="Search or enter a site privately" aria-label="Search or enter a site"></form><div><h1>Private tab</h1><p class="dim">History, cookies and site data from private tabs are forgotten when you close them all. Files you download and bookmarks you save stay on this PC. Your network and the sites you visit can still see you.</p></div></div></div>`;
    const sites = S.sites.map((s) => `<a class="site" href="${esc(s.url)}" draggable="${editing}" data-site="${esc(s.url)}" title="${esc(s.url)}">${s.host === 'sudoku-arena.net' ? `<span class="tile"><img class="logo" alt="" src="/sudoku.png"></span>` : fav(s, 'tile')}<span>${esc(s.title)}</span>${editing ? `<button class="x" data-do="site.remove" data-url="${esc(s.url)}" aria-label="Remove ${esc(s.title)}">${icon('close')}</button>` : ''}</a>`).join('');
    const c = S.cont, l = (S.later || []).slice(0, 3);
    return `<div class="home${S.wall ? ' wall' : ''}${S.wall && S.pale ? ' pale' : ''}"${S.wall ? ` style="background-image:url(/wall/${esc(S.wall)}.jpg?${S.wall === 'own' ? S.ownwall : 0})"` : ''}><div class="in">
      <form class="find" id="find">${icon('search')}<input type="text" name="q" autocomplete="off" spellcheck="false" placeholder="Search or enter a site" aria-label="Search or enter a site"></form>
      ${c || l.length ? `<div class="pair">${c ? `<div><div class="top"><h2>Continue watching</h2><button class="icon" data-do="cont.remove" aria-label="Remove ${esc(c.title)}" title="Remove">${icon('close')}</button></div><a class="card cont" href="${esc(c.url)}" data-open="${esc(c.url)}" style="color:inherit;text-decoration:none"><div><b>${esc(c.title)}</b><p class="dim small">${esc(left(c))}${esc(c.host)}</p></div><span class="play">${icon('play')}</span><span class="bar"><i style="width:${Math.min(100, 100 * c.pos / Math.max(1, c.len))}%"></i></span></a></div>` : ''}${l.length ? `<div><div class="top"><h2>Watch later</h2><button class="btn" data-page="later">See all</button></div><div class="card list">${l.map((r) => row(r, left(r) + r.host, 'later.remove')).join('')}</div></div>` : ''}</div>` : ''}
      <div class="${editing ? 'edit' : ''}"><div class="top"><h2>Your sites</h2><button class="btn" data-edit>${editing ? 'Done' : 'Edit'}</button></div>${editing ? '<p class="dim small" style="margin-bottom:10px">Drag to rearrange. Click a site to rename it or change its address.</p>' : ''}<div class="sites">${sites}<button class="site" data-add><span class="tile add">${icon('plus')}</span><span>Add a site</span></button></div></div></div>
      <button class="week" data-page="report" title="Open the weekly report">${icon('shield')}<span><b>${num(S.week)}</b> ${S.week === 1 ? 'ad or tracker' : 'ads and trackers'} blocked this week</span></button></div>`;
  },
  later() { return shell('Watch later', S.rows.length ? S.rows.length + (S.rows.length === 1 ? ' video' : ' videos') : '', S.rows.length ? `<div class="card list">${S.rows.map((r) => row(r, left(r) + r.host, 'later.remove')).join('')}</div>` : empty('Open a video, then choose Add to Watch later in the menu.<br>You can also right-click any link.')); },
  bookmarks() {
    const m = q.toLowerCase(), rows = S.rows.filter((r) => (r.title + r.url).toLowerCase().includes(m)), folders = [...new Set(rows.map((r) => r.folder))].sort((a, b) => a.localeCompare(b));
    const list = folders.map((f) => (f ? `<div class="day">${esc(f)}</div>` : '') + `<div class="card list">${rows.filter((r) => r.folder === f).map((r) => row(r, r.host, 'mark.remove', `<button class="icon" data-mark="${esc(r.url)}" aria-label="Edit ${esc(r.title)}" title="Edit">${icon('settings')}</button>`)).join('')}</div>`).join('');
    return shell('Bookmarks', '', S.rows.length ? list || empty('No bookmark matches') : empty('Open a page, then click the star in the address bar.'), S.rows.length ? search() : '');
  },
  history() {
    let last = '', out = '';
    for (const r of S.rows) { const d = new Date(r.t).toLocaleDateString(undefined, { weekday: 'long', day: 'numeric', month: 'long' }); if (d !== last && !q) { out += (last ? '</div>' : '') + `<div class="day">${esc(d)}</div><div class="card list">`; last = d; } out += row(r, new Date(r.t).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' }) + ', ' + r.host, 'hist.remove'); }
    return shell('History', S.on ? 'Kept on this PC only' : 'History is off. Turn it on in Settings.', S.rows.length ? (q ? '<div class="card list">' : '') + out + '</div>' : empty(q ? 'Nothing matches' : 'Pages you open will be listed here.'), `<div style="display:flex;gap:10px">${search()}${S.rows.length ? '<button class="btn" data-do="hist.clear">Clear all</button>' : ''}</div>`);
  },
  settings() {
    const sw = (k, a, b) => `<div class="set"><div><div id="l-${k}">${a}</div>${b ? `<p>${b}</p>` : ''}</div><button class="sw" role="switch" aria-checked="${!!S[k]}" aria-labelledby="l-${k}" data-set="${k}"></button></div>`;
    const sel = (k, a, b, o) => `<div class="set"><div><label for="s-${k}">${a}</label>${b ? `<p>${b}</p>` : ''}</div><select id="s-${k}" data-sel="${k}">${o.map((x, i) => `<option value="${i}"${i === S[k] ? ' selected' : ''}>${esc(x)}</option>`).join('')}</select></div>`;
    S.motion = OWL.level(S.motion);
    const slide = (k, a, b, lo, hi, step) => `<div class="set"><div><label for="r-${k}">${a}</label><p>${b}</p></div><div class="slide"><span aria-hidden="true">A</span><input type="range" id="r-${k}" data-range="${k}" min="${lo}" max="${hi}" step="${step}" value="${S[k]}" aria-valuetext="${S[k]}%"><span class="big" aria-hidden="true">A</span><output for="r-${k}">${S[k]}%</output></div></div>`;
    const act = (d, a, b, t) => `<div class="set"><div><div>${a}</div><p>${b}</p></div><button class="btn" data-do="${d}">${t}</button></div>`;
    const chips = (l, d, f) => l.map((x) => `<span class="chip">${esc(f ? f(x) : x)}<button data-do="${d}" data-item="${esc(x)}" aria-label="Remove">${icon('close')}</button></span>`).join('');
    const part = (t, b) => `<section><h2>${t}</h2><div class="card">${b}</div></section>`;
    return shell('Settings', '', '<p class="empty" id="none" hidden>No setting matches</p>' + part('Browser',
      act('default', 'Default browser', 'Open links from other apps in Quiet Owl', 'Choose') + sel('search', 'Search with', '', S.searches) + sw('restore', 'Reopen tabs', 'Bring back your tabs when Quiet Owl starts') + sw('passwords', 'Offer to save passwords', 'Kept by the browser engine on this PC, protected by your Windows account') + sel('skip', '10-second skip buttons', 'Shown under a video', ['When the site has none', 'Always', 'Never']) + sel('tl', 'Translate pages to', 'The Translate button is next to the floating window button', S.langs))
      + part('Appearance', sel('theme', 'Theme', '', ['Automatic', 'Light', 'Dark']) + slide('text', 'Text size', 'Makes every page and its text larger or smaller', 50, 200, 5) + sw('marksbar', 'Bookmarks bar', 'Under the address bar. Ctrl+Shift+B shows or hides it.') + sw('match', 'Match the wallpaper', 'Quiet Owl takes its colours from your picture. With Theme on automatic it also turns light or dark to suit it.') + sel('motion', 'Animations', 'The owl, and what moves on the home page. Nothing moves on the sites you visit.', ['Off', 'Calm', 'Playful']) + sel('sky', 'Moving background', 'Drifts behind your home page, with or without a wallpaper', ['None', 'Fireflies', 'Stars', 'Snow']) + `<div class="set"><div><div>Home wallpaper</div><p>Real pictures in 4K, free for everyone to use. These are small previews. Click one you like to download it.</p></div></div>${S.hd.length ? `<div class="walls hd">${S.hd.map((w) => `<button data-wall="${w.id}" class="${S.wall === w.id ? 'on' : ''}${S.getting === w.id ? ' busy' : ''}" title="${esc(w.name)}, by ${esc(w.by)}" style="background-image:url(/wall/${w.id}-s.jpg)">${esc(w.name)}${S.getting === w.id ? '<i>Downloading…</i>' : w.have ? '' : `<i>Download ${(w.size / 1048576).toFixed(1)} MB</i>`}</button>`).join('')}</div>` : ''}<div class="walls">${['', 'train', 'dusk', 'pines', 'dunes', 'sea'].map((w) => `<button data-wall="${w}" class="${S.wall === w ? 'on' : ''}" aria-label="${w || 'None'}"${w ? ` style="background-image:url(/wall/${w}.jpg)"` : ''}>${w ? '' : 'None'}</button>`).join('')}<button ${S.ownwall && S.wall !== 'own' ? 'data-wall="own"' : 'data-do="photo"'} class="${S.wall === 'own' ? 'on' : ''}"${S.ownwall ? ` style="background-image:url(/wall/own.jpg?${S.ownwall});color:#fff;text-shadow:0 1px 4px #000"` : ''}>${S.wall === 'own' ? 'Change photo' : 'Your photo'}</button></div>`)
      + part('Safety', act('page:safety', 'Safety check', 'See what protects you and what needs attention', 'Open') + sw('guard', 'Warn about dangerous sites', num(S.threats) + ' sites reported for malware, scams or fake shops, and copies of well-known ones. Checked on this PC.') + sw('https', 'Secure connections first', 'Uses HTTPS when a site has it, and asks before opening one that does not') + sw('links', 'Clean links', 'Removes codes that track you from one site to another') + sel('finger', 'Fingerprint protection', 'Strict may make some sites ask if you are human more often', ['Off', 'Standard', 'Strict']) + sw('smartscreen', 'Microsoft Defender SmartScreen', 'A second check for harmful sites and downloads. It sends addresses you open to Microsoft.'))
      + part('Privacy', sw('history', 'Save history', 'Kept on this PC only') + sw('forget', 'Forget sites when their tab closes', 'Clears a site\'s cookies and data, which signs you out. Your home page sites are kept, and the shield menu can keep others.' + (S.keep.length ? '<br>' + chips(S.keep, 'unkeep') : '')) + act('clear', 'Clear browsing data', 'History, cookies and saved page data', 'Clear'))
      + part('Blocking', `<div class="set"><div><div>Filter lists</div><p>${num(S.rules)} rules. ${S.updating ? 'Updating…' : S.updated ? 'Updated ' + day(S.updated) : 'As they came with the app'}</p></div><button class="btn" data-do="update"${S.updating ? ' disabled' : ''}>Update</button></div><div class="set"><div><div>Sites with protection off</div><p>${S.off.length ? chips(S.off, 'protect') : 'None'}</p></div></div><div class="set"><div><div>Items you have hidden</div><p>${S.hide.length ? chips(S.hide, 'unhide', (x) => x.split('\t')[0] + ' ' + x.split('\t')[1].slice(0, 40)) : 'None'}</p></div></div>`)
      + part('Updates', act('page:update', 'Updates', 'What is new, and a check for the next version', 'Open') + sw('autoupdate', 'Install updates by themselves', 'If you do not answer for 3 days, an update installs when you close Quiet Owl') + sw('report', 'Tell me when the weekly report is ready'))
      + part('Backup', act('backup', 'Save a backup', 'Sites, bookmarks and blocking choices. Works with the Android app too. Not history, passwords or cookies.', 'Save') + act('bring', 'Restore a backup', 'Adds to what you already have', 'Open'))
      + `<p class="dim small" style="margin-left:20px">Quiet Owl for Windows ${esc(S.version)}. Uses uBlock Origin filters and scripts and EasyList (GPLv3), HaGeZi threat lists (GPLv3) and Microsoft Edge WebView2.</p>`, search('Search settings'));
  },
  safety() {
    let todo = 0;
    const r = (ok, a, b, act, t) => { if (ok === false) todo++; return `<div class="set stat ${ok == null ? 'info' : ok ? 'good' : 'bad'}">${icon(ok == null ? 'lock' : ok ? 'check' : 'alert')}<div style="flex:1"><div>${a}</div><p>${b}</p></div>${act ? `<button class="btn" data-do="${act}">${t}</button>` : ''}</div>`; };
    const on = (k, a) => r(S[k], a, S[k] ? 'On' : 'Off', S[k] ? '' : 'on:' + k, 'Turn on');
    const a = r(!!S.engine, 'Browser engine', S.engine ? 'Version ' + esc(S.engine) + '. Microsoft updates it by itself.' : 'Could not read its version') + r(!S.old, 'Ad and danger lists', S.updating ? 'Updating…' : S.updated ? 'Updated ' + day(S.updated) : 'As they came with the app', S.old && !S.updating ? 'update' : '', 'Update');
    const b = on('guard', 'Warnings for dangerous and fake sites') + on('https', 'Secure connections first') + on('links', 'Clean links') + r(S.finger > 0, 'Fingerprint protection', ['Off', 'Standard', 'Strict'][S.finger], S.finger ? '' : 'on:finger', 'Turn on') + r(!S.off.length, 'Sites with protection off', S.off.length ? esc(S.off.join(', ')) : 'None', S.off.length ? 'page:settings' : '', 'Review');
    const c = r(null, 'Microsoft Defender SmartScreen', S.smartscreen ? 'On' : 'Off') + r(null, 'Forget sites when their tab closes', S.forget ? 'On' : 'Off', 'page:settings', 'Change') + r(null, 'Default browser', S.isdefault ? 'Links open in Quiet Owl' : 'Links from other apps open elsewhere', S.isdefault ? '' : 'default', 'Choose');
    return shell(todo ? (todo === 1 ? 'One thing to improve' : todo + ' things to improve') : 'You are well protected', num(S.week) + (S.week === 1 ? ' ad or tracker' : ' ads and trackers') + ' blocked this week', `<section><h2>Up to date</h2><div class="card">${a}</div></section><section><h2>Switched on</h2><div class="card">${b}</div></section><section><h2>Extra</h2><div class="card">${c}</div></section><p class="dim small" style="margin-left:20px">No browser stops everything. Quiet Owl does not hide your IP address and cannot remove a virus that is already on your PC.</p>`);
  },
  focus() {
    const on = S.end > S.now, m = [15, 25, 50, 90], until = on ? new Date(S.end).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' }) : '';
    const top = on ? `<div class="card timer">${icon('mark')}<div class="count" role="timer" data-end="${S.end}">${clock((S.end - Date.now()) / 1000)}</div><p class="dim">${S.host ? `<b>${esc(S.host)}</b> is resting until ${esc(until)}` : `The owl keeps watch until ${esc(until)}`}</p><button class="btn" data-do="focus.stop">End now</button></div>`
      : `<div class="card timer">${icon('rest')}${S.host ? `<h2>${esc(S.host)} is open again</h2><button class="btn main" data-do="focus.open">Go to ${esc(S.host)}</button>` : ''}<h2>${S.host ? 'Or focus again' : 'How long do you want to focus?'}</h2><div class="mins">${m.map((x) => `<button class="btn${x === S.min ? ' main' : ''}" data-min="${x}">${x} min</button>`).join('')}<button class="btn${m.includes(S.min) ? '' : ' main'}" data-min="">${m.includes(S.min) ? 'Other' : S.min + ' min, change'}</button></div></div>`;
    const list = `<section><h2>Sites that rest while you focus</h2><div class="card"><div class="set"><div>${S.sites.length ? S.sites.map((x) => `<span class="chip">${esc(x)}${on ? '' : `<button data-do="focus.remove" data-item="${esc(x)}" aria-label="Remove ${esc(x)}">${icon('close')}</button>`}</span>`).join('') : '<p>No sites yet</p>'}</div><button class="btn" data-rest>Add a site</button></div></div></section>`;
    return shell('Focus timer', S.today ? num(S.today) + (S.today === 1 ? ' minute' : ' minutes') + ' of focus today' : '', `<section>${top}</section>${list}`);
  },
  report() {
    const wk = S.days.slice(7), was = S.days.slice(0, 7), sum = (l, k) => l.reduce((a, d) => a + d[k], 0), n = sum(wk, 'n'), o = sum(was, 'n'), max = Math.max(1, ...wk.map((d) => d.n)), sec = n * .05;
    const saved = sec < 90 ? Math.round(sec) + ' s' : sec < 5400 ? Math.round(sec / 60) + ' min' : (sec / 3600).toFixed(1) + ' h', name = (t, w) => new Date(t).toLocaleDateString(undefined, { weekday: w }), change = o ? Math.round(100 * (n - o) / o) : null, best = wk.findIndex((d) => d.n === max);
    const tile = (a, b) => `<div class="card num"><b>${a}</b><span>${b}</span></div>`;
    return shell('Weekly owl report', 'The last 7 days. Counted and kept only on this PC.', n + sum(wk, 'f') + sum(wk, 'p') + sum(wk, 'w') === 0 ? empty('Nothing to report yet. Browse a little and come back.') : `<section class="nums">${tile(num(n), n === 1 ? 'ad or tracker blocked' : 'ads and trackers blocked')}${tile(saved, 'of loading saved, roughly')}${tile(num(sum(wk, 'p')), 'pop-ups and redirects stopped')}${tile(num(sum(wk, 'f')) + ' min', 'of focus')}</section>
      <section><div class="card chart"><h2>Blocked each day</h2><p class="dim small">${change == null ? 'The first week with a full count' : change === 0 ? 'The same as the week before' : Math.abs(change) + '% ' + (change > 0 ? 'more' : 'fewer') + ' than the week before'}</p><div class="bars" role="img" aria-label="${esc(wk.map((d) => name(d.t, 'long') + ' ' + d.n).join(', '))}">${wk.map((d, i) => `<div class="col" data-tip="${esc(name(d.t, 'long') + ': ' + num(d.n) + ' blocked')}"><em>${i === best && d.n ? num(d.n) : ''}</em><i style="height:${d.n ? Math.max(1.5, 100 * d.n / max) : 0}%"></i><span>${i === 6 ? 'Today' : esc(name(d.t, 'short'))}</span></div>`).join('')}</div>
      <details><summary>Show as a table</summary><table><tr><th>Day</th><th>Blocked</th><th>Pop-ups</th><th>Warnings</th><th>Focus</th></tr>${wk.map((d) => `<tr><td>${esc(name(d.t, 'long'))}</td><td>${num(d.n)}</td><td>${num(d.p)}</td><td>${num(d.w)}</td><td>${num(d.f)} min</td></tr>`).join('')}</table></details></div></section><p class="dim small" style="margin-left:20px">Time saved is an estimate: a twentieth of a second for each item that did not have to load.${sum(wk, 'w') ? ' Quiet Owl also warned you ' + num(sum(wk, 'w')) + (sum(wk, 'w') === 1 ? ' time' : ' times') + ' about a harmful or fake site.' : ''}</p>`);
  },
  update() {
    const list = (l) => `<ul>${l.map((x) => `<li>${esc(x)}</li>`).join('')}</ul>`;
    const top = S.ready ? `<div class="card upd"><h2>Quiet Owl ${esc(S.next)} is ready</h2>${list(S.notes)}<p class="dim small">It takes a few seconds, and your tabs come back.${S.auto ? ' Without an answer it installs when you close Quiet Owl after ' + esc(day(S.due)) + '.' : ''}</p><div class="mins"><button class="btn main" data-do="upd.now">Update now</button><button class="btn" data-do="upd.later">Later</button></div></div>`
      : `<div class="card set"><div><div>Quiet Owl ${esc(S.version)}</div><p>${S.busy ? 'Checking…' : S.checked ? 'Last checked ' + esc(new Date(S.checked).toLocaleString([], { day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit' })) : 'Not checked yet'}</p></div><button class="btn" data-do="upd.check"${S.busy ? ' disabled' : ''}>Check now</button></div>`;
    return shell('Updates', '', `<section>${top}</section>${LOG.map((v) => `<section><h2>Version ${v[0]}</h2><div class="card upd">${list(v[1])}</div></section>`).join('')}`);
  },
  support() {
    return shell('Support us', 'Quiet Owl is free. Blocking and safety features will never be locked behind a payment. These help it get better.', `<section><div class="card"><div class="set stat info">${icon('flag')}<div style="flex:1"><div>Report an ad that got through</div><p>Tell us the site and we can write a rule for it</p></div><button class="btn" data-mail="An ad got through">Write</button></div><div class="set stat info">${icon('mail')}<div style="flex:1"><div>Suggest a feature or report a problem</div><p>${esc(S.mail)}</p></div><button class="btn" data-mail="Quiet Owl feedback">Write</button></div></div></section><section><div class="card set"><span class="tile"><img class="logo" alt="" src="/sudoku.png"></span><div style="flex:1"><h2>Sudoku Arena</h2><p>Our own puzzle site: Sudoku, Killer, Jigsaw and more. It shows ads, which pay for extra hints and second chances.</p></div><button class="btn main" data-open="https://sudoku-arena.net/">Play</button></div></section>`);
  }
};
const search = (hint) => `<input type="search" id="q" placeholder="${hint || 'Search'}" aria-label="${hint || 'Search this list'}" value="${esc(q)}">`;

/* other words people look for */
const ALSO = { text: 'zoom font bigger smaller magnify scale', theme: 'dark light night mode colour color', skip: 'video controls bar player forward back youtube', tl: 'translation language', marksbar: 'favourites favorites', wallpaper: 'background picture image photo', smartscreen: 'antivirus virus', history: 'browsing visited', forget: 'cookies sign out', clear: 'delete cookies cache', restore: 'startup start session', passwords: 'login sign in', search: 'google engine', finger: 'tracking privacy', bring: 'import', backup: 'export', update: 'ads blocker', 'page:update': 'version upgrade' };
/* shows only the settings that hold every word; a section's name brings its whole section */
function sift() {
  const w = q.toLowerCase().split(/\s+/).filter(Boolean), hit = (s) => w.every((x) => s.includes(x)); let any = false;
  for (const s of box.querySelectorAll('main section')) {
    const all = hit(s.querySelector('h2').textContent.toLowerCase()); let on = false, some = false;
    for (const e of s.querySelector('.card').children) {
      if (e.matches('.set')) { const c = e.querySelector('[data-set],[data-sel],[data-range],[data-do]'), d = c ? c.dataset : {}, k = d.set || d.sel || d.range || d.do || ''; const t = [...e.querySelectorAll('div > div:first-child, label, p')].map((x) => x.textContent).join(' ') + ' ' + (ALSO[k] || '') + (/wallpaper/i.test(e.textContent) ? ' ' + ALSO.wallpaper : ''); on = all || hit(t.toLowerCase()); }
      e.hidden = !on; some = some || on;       // the pictures follow the row they belong to
    }
    s.hidden = !some; any = any || some;
  }
  box.querySelector('#none').hidden = any;
}

function draw() {
  const root = document.documentElement; root.className = S.light ? 'light' : '';
  for (const k of ['bg', 'card', 'field', 'line', 'hover', 'ink', 'amber', 'on', 'mark']) if (S.colors) root.style.setProperty('--' + k, S.colors[k]); else root.style.removeProperty('--' + k);
  const y = scrollY, typing = document.activeElement && document.activeElement.id === 'q';
  box.innerHTML = VIEW[S.page]();
  for (const i of box.querySelectorAll('[data-fav]')) { const p = i.parentElement, on = () => { if (p.matches('.tile') && i.naturalWidth < 64) i.remove(); else p.classList.add('has'); }; i.addEventListener('error', () => i.remove()); if (i.complete && i.naturalWidth) on(); else i.addEventListener('load', on); }
  if (S.page === 'settings') sift();
  if (S.page === 'home' && !S.priv) { OWL.place(box, S); S.caught = 0; }
  scrollTo(0, y);
  if (typing) { const e = document.getElementById('q'); if (e) { e.focus(); e.setSelectionRange(q.length, q.length); } }
}
function form(title, fields, ok, done) {
  const d = document.createElement('dialog');
  d.innerHTML = `<form method="dialog"><h2>${esc(title)}</h2>${fields.map((f) => `<label>${esc(f[1])}<input type="text" name="${f[0]}" value="${esc(f[2])}" placeholder="${esc(f[3] || '')}" spellcheck="false"></label>`).join('')}<div class="act"><button class="btn" type="button">Cancel</button><button class="btn main">${esc(ok)}</button></div></form>`;
  document.body.append(d);
  d.querySelector('[type=button]').onclick = () => d.close();
  d.querySelector('form').onsubmit = (e) => { e.preventDefault(); const o = {}; for (const f of fields) o[f[0]] = d.querySelector(`[name=${f[0]}]`).value.trim(); d.close(); done(o); };
  d.onclose = () => d.remove();
  d.showModal();
}

box.addEventListener('submit', (e) => { e.preventDefault(); const v = e.target.elements.q.value.trim(); if (v) ask({ do: 'go', url: v }); });
box.addEventListener('input', (e) => { if (e.target.id !== 'q') return; q = e.target.value; if (S.page === 'settings') return sift(); clearTimeout(timer); timer = setTimeout(() => S.page === 'history' ? ask({ do: 'load', q }) : draw(), 150); });
box.addEventListener('input', (e) => { const r = e.target; if (!r.dataset.range) return; r.parentElement.querySelector('output').textContent = r.value + '%'; r.setAttribute('aria-valuetext', r.value + '%'); });
box.addEventListener('dblclick', (e) => { const r = e.target; if (r.dataset.range && r.value !== '100') ask({ do: 'set', key: r.dataset.range, value: 100 }); });
box.addEventListener('change', (e) => { if (e.target.dataset.range) return ask({ do: 'set', key: e.target.dataset.range, value: +e.target.value }); const k = e.target.dataset.sel; if (k) ask({ do: 'set', key: k, value: +e.target.value }); });
const press = (e, fresh) => {
  const b = e.target.closest('[data-do],[data-open],[data-page],[data-set],[data-wall],[data-mail],[data-mark],[data-edit],[data-add],[data-site],[data-min],[data-rest]');
  if (!b) return;
  const d = b.dataset;
  e.preventDefault();
  if (d.do) { const [a, x] = d.do.split(':'); if (a === 'page') ask({ do: 'go', url: 'https://quiet.owl/' + x }); else if (a === 'on') ask({ do: 'set', key: x, value: x === 'finger' ? 1 : true }); else ask({ do: d.do, url: d.url, item: d.item, q }); }
  else if (d.open) ask({ do: 'open', url: d.open, ...(fresh ? { new: '1' } : {}) });
  else if (d.page) ask({ do: 'go', url: 'https://quiet.owl/' + d.page });
  else if (d.set) ask({ do: 'set', key: d.set, value: b.getAttribute('aria-checked') !== 'true' });
  else if ('wall' in d) ask({ do: 'wall', id: d.wall });
  else if (d.mail) ask({ do: 'mail', subject: d.mail });
  else if (d.mark) { const r = S.rows.find((x) => x.url === d.mark); form('Edit bookmark', [['name', 'Name', r.bare ? '' : r.title, 'Empty: only the icon on the bar'], ['address', 'Address', r.url], ['folder', 'Folder', r.folder, 'None']], 'Save', (o) => ask({ do: 'mark.save', url: r.url, ...o })); }
  else if ('min' in d) { if (d.min) ask({ do: 'focus.start', value: d.min }); else form('Focus for', [['value', 'Minutes, up to 240', String(S.min)]], 'Start', (o) => { const v = parseInt(o.value, 10); if (v > 0) ask({ do: 'focus.start', value: String(v) }); }); }
  else if ('rest' in d) form('Add a site to rest', [['address', 'Address', '', 'example.com']], 'Add', (o) => ask({ do: 'focus.add', ...o }));
  else if ('edit' in d) { editing = !editing; draw(); }
  else if ('add' in d) form('Add a site', [['address', 'Address', '', 'example.com'], ['name', 'Name', '', 'Optional']], 'Add', (o) => ask({ do: 'site.save', ...o }));
  else if (d.site) { const s = S.sites.find((x) => x.url === d.site); if (!editing) OWL.tilt(); if (editing) form('Edit site', [['name', 'Name', s.title], ['address', 'Address', s.url]], 'Save', (o) => ask({ do: 'site.save', url: s.url, ...o })); else ask({ do: 'open', url: s.url, ...(fresh ? { new: '1' } : {}) }); }
};
box.addEventListener('click', (e) => press(e, e.ctrlKey));
box.addEventListener('auxclick', (e) => { if (e.button === 1) press(e, true); });
setInterval(() => { const c = box.querySelector('[data-end]'); if (c) c.textContent = clock(Math.ceil((c.dataset.end - Date.now()) / 1000)); }, 250);
let held = null;
box.addEventListener('dragstart', (e) => { held = editing && e.target.closest('[data-site]'); if (held) { e.dataTransfer.effectAllowed = 'move'; setTimeout(() => held && held.classList.add('held')); } else e.preventDefault(); });
box.addEventListener('dragover', (e) => { const o = e.target.closest('[data-site]'); if (!held) return; e.preventDefault(); if (o && o !== held) { const r = o.getBoundingClientRect(); o[e.clientX < r.left + r.width / 2 ? 'before' : 'after'](held); } });
box.addEventListener('dragend', () => { if (!held) return; held.classList.remove('held'); held = null; const urls = [...box.querySelectorAll('[data-site]')].map((x) => x.dataset.site); S.sites.sort((a, b) => urls.indexOf(a.url) - urls.indexOf(b.url)); ask({ do: 'site.order', urls }); });

/* what the home page shows, without the parts the owl tells by itself */
const plain = (s) => JSON.stringify({ ...s, caught: 0, focus: 0 });
/* turns a site's own icon into a plain 128 pixel PNG for the app */
const sharpen = (site) => { const i = new Image(), no = () => ask({ do: 'icon', site }); i.onerror = no; i.onload = () => { try { const c = document.createElement('canvas'); c.width = c.height = 128; const g = c.getContext('2d'), a = i.naturalWidth || 128, b = i.naturalHeight || 128, k = 128 / Math.max(a, b); if (a < 48) return no(); g.imageSmoothingQuality = 'high'; g.drawImage(i, (128 - a * k) / 2, (128 - b * k) / 2, a * k, b * k); ask({ do: 'icon', site, png: c.toDataURL('image/png') }); } catch (e) { no(); } }; i.src = '/icon/raw/' + site; };
if (W) { W.addEventListener('message', (e) => { if (e.data && e.data.page === 'again') ask({ do: 'load', q }); else if (e.data && e.data.page === 'owl') { if (S) S.focus = e.data.end; OWL.rest(e.data.end); } else if (e.data && e.data.page === 'icon') sharpen(e.data.site); else if (e.data && VIEW[e.data.page]) { const same = S && !editing && S.page === 'home' && plain(S) === plain(e.data); S = e.data; if (same) OWL.news(S); else draw(); } }); ask({ do: 'load' }); addEventListener('focus', () => { if (S && !document.querySelector('dialog') && !(document.activeElement && document.activeElement.matches('input'))) ask({ do: 'load', q }); }); }
