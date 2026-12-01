// Pairing in three acts: invite link, QR scan and NFC tap. In each act the code crosses from
// the inviter's phone to the partner's, the six digits land, the server checks them and both
// phones read "Paired". Frame 0 is the end of the last act, so the first paint is complete,
// and the static (reduced-motion) state is that same finished NFC pairing.
import { Svg, F, C, frame, kicker, dotMatrix, litDots, heart, check, windowKeyframes, windowsKeyframes, trackKeyframes, r1, EASE_IN_OUT } from '../kit.mjs';

const CODE = '709967';
const ACT = 5.5;
const MODES = [
  { key: 'LINK', status: 'OPENED FROM INVITE LINK', row: 'Open invite link' },
  { key: 'QR', status: 'SCANNED FROM QR CODE', row: 'Scan QR code' },
  { key: 'NFC', status: 'RECEIVED BY NFC TAP', row: 'Tap phones (NFC)' },
];

/** 21×21 QR-style matrix: real finder and timing patterns, seeded filler (not a scannable code). */
function qrMatrix(n = 21, seed = 7) {
  const m = Array.from({ length: n }, () => Array(n).fill(0));
  const fixed = Array.from({ length: n }, () => Array(n).fill(false));
  const finder = (r0, c0) => {
    for (let r = -1; r <= 7; r++) {
      for (let c = -1; c <= 7; c++) {
        const rr = r0 + r;
        const cc = c0 + c;
        if (rr < 0 || cc < 0 || rr >= n || cc >= n) continue;
        fixed[rr][cc] = true;
        const inside = r >= 0 && r <= 6 && c >= 0 && c <= 6;
        const ring = r === 0 || r === 6 || c === 0 || c === 6;
        const core = r >= 2 && r <= 4 && c >= 2 && c <= 4;
        m[rr][cc] = inside && (ring || core) ? 1 : 0;
      }
    }
  };
  finder(0, 0);
  finder(0, n - 7);
  finder(n - 7, 0);
  for (let i = 8; i < n - 8; i++) {
    m[6][i] = m[i][6] = i % 2 === 0 ? 1 : 0;
    fixed[6][i] = fixed[i][6] = true;
  }
  let s = seed;
  const rnd = () => (s = (s * 9301 + 49297) % 233280) / 233280;
  for (let r = 0; r < n; r++) for (let c = 0; c < n; c++) if (!fixed[r][c]) m[r][c] = rnd() < 0.5 ? 1 : 0;
  return m;
}

/** Dark modules as one path, merged into horizontal runs (rows overlap a hair to avoid seams). */
function qrPath(m, x, y, mod) {
  let d = '';
  m.forEach((row, r) => {
    for (let c = 0; c < row.length; c++) {
      if (!row[c]) continue;
      let e = c;
      while (e < row.length && row[e]) e++;
      d += `M${r1(x + c * mod)} ${r1(y + r * mod)}h${r1((e - c) * mod)}v${r1(mod + 0.3)}h${r1(-(e - c) * mod)}z`;
      c = e;
    }
  });
  return d;
}

