// Hero banner: kinetic wordmark, Y/2/P dot-matrix counter, typewriter and live waveforms.
import { Svg, F, C, RELEASE, frame, kicker, dotMatrix, windowKeyframes, smooth, r1, pct, EASE_OUT } from '../kit.mjs';

export function hero() {
  const W = 1200;
  const H = 640;
  const doc = new Svg(W, H, {
    title: 'Alpha: two people, one pulse',
    label: 'Alpha, couple fitness for Android. Two people, one pulse: steps, heart rate and active minutes, shared live with your partner.',
  });
  const fr = frame(doc, { rx: 32 });
  const X = 72;

  doc.style(
    `@keyframes fade{from{opacity:0}}`,
    `@keyframes rise{from{opacity:0;transform:translateY(18px)}}`,
    `.fade{animation:fade 1s ${EASE_OUT} both}`,
    `.rise{animation:rise 1.1s ${EASE_OUT} both}`,
  );
  const wrap = (cls, delay, inner, extra = '') => `<g class="${cls}" style="animation-delay:${delay}s"${extra}>${inner}</g>`;

  // ---- top bar -----------------------------------------------------------------
  doc.add(wrap('fade', 0.05, kicker(doc, `COUPLEFIT · ANDROID 10+ · v${RELEASE.version}`, { x: X, y: 84 })));
  doc.style(
    '@keyframes live{0%,100%{opacity:1}50%{opacity:.25}}',
    '.live{animation:live 1.6s ease-in-out infinite}',
  );
  const liveW = doc.measure(F.mono, 'LIVE', 14, 0.16);
  doc.add(
    wrap('fade', 0.15,
      `<circle class="live" cx="${r1(1128 - liveW - 16)}" cy="79" r="5" fill="${C.pink}"/>` +
      doc.text(F.mono, 'LIVE', { x: 1128, y: 84, size: 14, fill: C.mute, anchor: 'end', tracking: 0.16 })),
  );

  // ---- wordmark: letters rise out of a baseline mask, then a lime heartbeat ------
  const size = 228;
  const track = -0.055;
  const base = 300;
  const word = F.display.layout('alpha', { size, tracking: track });
  const upm = F.display.upm;
  doc.style(
    `@keyframes ltr{from{transform:translateY(${Math.round(1.15 * upm)}px)}}`,
    `.ltr{animation:ltr 1.3s ${EASE_OUT} both}`,
  );
  const clip = doc.uid('c');
  doc.def(`<clipPath id="${clip}"><rect x="${X - 24}" y="${r1(base - size * 0.95)}" width="${r1(word.width + 140)}" height="${r1(size * 1.25)}"/></clipPath>`);
  doc.add(
    `<g clip-path="url(#${clip})">` +
      doc.text(F.display, 'alpha', {
        x: X, y: base, size, tracking: track, fill: C.cream,
        each: (i) => ({ cls: 'ltr', style: `animation-delay:${(0.12 + i * 0.075).toFixed(3)}s` }),
      }) +
      '</g>',
  );
  const dotR = size * 0.07;
  const dotX = X + word.width + size * 0.045 + dotR;
  const dotY = base - dotR;
  const halo = doc.uid('h');
  doc.def(`<radialGradient id="${halo}"><stop offset="0" stop-color="${C.lime}" stop-opacity=".55"/><stop offset="1" stop-color="${C.lime}" stop-opacity="0"/></radialGradient>`);
  doc.style(
    '@keyframes beat{0%,46%,100%{transform:scale(1)}8%{transform:scale(1.3)}17%{transform:scale(1)}26%{transform:scale(1.16)}}',
    '@keyframes haloBeat{0%,46%,100%{opacity:.35;transform:scale(.8)}8%{opacity:1;transform:scale(1.15)}26%{opacity:.8;transform:scale(1)}}',
    `@keyframes pop{from{transform:scale(0)}}`,
    `.pop{animation:pop .8s ${EASE_OUT} .7s both;transform-box:fill-box;transform-origin:center}`,
    '.beat{animation:beat 1.4s ease-in-out 1.5s infinite;transform-box:fill-box;transform-origin:center}',
    '.halo{animation:haloBeat 1.4s ease-in-out 1.5s infinite;transform-box:fill-box;transform-origin:center}',
  );
  doc.add(
    `<g class="pop"><circle class="halo" cx="${r1(dotX)}" cy="${r1(dotY)}" r="${r1(dotR * 3.2)}" fill="url(#${halo})"/>` +
    `<circle class="beat" cx="${r1(dotX)}" cy="${r1(dotY)}" r="${r1(dotR)}" fill="${C.lime}"/></g>`,
  );

  // ---- tagline + body --------------------------------------------------------------
  const tag = doc.runs(
    [
      { font: F.text, str: 'Two people.', size: 42, fill: C.mute, tracking: -0.02 },
      { font: F.serif, str: 'One pulse.', size: 46, fill: C.cream },
    ],
    { x: X, y: 392, gap: 14 },
  );
  doc.add(wrap('rise', 0.55, tag.svg));
  doc.add(
    wrap('rise', 0.72,
      doc.text(F.text, 'Steps, heart rate and active minutes,', { x: X, y: 440, size: 22, fill: C.soft, tracking: -0.01 }) +
      doc.text(F.text, 'shared live with your partner.', { x: X, y: 471, size: 22, fill: C.soft, tracking: -0.01 })),
  );

  // ---- typewriter --------------------------------------------------------------------
  const lines = [
    'close your day together.',
    'pair by code, QR or an NFC tap.',
    'offline-first. read-only health.',
    'one swipe to cheer them on.',
  ];
  const TT = 18;
  const per = TT / lines.length;
  const cps = 0.045;
  const lead = 0.35;
  const tSize = 19;
  const cw = (F.mono.advance(F.mono.glyph(97)) / F.mono.upm) * tSize;
  const ty = 533;
  const tx = X + 24;
  let tw = wrap('fade', 0.9, doc.text(F.mono, '>', { x: X, y: ty, size: tSize, fill: C.lime }));
  lines.forEach((line, k) => {
    const t0 = k * per + lead;
    const tEnd = (k + 1) * per - 0.05;
    doc.style(
      `@keyframes tc${k}{0%,${pct(t0 - 0.002, TT)}{opacity:0}${pct(t0, TT)},${pct(tEnd, TT)}{opacity:1}${pct(tEnd + 0.002, TT)},100%{opacity:0}}`,
      windowKeyframes(`tl${k}`, TT, k * per, (k + 1) * per - 0.2, { opacity: 1 }, { opacity: 0 }, 0.3),
      `.tl${k}{animation:tl${k} ${TT}s linear infinite}`,
    );
    const text = doc.text(F.mono, line, {
      x: tx, y: ty, size: tSize, fill: C.cream,
      each: (i) => ({ style: `animation:tc${k} ${TT}s linear ${(i * cps).toFixed(3)}s infinite` }),
    });
    tw += `<g class="tl${k}"${k ? ' opacity="0"' : ''}>${text}</g>`;
  });
  // Caret: discrete jumps after each typed character (steps(1,end) between keyframes).
  const caretBase = lines[0].length * cw;
  const frames = [];
  lines.forEach((line, k) => {
    const t0 = k * per + lead;
    frames.push([k * per, 0]);
    for (let i = 0; i < line.length; i++) frames.push([t0 + i * cps, (i + 1) * cw]);
  });
  frames.push([TT, 0]);
  const kf = frames.map(([t, x]) => `${pct(t, TT)}{transform:translateX(${r1(x - caretBase)}px)}`).join('');
  doc.style(
    `@keyframes caret{${kf}}`,
    `.caret{animation:caret ${TT}s steps(1,end) infinite}`,
    '@keyframes blink{0%,55%{opacity:1}56%,100%{opacity:0}}',
    '.blink{animation:blink 1s linear infinite}',
  );
  tw += `<g class="blink"><rect class="caret" x="${r1(tx + caretBase + 2)}" y="${ty - 17}" width="10" height="22" rx="1.5" fill="${C.lime}"/></g>`;
  doc.add(tw);

  // ---- right column: Y / 2 / P chips drive the dot-matrix counter -------------------
  const RC = 964;
  const TM = 9;
  const modes = [
    { key: '2', chipX: RC, label: 'TOGETHER · TODAY', num: '7,420', cap: 'combined steps' },
    { key: 'Y', chipX: RC - 66, label: 'YOU · TODAY', num: '3,980', cap: 'your steps' },
    { key: 'P', chipX: RC + 66, label: 'PARTNER · TODAY', num: '3,440', cap: 'your partner’s steps' },
  ];
  let right = '';
  modes.forEach((m, k) => {
    const a = k * 3;
    const b = a + 3;
    doc.style(
      windowKeyframes(`chip${k}`, TM, a, b, { fill: C.cream }, { fill: C.ink3 }, 0.35),
      windowKeyframes(`chipT${k}`, TM, a, b, { fill: C.ink }, { fill: C.mute }, 0.35),
      windowKeyframes(`mode${k}`, TM, a, b, { opacity: 1 }, { opacity: 0 }, 0.35),
      `.chip${k}{animation:chip${k} ${TM}s linear infinite}`,
      `.chipT${k}{animation:chipT${k} ${TM}s linear infinite}`,
      `.mode${k}{animation:mode${k} ${TM}s linear infinite}`,
    );
    right +=
      `<circle class="chip${k}" cx="${m.chipX}" cy="152" r="25" fill="${k ? C.ink3 : C.cream}"/>` +
      doc.text(F.display, m.key, { x: m.chipX, y: 159, size: 20, anchor: 'middle', fill: k ? C.mute : C.ink, cls: `chipT${k}` });
    const hidden = k ? ' opacity="0"' : '';
    right += `<g class="mode${k}"${hidden}>${doc.text(F.mono, m.label, { x: RC, y: 216, size: 13, fill: C.mute, anchor: 'middle', tracking: 0.18 })}</g>`;
    right += `<g class="mode${k}"${hidden}>${doc.text(F.text, m.cap, { x: RC, y: 362, size: 18, fill: C.soft, anchor: 'middle' })}</g>`;
    const pitch = 12.5;
    const dm = dotMatrix(m.num, {
      x: RC - (26 * pitch) / 2, y: 238, pitch, r: 4.1, fill: C.cream, off: k === 0, offOpacity: 0.09,
      colClass: () => `mode${k}`,
      colStyle: (col) => `animation-delay:${(col * 0.022).toFixed(3)}s${k ? ';opacity:0' : ''}`,
    });
    right += dm.svg;
  });
  doc.add(wrap('fade', 0.45, right));

  // ---- couple pace -------------------------------------------------------------------------
  const px0 = 812;
  const px1 = 1116;
  const today = px0 + 0.74 * (px1 - px0);
  const yest = px0 + 0.62 * (px1 - px0);
  const todayLen = today - px0;
  doc.style(
    `@keyframes pace{from{stroke-dashoffset:${r1(todayLen)}}}`,
    `.pace{stroke-dasharray:${r1(todayLen)};animation:pace 1.6s ${EASE_OUT} 1.1s both}`,
    `@keyframes head{from{transform:translateX(${r1(-todayLen)}px)}}`,
    `.head{animation:head 1.6s ${EASE_OUT} 1.1s both}`,
  );
  const legendW = doc.measure(F.mono, 'YESTERDAY', 12, 0.14);
  doc.add(
    wrap('fade', 0.9,
      doc.text(F.mono, 'COUPLE PACE', { x: px0, y: 410, size: 13, fill: C.mute, tracking: 0.18 }) +
      doc.text(F.mono, 'YESTERDAY', { x: px1, y: 410, size: 12, fill: C.mute, anchor: 'end', tracking: 0.14 }) +
      `<rect x="${r1(px1 - legendW - 14)}" y="401" width="3" height="11" rx="1" fill="${C.soft}"/>` +
      doc.text(F.mono, 'TODAY', { x: px1 - legendW - 26, y: 410, size: 12, fill: C.lime, anchor: 'end', tracking: 0.14 }) +
      `<line x1="${px0}" y1="432" x2="${px1}" y2="432" stroke="${C.line}" stroke-width="6" stroke-linecap="round"/>` +
      `<line class="pace" x1="${px0}" y1="432" x2="${r1(today)}" y2="432" stroke="${C.lime}" stroke-width="6" stroke-linecap="round"/>` +
      `<rect x="${r1(yest - 1.5)}" y="421" width="3" height="22" rx="1.5" fill="${C.soft}"/>` +
      `<g class="head"><circle class="halo" cx="${r1(today)}" cy="432" r="22" fill="url(#${halo})"/><circle cx="${r1(today)}" cy="432" r="7.5" fill="${C.lime}"/></g>`),
  );

  // ---- sync status -----------------------------------------------------------------------------
  doc.style(
    '@keyframes spin{to{transform:rotate(360deg)}}',
    '.spin{animation:spin 2.8s linear infinite;transform-box:fill-box;transform-origin:center}',
  );
  const syncText = 'SYNCED · JUST NOW';
  const sw = doc.measure(F.mono, syncText, 13, 0.16);
  const ix = 1128 - sw - 22;
  const arrows =
    `<g class="spin" fill="none" stroke="${C.lime}" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">` +
    `<path d="M${ix - 8} ${ty - 9}a9 9 0 0 1 15 -2"/><path d="M${ix + 8} ${ty + 1}a9 9 0 0 1 -15 2"/>` +
    `<path d="M${ix + 7} ${ty - 15}v5h-5"/><path d="M${ix - 7} ${ty + 7}v-5h5"/></g>`;
  doc.add(wrap('fade', 1.2, arrows + doc.text(F.mono, syncText, { x: 1128, y: ty, size: 13, fill: C.mute, anchor: 'end', tracking: 0.16 })));

  // ---- live waveforms: you (lime) and your partner (pink) ------------------------------------
  const P = 600;
  const TW = 14;
  const wave = (base, terms) => (x) => base + terms.reduce((s, [n, a, ph]) => s + a * Math.sin((2 * Math.PI * n * x) / P + ph), 0);
  const you = wave(598, [[1, 13, 0.2], [3, 7, 1.1], [7, 3, 2.3]]);
  const partner = wave(603, [[1, 11, 1.6], [2, 8, 0.4], [5, 4, 2.9]]);
  const pts = (f) => Array.from({ length: 1800 / 20 + 1 }, (_, i) => [i * 20, f(i * 20)]);
  const fadeId = doc.uid('f');
  const maskId = doc.uid('m');
  const fillId = doc.uid('w');
  doc.def(
    `<linearGradient id="${fadeId}" x1="0" x2="1"><stop offset="0" stop-color="#fff" stop-opacity="0"/><stop offset=".12" stop-color="#fff"/><stop offset=".88" stop-color="#fff"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient>`,
    `<mask id="${maskId}"><rect y="540" width="${W}" height="${H - 540}" fill="url(#${fadeId})"/></mask>`,
    `<linearGradient id="${fillId}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${C.lime}" stop-opacity=".18"/><stop offset="1" stop-color="${C.lime}" stop-opacity="0"/></linearGradient>`,
  );
  doc.style(`@keyframes scroll{to{transform:translateX(-${P}px)}}`, `.scroll{animation:scroll ${TW}s linear infinite}`);
  const youD = smooth(pts(you));
  const partD = smooth(pts(partner));
  let band =
    `<g class="scroll"><path d="${youD}L1800 ${H}L0 ${H}Z" fill="url(#${fillId})"/>` +
    `<path d="${partD}" fill="none" stroke="${C.pink}" stroke-width="2.5" stroke-linecap="round"/>` +
    `<path d="${youD}" fill="none" stroke="${C.lime}" stroke-width="2.5" stroke-linecap="round"/></g>`;
  // "Now" marker: dots ride the exact wave height at x = 960 while the waves scroll past.
  const NX = 960;
  const ride = (name, f) => {
    const kf2 = Array.from({ length: 41 }, (_, i) => {
      const t = i / 40;
      return `${r1(t * 100)}%{transform:translate(${NX}px,${r1(f(NX + P * t))}px)}`;
    }).join('');
    doc.style(`@keyframes ${name}{${kf2}}`, `.${name}{animation:${name} ${TW}s linear infinite}`);
  };
  ride('rideY', you);
  ride('rideP', partner);
  band +=
    `<line x1="${NX}" y1="552" x2="${NX}" y2="${H - 8}" stroke="${C.cream}" stroke-opacity=".18" stroke-dasharray="2 5"/>` +
    `<g class="rideP" transform="translate(${NX} ${r1(partner(NX))})"><circle r="10" fill="${C.pink}" opacity=".25"/><circle r="4.5" fill="${C.pink}"/></g>` +
    `<g class="rideY" transform="translate(${NX} ${r1(you(NX))})"><circle r="10" fill="${C.lime}" opacity=".25"/><circle r="4.5" fill="${C.lime}"/></g>`;
  doc.add(`<g clip-path="url(#${fr.clip})"><g mask="url(#${maskId})">${band}</g></g>`);

  doc.add(fr.border);
  return doc;
}
