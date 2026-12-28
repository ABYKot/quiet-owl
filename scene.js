/* The night train. A drawing for posters, and a moving version for the video section. */
(function () {
  var n = 0, D = '#0c171e';
  function arches(w) { var s = ''; for (var x = -160; x < w; x += 160) s += '<path d="M' + (x - 10) + ' 372q80-150 160 0" fill="none" stroke="' + D + '" stroke-width="9"/><path d="M' + (x + 140) + ' 272h20v112h-20z" fill="' + D + '"/><path d="M' + (x + 30) + ' 274v52M' + (x + 60) + ' 274v32M' + (x + 90) + ' 274v32M' + (x + 120) + ' 274v52" stroke="' + D + '" stroke-width="4"/>'; return s; }
  function hills(d, f) { return '<path d="' + d + '" fill="' + f + '"/><path transform="translate(-799)" d="' + d + '" fill="' + f + '"/>'; }
  var cars = '', lights = '', wheels = '', i;
  for (i = 0; i < 3; i++) { var cx = 434 + i * 124; cars += 'M' + cx + ' 198h112v54h-112z'; for (var k = 0; k < 4; k++) if (i !== 1 || k !== 2) lights += '<rect x="' + (cx + 12 + k * 24) + '" y="210" width="15" height="17"/>'; }
  [214, 244, 274].forEach(function (x) { wheels += wheel(x, 250, 12); }); [318, 370, 404, 456, 524, 580, 648, 704, 772].forEach(function (x) { wheels += wheel(x, 254, 8); });
  function wheel(x, y, r) { return '<g class="wh" data-c="' + x + ' ' + y + '"><circle cx="' + x + '" cy="' + y + '" r="' + r + '" fill="' + D + '"/><path d="M' + (x - r + 3) + ' ' + y + 'h' + (2 * r - 6) + '" stroke="#33505c" stroke-width="2"/></g>'; }
  function draw() {
    var a = 'g' + (++n), stars = ''; [[70, 60], [160, 110], [238, 42], [330, 92], [420, 38], [505, 118], [720, 54], [762, 132], [110, 170], [560, 30], [300, 20], [680, 150], [30, 130]].forEach(function (p, j) { stars += '<circle cx="' + p[0] + '" cy="' + p[1] + '" r="' + (1.1 + j % 3 * .3) + '"/>'; });
    var puffs = ''; for (var j = 0; j < 6; j++) puffs += '<circle class="pf" cx="' + (206 + j * 38) + '" cy="' + (176 - j * 11) + '" r="' + (12 + j * 4) + '" opacity="' + (.75 - j * .12) + '"/>';
    return '<svg viewBox="0 0 800 450" preserveAspectRatio="xMidYMid slice" aria-hidden="true"><defs><linearGradient id="' + a + 's" x2="0" y2="1"><stop class="s1" stop-color="#16293a"/><stop class="s2" offset=".55" stop-color="#35596a"/><stop class="s3" offset=".8" stop-color="#7c918b"/></linearGradient><linearGradient id="' + a + 'w" x2="0" y2="1"><stop class="w1" stop-color="#54747a"/><stop offset="1" stop-color="#152732"/></linearGradient><linearGradient id="' + a + 'b" x1="1" x2="0"><stop stop-color="#ffd98a" stop-opacity=".75"/><stop offset="1" stop-color="#ffd98a" stop-opacity="0"/></linearGradient></defs>' +
      '<rect width="800" height="450" fill="url(#' + a + 's)"/><g class="st" fill="#dfe8e2">' + stars + '</g><g class="mo" transform="translate(610 112)"><circle r="46" fill="#f1e6c6"/><circle cx="-14" cy="-10" r="8" fill="#ddd0ab"/><circle cx="14" cy="14" r="11" fill="#ddd0ab"/><circle cx="16" cy="-18" r="5" fill="#ddd0ab"/></g>' +
      '<g class="h1">' + hills('M0 262l70-46 58 30 86-78 74 62 60-34 90 70 84-52 76 44 92-66 110 70v110H0z', '#294a59') + '</g><g class="h2">' + hills('M0 300l96-34 88 26 112-44 106 46 104-30 108 34 186 2v110H0z', '#1d3744') + '</g>' +
      '<rect y="352" width="800" height="98" fill="url(#' + a + 'w)"/><g class="re" fill="#e9dcae" opacity=".5"><rect x="-39" y="372" width="78" height="3"/><rect x="-25" y="386" width="50" height="3"/><rect x="-46" y="402" width="92" height="3"/><rect x="-18" y="420" width="40" height="3"/></g>' +
      '<g class="br">' + arches(960) + '</g><path d="M0 262h800v13H0z" fill="' + D + '"/><g fill="#b9c8c4">' + puffs + '</g><g class="tr"><path d="M0 206L186 226v14L0 268z" fill="url(#' + a + 'b)"/><path d="M196 214h96v34h-96zM186 220h12v24h-12zM206 214l-6-26h22l-6 26zM240 214v-10q10-8 20 0v10zM292 192h48v56h-48zM286 186h60v8h-60zM174 262l18-18h12v18zM352 212h70v40h-70zM340 244h460v6H340z' + cars + '" fill="' + D + '"/><g fill="#ffc65c"><rect x="302" y="202" width="26" height="18"/>' + lights + '<circle cx="188" cy="232" r="6"/></g></g>' + wheels + '</svg>';
  }
  function mix(a, b, t) { var o = '#'; for (var i = 1; i < 6; i += 2) { var x = parseInt(a.substr(i, 2), 16), y = parseInt(b.substr(i, 2), 16); o += ('0' + Math.round(x + (y - x) * t).toString(16)).slice(-2); } return o; }
  var SKY = [[0, '#3b3f63', '#a8627a', '#e9a06d', '#9a7a74', .1], [.14, '#22304c', '#5b5a78', '#b98a7c', '#6f7078', .7], [.35, '#16293a', '#35596a', '#7c918b', '#54747a', 1], [.72, '#101f2e', '#2a4a5b', '#5f7d80', '#46656d', 1], [.9, '#35506a', '#8a93a0', '#e3b48c', '#8d9396', .4], [1, '#6d9bb4', '#c3cfc6', '#ffd9a0', '#a9b7ae', 0]];
  document.querySelectorAll('[data-scene]').forEach(function (el) { el.innerHTML = draw(); var q = function (s) { return el.querySelector(s); };
    var re = q('.re'); re.setAttribute('transform', 'translate(610)'); if (el.dataset.scene !== 'live') return;
    var pf = [].slice.call(el.querySelectorAll('.pf')), wh = [].slice.call(el.querySelectorAll('.wh'));
    /* dist: how far the train has gone, p: how far through the film we are */
    window.trainAt = function (dist, p) {
      var k = 0; while (k < SKY.length - 2 && p > SKY[k + 1][0]) k++; var a = SKY[k], b = SKY[k + 1], t = Math.max(0, Math.min(1, (p - a[0]) / (b[0] - a[0])));
      ['.s1', '.s2', '.s3', '.w1'].forEach(function (c, j) { q(c).setAttribute('stop-color', mix(a[j + 1], b[j + 1], t)); });
      var dark = a[5] + (b[5] - a[5]) * t; q('.st').setAttribute('opacity', dark);
      var mx = 860 - p * 860, my = 96 + Math.pow((p - .5) * 2, 2) * 150; q('.mo').setAttribute('transform', 'translate(' + mx + ' ' + my + ')'); re.setAttribute('transform', 'translate(' + mx + ')'); re.setAttribute('opacity', .5 * dark);
      q('.h1').setAttribute('transform', 'translate(' + dist * .06 % 799 + ')'); q('.h2').setAttribute('transform', 'translate(' + dist * .16 % 799 + ')'); q('.br').setAttribute('transform', 'translate(' + dist % 160 + ')');
      q('.tr').setAttribute('transform', 'translate(0 ' + (Math.sin(dist / 26) * .7) + ')');
      wh.forEach(function (w) { w.setAttribute('transform', 'rotate(' + (-dist * 3 % 360) + ' ' + w.dataset.c + ')'); });
      pf.forEach(function (c, j) { var u = ((dist / 420 + j / 6) % 1 + 1) % 1; c.setAttribute('cx', 210 + u * 330); c.setAttribute('cy', 178 - Math.sqrt(u) * 62); c.setAttribute('r', 9 + u * 26); c.setAttribute('opacity', .75 * (1 - u)); });
    };
  });
})();