export function pairing() {
  const W = 1200;
  const H = 540;
  const T = ACT * MODES.length;
  const A = (k) => k * ACT + 0.6; // start of act k; acts wrap, so frame 0 sits at the end of the last
  const doc = new Svg(W, H, {
    title: 'Pair in seconds',
    label:
      'Pairing: the inviter shares a 6-digit code by invite link, QR scan or NFC tap. The partner’s phone fills in the code, ' +
      'the server checks it in one atomic transaction, and both phones read Paired. Codes expire after 24 hours and a couple has at most 2 members.',
  });
  const fr = frame(doc, { rx: 28 });
  const anim = (name, kf, extra = '') => {
    doc.style(kf, `.${name}{animation:${name} ${T}s linear infinite${extra ? ';' + extra : ''}}`);
    return name;
  };
  const center = 'transform-box:fill-box;transform-origin:center';
  doc.add(kicker(doc, 'PAIRING', { x: 56, y: 64 }));
  doc.add(doc.text(F.serif, 'Codes live 24 hours. Two people per couple.', { x: 1144, y: 66, size: 21, fill: C.soft, anchor: 'end' }));

  const L = { x: 112, y: 100, w: 252, h: 408 };
  const R = { x: 836, y: 100, w: 252, h: 408 };
  const lcx = L.x + L.w / 2;
  const rcx = R.x + R.w / 2;
  const phone = ({ x, y, w, h }) =>
    `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="40" fill="${C.ink2}" stroke="${C.cream}" stroke-opacity=".16" stroke-width="2"/>` +
    `<rect x="${x + 9}" y="${y + 9}" width="${w - 18}" height="${h - 18}" rx="31" fill="${C.ink}"/>` +
    `<rect x="${r1(x + w / 2 - 36)}" y="${y + 21}" width="72" height="18" rx="9" fill="${C.ink2}"/>`;
  const done = MODES.map((_, k) => [A(k) + 3.85, A(k) + ACT]); // "Paired" showing
  const before = MODES.map((_, k) => [A(k), A(k) + 3.85]);
  anim('paired', windowsKeyframes('paired', T, done, { opacity: 1 }, { opacity: 0 }, 0.3));
  anim('unpaired', windowsKeyframes('unpaired', T, before, { opacity: 1 }, { opacity: 0 }, 0.3));
  const pill = (cx, y, label, { fill, text, icon = '' }) => {
    const tw = doc.measure(F.display, label, 15, -0.01);
    const w = tw + (icon ? 52 : 40);
    const x = cx - w / 2;
    return (
      `<rect x="${r1(x)}" y="${y}" width="${r1(w)}" height="34" rx="17" fill="${fill}"/>` +
      (icon ? `<path d="${heart(x + 24, y + 17.5, 15)}" fill="${text}"/>` : '') +
      doc.text(F.display, label, { x: x + (icon ? 36 : 20), y: y + 22.5, size: 15, fill: text, tracking: -0.01 })
    );
  };
  const pairedPill = (cx) => `<g class="paired">${pill(cx, 440, 'Paired', { fill: C.lime, text: C.ink, icon: true })}</g>`;

  // ---- left phone: the inviter's code and QR -----------------------------------------------------
  anim('nudgeL', windowKeyframes('nudgeL', T, A(2) + 0.15, A(2) + 1.9, { tx: 18 }, { tx: 0 }, 0.5));
  anim('nudgeR', windowKeyframes('nudgeR', T, A(2) + 0.15, A(2) + 1.9, { tx: -18 }, { tx: 0 }, 0.5));
  let left = phone(L);
  left += doc.text(F.mono, 'INVITE · STEP 1', { x: lcx, y: 162, size: 10.5, fill: C.lime, anchor: 'middle', tracking: 0.18 });
  left += doc.text(F.display, 'Your invite code', { x: lcx, y: 188, size: 20, fill: C.cream, anchor: 'middle', tracking: -0.01 });
  const cp = 5.2;
  left += dotMatrix('709 967', { x: lcx - (38 * cp) / 2, y: 202, pitch: cp, r: 1.85, fill: C.cream, offOpacity: 0.08 }).svg;
  const mod = 5;
  const pad = 10;
  const qs = 21 * mod + pad * 2;
  const qx = Math.round(lcx - qs / 2);
  const qy = 252;
  left +=
    `<rect x="${qx}" y="${qy}" width="${qs}" height="${qs}" rx="12" fill="${C.cream}"/>` +
    `<path d="${qrPath(qrMatrix(), qx + pad, qy + pad, mod)}" fill="${C.ink}"/>`;
  // QR act: a scan line sweeps the code.
  const a1 = A(1);
  const span = qs - 2 * pad - 2;
  doc.style(
    trackKeyframes('qrScan', T, [
      [0, { opacity: 0, ty: 0 }],
      [a1 + 0.1, { opacity: 0, ty: 0 }],
      [a1 + 0.3, { opacity: 1, ty: 0, ease: EASE_IN_OUT }],
      [a1 + 0.95, { opacity: 1, ty: span, ease: EASE_IN_OUT }],
      [a1 + 1.6, { opacity: 1, ty: 0 }],
      [a1 + 1.8, { opacity: 0, ty: 0 }],
      [T, { opacity: 0, ty: 0 }],
    ]),
    `.qrScan{animation:qrScan ${T}s infinite}`,
  );
  left += `<rect class="qrScan" opacity="0" x="${qx + 4}" y="${qy + pad}" width="${qs - 8}" height="2.5" rx="1.25" fill="${C.lime}"/>`;
  // Expiry: a ring that empties over each loop.
  const ttl = 'EXPIRES IN 24 H';
  const ttlW = doc.measure(F.mono, ttl, 10, 0.16);
  const tx0 = lcx - (ttlW + 21) / 2;
  doc.style('@keyframes ttl{to{stroke-dashoffset:1}}', `.ttl{stroke-dasharray:1;animation:ttl ${T}s linear infinite}`);
  left +=
    `<circle cx="${r1(tx0 + 6.5)}" cy="404" r="6.5" fill="none" stroke="${C.cream}" stroke-opacity=".15" stroke-width="2"/>` +
    `<circle class="ttl" cx="${r1(tx0 + 6.5)}" cy="404" r="6.5" fill="none" stroke="${C.lime}" stroke-width="2" pathLength="1" transform="rotate(-90 ${r1(tx0 + 6.5)} 404)"/>` +
    doc.text(F.mono, ttl, { x: tx0 + 21, y: 408, size: 10, fill: C.mute, tracking: 0.16 });
  left += `<g class="unpaired" opacity="0">${pill(lcx, 440, 'Share invite', { fill: C.cream, text: C.ink })}</g>` + pairedPill(lcx);
  doc.add(`<g class="nudgeL">${left}</g>`);

  // ---- right phone: the partner's six slots ------------------------------------------------------------
  let right = phone(R);
  right += doc.text(F.mono, 'JOIN · STEP 2', { x: rcx, y: 162, size: 10.5, fill: C.lime, anchor: 'middle', tracking: 0.18 });
  right += doc.text(F.display, 'Enter the code', { x: rcx, y: 188, size: 20, fill: C.cream, anchor: 'middle', tracking: -0.01 });
  const sw = 30;
  const sh = 42;
  const sx0 = rcx - (6 * sw + 5 * 6) / 2;
  const sy = 204;
  const dp = 4.2;
  [...CODE].forEach((digit, i) => {
    const x = sx0 + i * (sw + 6);
    right += `<rect x="${r1(x)}" y="${sy}" width="${sw}" height="${sh}" rx="8" fill="${C.ink2}" stroke="${C.cream}" stroke-opacity=".12"/>`;
    const wins = MODES.map((_, k) => [A(k) + 2.0 + i * 0.18, A(k) + ACT]);
    anim(`dg${i}`, windowsKeyframes(`dg${i}`, T, wins, { opacity: 1, ty: 0 }, { opacity: 0, ty: -7 }, 0.2));
    const dots = litDots(digit).map(({ c, r }) => `<circle cx="${r1(x + 4.5 + c * dp + dp / 2)}" cy="${r1(sy + 6.3 + r * dp + dp / 2)}" r="1.55"/>`).join('');
    right += `<g class="dg${i}" fill="${C.lime}">${dots}</g>`;
  });
  // Status line under the slots: waiting, then how the code arrived.
  anim('stW', windowsKeyframes('stW', T, MODES.map((_, k) => [A(k), A(k) + 1.95]), { opacity: 1 }, { opacity: 0 }, 0.25));
  right += `<g class="stW" opacity="0">${doc.text(F.mono, 'WAITING FOR A CODE…', { x: rcx, y: 274, size: 10.5, fill: C.mute, anchor: 'middle', tracking: 0.16 })}</g>`;
  MODES.forEach((m, k) => {
    anim(`st${k}`, windowKeyframes(`st${k}`, T, A(k) + 1.95, A(k) + ACT, { opacity: 1 }, { opacity: 0 }, 0.25));
    right += `<g class="st${k}"${k === 2 ? '' : ' opacity="0"'}>${doc.text(F.mono, m.status, { x: rcx, y: 274, size: 10.5, fill: C.lime, anchor: 'middle', tracking: 0.16 })}</g>`;
  });
  // The three ways in, with the current one outlined.
  const icons = [
    (x, y) => `<g transform="rotate(-45 ${x} ${y})"><rect x="${x - 8}" y="${y - 3.5}" width="9" height="7" rx="3.5"/><rect x="${x - 1}" y="${y - 3.5}" width="9" height="7" rx="3.5"/></g>`,
    (x, y) => `<rect x="${x - 6}" y="${y - 6}" width="5" height="5" rx="1"/><rect x="${x + 1}" y="${y - 6}" width="5" height="5" rx="1"/><rect x="${x - 6}" y="${y + 1}" width="5" height="5" rx="1"/><path d="M${x + 2} ${y + 2}h3v3"/>`,
    (x, y) => `<path d="M${x - 3} ${y - 5}a7 7 0 0 1 0 10M${x + 1} ${y - 8}a11 11 0 0 1 0 16M${x - 7} ${y - 2}a3 3 0 0 1 0 4"/>`,
  ];
  MODES.forEach((m, k) => {
    const y = 290 + k * 38;
    const x = rcx - 103;
    anim(`row${k}`, windowKeyframes(`row${k}`, T, A(k), A(k) + ACT, { opacity: 1 }, { opacity: 0 }, 0.3));
    right +=
      `<rect x="${x}" y="${y}" width="206" height="30" rx="10" fill="${C.ink2}" stroke="${C.cream}" stroke-opacity=".08"/>` +
      `<rect class="row${k}"${k === 2 ? '' : ' opacity="0"'} x="${x}" y="${y}" width="206" height="30" rx="10" fill="${C.lime}" fill-opacity=".1" stroke="${C.lime}" stroke-width="1.5"/>` +
      `<g fill="none" stroke="${C.lime}" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">${icons[k](x + 18, y + 15)}</g>` +
      doc.text(F.text, m.row, { x: x + 36, y: y + 20, size: 13.5, fill: C.cream });
  });
  right += `<g class="unpaired" opacity="0">${pill(rcx, 440, 'Join', { fill: C.ink3, text: C.mute })}</g>` + pairedPill(rcx);
  doc.add(`<g class="nudgeR">${right}</g>`);

  // ---- middle: which way the code travels -----------------------------------------------------------------
  const chipW = MODES.map((m) => doc.measure(F.mono, m.key, 12, 0.18) + 30);
  let cx = 600 - (chipW.reduce((a, b) => a + b, 0) + 10 * (MODES.length - 1)) / 2;
  MODES.forEach((m, k) => {
    anim(`chB${k}`, windowKeyframes(`chB${k}`, T, A(k), A(k) + ACT, { fill: C.cream }, { fill: C.ink3 }, 0.35));
    anim(`chT${k}`, windowKeyframes(`chT${k}`, T, A(k), A(k) + ACT, { fill: C.ink }, { fill: C.mute }, 0.35));
    const on = k === 2;
    doc.add(
      `<rect class="chB${k}" x="${r1(cx)}" y="104" width="${r1(chipW[k])}" height="30" rx="15" fill="${on ? C.cream : C.ink3}"/>`,
      doc.text(F.mono, m.key, { x: cx + chipW[k] / 2, y: 124, size: 12, fill: on ? C.ink : C.mute, anchor: 'middle', tracking: 0.18, cls: `chT${k}` }),
    );
    cx += chipW[k] + 10;
  });
  doc.add(doc.text(F.serif, 'one code, three ways to send it', { x: 600, y: 166, size: 17, fill: C.mute, anchor: 'middle' }));

  // LINK: the invite link travels across as a pill.
  const a0 = A(0);
  const linkText = 'couplefit.app/invite/709967';
  const lw = doc.measure(F.mono, linkText, 12.5, 0.02) + 46;
  const lx0 = L.x + L.w + 12;
  const travel = R.x - 12 - lw - lx0;
  doc.style(
    trackKeyframes('link', T, [
      [0, { opacity: 0, tx: 0 }],
      [a0 + 0.05, { opacity: 0, tx: 0 }],
      [a0 + 0.3, { opacity: 1, tx: 0, ease: EASE_IN_OUT }],
      [a0 + 1.5, { opacity: 1, tx: travel }],
      [a0 + 1.8, { opacity: 0, tx: travel }],
      [T, { opacity: 0, tx: travel }],
    ]),
    `.link{animation:link ${T}s infinite}`,
  );
  anim('route', windowKeyframes('route', T, a0, a0 + 1.9, { opacity: 1 }, { opacity: 0 }, 0.4));
  doc.add(
    `<line class="route" opacity="0" x1="${lx0}" y1="246" x2="${R.x - 12}" y2="246" stroke="${C.lime}" stroke-opacity=".5" stroke-dasharray="2 6"/>`,
    `<g class="link" opacity="0"><rect x="${lx0}" y="229" width="${r1(lw)}" height="34" rx="17" fill="${C.ink3}" stroke="${C.lime}" stroke-opacity=".6"/>` +
      `<g fill="none" stroke="${C.lime}" stroke-width="1.6">${icons[0](lx0 + 21, 246)}</g>` +
      doc.text(F.mono, linkText, { x: lx0 + 36, y: 250.5, size: 12.5, fill: C.cream, tracking: 0.02 }) +
      '</g>',
  );

  // QR: the partner's camera reads the inviter's code.
  const beam = doc.uid('b');
  doc.def(`<linearGradient id="${beam}" x1="1" x2="0"><stop offset="0" stop-color="${C.lime}" stop-opacity=".32"/><stop offset="1" stop-color="${C.lime}" stop-opacity=".04"/></linearGradient>`);
  anim('beam', windowKeyframes('beam', T, a1 + 0.1, a1 + 1.8, { opacity: 1 }, { opacity: 0 }, 0.4));
  doc.add(`<path class="beam" opacity="0" d="M${R.x + 9} 312L${qx + qs} ${qy + 6}V${qy + qs - 6}Z" fill="url(#${beam})"/>`);

  // NFC: the phones lean in and ripples pass between them.
  const a2 = A(2);
  anim('nfc', windowKeyframes('nfc', T, a2 + 0.2, a2 + 1.9, { opacity: 1 }, { opacity: 0 }, 0.4));
  doc.style('@keyframes ripple{0%{opacity:0}25%{opacity:1}100%{opacity:0}}', '.ripple{animation:ripple 1.1s ease-out infinite}');
  let waves = '';
  const ly = 300;
  const lEdge = L.x + L.w + 18;
  const rEdge = R.x - 18;
  [16, 32, 48, 64].forEach((rad, i) => {
    const delay = `animation-delay:${(i * 0.16).toFixed(2)}s`;
    waves +=
      `<path class="ripple" style="${delay}" d="M${lEdge + rad * 0.45} ${ly - rad}a${rad} ${rad} 0 0 1 0 ${rad * 2}" stroke="${C.lime}"/>` +
      `<path class="ripple" style="${delay}" d="M${rEdge - rad * 0.45} ${ly - rad}a${rad} ${rad} 0 0 0 0 ${rad * 2}" stroke="${C.pink}"/>`;
  });
  doc.add(
    `<g class="nfc" opacity="0" fill="none" stroke-width="2.5" stroke-linecap="round">${waves}</g>`,
    `<g class="nfc" opacity="0">${doc.text(F.mono, 'TAP', { x: 600, y: 305, size: 13, fill: C.cream, anchor: 'middle', tracking: 0.3 })}</g>`,
  );

  // ---- the server check, then both phones are paired -------------------------------------------------------
  const S = { x: 452, y: 436, w: 296, h: 62 };
  const sy0 = S.y + S.h / 2;
  doc.add(
    `<path d="M${L.x + L.w} ${sy0}H${S.x}M${R.x} ${sy0}H${S.x + S.w}" stroke="${C.cream}" stroke-opacity=".18" stroke-dasharray="2 6"/>`,
    `<rect x="${S.x}" y="${S.y}" width="${S.w}" height="${S.h}" rx="18" fill="${C.ink2}" stroke="${C.cream}" stroke-opacity=".08"/>`,
  );
  anim('shield', windowsKeyframes('shield', T, MODES.map((_, k) => [A(k) + 3.55, A(k) + 3.95]), { scale: 1.18 }, { scale: 1 }, 0.25), center);
  const shx = S.x + 34;
  doc.add(
    `<g class="shield"><path d="M${shx} ${sy0 - 14}l12 4.5v8.5c0 8.5-5.5 13.5-12 16c-6.5-2.5-12-7.5-12-16v-8.5z" fill="${C.lime}" fill-opacity=".14" stroke="${C.lime}" stroke-width="1.8" stroke-linejoin="round"/>` +
      `<path d="${check(shx, sy0 + 0.5, 11)}" fill="none" stroke="${C.lime}" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/></g>`,
    doc.text(F.mono, 'CHECKED SERVER-SIDE', { x: S.x + 62, y: sy0 - 5, size: 10.5, fill: C.mute, tracking: 0.16 }),
    doc.text(F.text, 'One atomic transaction', { x: S.x + 62, y: sy0 + 17, size: 15, fill: C.cream }),
  );
  // A spark carries the code to the server, then the answer back to the inviter.
  const toServer = [[0, { opacity: 0, tx: 0 }]];
  const toInviter = [[0, { opacity: 0, tx: 0 }]];
  MODES.forEach((_, k) => {
    const t0 = A(k) + 3.05;
    toServer.push([t0, { opacity: 0, tx: 0 }], [t0 + 0.08, { opacity: 1, tx: 0, ease: EASE_IN_OUT }], [t0 + 0.5, { opacity: 1, tx: S.x + S.w - R.x }], [t0 + 0.6, { opacity: 0, tx: S.x + S.w - R.x }]);
    const t1 = A(k) + 3.75;
    toInviter.push([t1, { opacity: 0, tx: 0 }], [t1 + 0.08, { opacity: 1, tx: 0, ease: EASE_IN_OUT }], [t1 + 0.5, { opacity: 1, tx: L.x + L.w - S.x }], [t1 + 0.6, { opacity: 0, tx: L.x + L.w - S.x }]);
  });
  toServer.push([T, { opacity: 0, tx: 0 }]);
  toInviter.push([T, { opacity: 0, tx: 0 }]);
  doc.style(trackKeyframes('toS', T, toServer), trackKeyframes('toI', T, toInviter), `.toS{animation:toS ${T}s infinite}`, `.toI{animation:toI ${T}s infinite}`);
  doc.add(
    `<circle class="toS" opacity="0" cx="${R.x}" cy="${sy0}" r="5" fill="${C.lime}"/>`,
    `<circle class="toI" opacity="0" cx="${S.x}" cy="${sy0}" r="5" fill="${C.pink}"/>`,
  );

  doc.add(fr.border);
  return doc;
}
