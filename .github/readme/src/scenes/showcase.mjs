// Screens tour: the four real screenshots slide through a phone frame while big type
// on the right says what each screen does. Story-style bars track the loop.
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { Svg, F, C, frame, windowKeyframes, r1, pct, EASE_IN_OUT } from '../kit.mjs';

const assets = fileURLToPath(new URL('../../', import.meta.url));

export const SHOTS = [
  { file: 'screen-today.jpg', name: 'TODAY', title: 'Today’s Pulse', lines: ['Your combined steps on a dot-matrix', 'counter, with a live waveform below.'], tags: ['Y · 2 · P TOGGLE', 'LIVE WAVEFORM'] },
  { file: 'screen-pulse.jpg', name: 'PULSE', title: 'Couple pulse', lines: ['Glass cards for together, you, partner,', 'heart rate and active minutes.'], tags: ['LIQUID GLASS', 'SLIDE TO CHEER'] },
  { file: 'screen-detail.jpg', name: 'DETAIL', title: 'Metric detail', lines: ['Seven days of you versus your partner,', 'with totals, averages and days ahead.'], tags: ['7-DAY GRAPH', 'DAY PICKER'] },
  { file: 'screen-pairing.jpg', name: 'PAIRING', title: 'Pairing', lines: ['Six digits, a QR code or an NFC tap.', 'Every code is checked on the server.'], tags: ['QR · NFC', '24 H CODES'] },
];

export function showcase() {
  const W = 1200;
  const H = 720;
  const doc = new Svg(W, H, {
    title: 'A look inside Alpha',
    label: 'Animated tour of four Alpha screens: Today’s Pulse, Couple pulse, Metric detail and Pairing.',
  });
  const fr = frame(doc, { rx: 28 });
  const T = 16;
  const per = T / SHOTS.length;
  const move = 0.7;

  // ---- phone ---------------------------------------------------------------------
  const sx = 150;
  const sy = 40;
  const sw = 288;
  const sh = 640;
  const pcx = sx + sw / 2;
  const pcy = sy + sh / 2;
  const glow = doc.uid('g');
  const glare = doc.uid('g');
  doc.def(
    `<radialGradient id="${glow}"><stop offset="0" stop-color="${C.lime}" stop-opacity=".16"/><stop offset=".6" stop-color="${C.pink}" stop-opacity=".06"/><stop offset="1" stop-color="${C.pink}" stop-opacity="0"/></radialGradient>`,
    `<linearGradient id="${glare}" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#fff" stop-opacity=".09"/><stop offset=".45" stop-color="#fff" stop-opacity="0"/></linearGradient>`,
  );
  doc.style(
    '@keyframes orbit{to{transform:rotate(360deg)}}',
    '.orbit{animation:orbit 90s linear infinite;transform-box:fill-box;transform-origin:center}',
  );
  doc.add(
    `<g clip-path="url(#${fr.clip})">` +
      `<ellipse class="glowA" cx="${pcx}" cy="${pcy}" rx="330" ry="380" fill="url(#${glow})"/>` +
      `<circle class="orbit" cx="${pcx}" cy="${pcy}" r="336" fill="none" stroke="${C.cream}" stroke-opacity=".1" stroke-dasharray="1.5 11"/>` +
      '</g>',
  );
  doc.add(
    `<rect x="${sx - 12}" y="${sy - 12}" width="${sw + 24}" height="${sh + 24}" rx="52" fill="#0A0B0B" stroke="#3A3E3C" stroke-width="1.5"/>`,
    `<rect x="${sx + sw + 12}" y="${sy + 150}" width="3" height="58" rx="1.5" fill="#2E3230"/>`,
    `<rect x="${sx + sw + 12}" y="${sy + 228}" width="3" height="94" rx="1.5" fill="#2E3230"/>`,
  );

  // Screenshots sit directly in the sliding strip; only the wrap-around frame reuses #shot0.
  let strip = '';
  SHOTS.forEach((s, i) => {
    const b64 = readFileSync(assets + s.file).toString('base64');
    strip += `<image id="shot${i}" x="${sx + i * sw}" y="${sy}" width="${sw}" height="${sh}" preserveAspectRatio="xMidYMid slice" href="data:image/jpeg;base64,${b64}"/>`;
  });
  strip += `<use href="#shot0" x="${SHOTS.length * sw}"/>`;
  const screen = doc.uid('c');
  doc.def(`<clipPath id="${screen}"><rect x="${sx}" y="${sy}" width="${sw}" height="${sh}" rx="40"/></clipPath>`);
  const frames = [];
  SHOTS.forEach((_, i) => {
    frames.push(`${pct(i * per, T)}{transform:translateX(${-i * sw}px)}`);
    frames.push(`${pct((i + 1) * per - move, T)}{transform:translateX(${-i * sw}px)}`);
  });
  frames.push(`100%{transform:translateX(${-SHOTS.length * sw}px)}`);
  doc.style(`@keyframes slide{${frames.join('')}}`, `.slide{animation:slide ${T}s ${EASE_IN_OUT} infinite}`);
  doc.add(
    `<g clip-path="url(#${screen})"><rect x="${sx}" y="${sy}" width="${sw}" height="${sh}" fill="#000"/><g class="slide">${strip}</g>` +
      `<rect x="${sx}" y="${sy}" width="${sw}" height="${sh}" fill="url(#${glare})"/></g>`,
    `<rect x="${sx + 0.5}" y="${sy + 0.5}" width="${sw - 1}" height="${sh - 1}" rx="39.5" fill="none" stroke="#fff" stroke-opacity=".06"/>`,
  );

  // ---- copy, synced to the slide ------------------------------------------------------
  const RX = 540;
  SHOTS.forEach((s, i) => {
    // Screen 1's copy is fully shown at frame 0; its fade-in overlaps the wrap-around slide.
    const a = i ? i * per + 0.1 : -(move - 0.1);
    const b = (i + 1) * per - move + 0.15;
    doc.style(
      windowKeyframes(`scr${i}`, T, a, b, { opacity: 1, ty: 0 }, { opacity: 0, ty: 14 }, 0.5),
      `.scr${i}{animation:scr${i} ${T}s linear infinite}`,
    );
    let g = doc.text(F.display, `0${i + 1}`, { x: 1150, y: 706, size: 300, anchor: 'end', stroke: C.cream, strokeWidth: 1.3, opacity: 0.07, tracking: -0.04 });
    g += doc.runs(
      [
        { font: F.mono, str: `SCREEN 0${i + 1} / 0${SHOTS.length}  ·  `, size: 14, fill: C.mute, tracking: 0.2 },
        { font: F.mono, str: s.name, size: 14, fill: C.lime, tracking: 0.2 },
      ],
      { x: RX, y: 196 },
    ).svg;
    g += doc.text(F.display, s.title, { x: RX - 3, y: 284, size: 68, fill: C.cream, tracking: -0.035 });
    s.lines.forEach((l, j) => {
      g += doc.text(F.serif, l, { x: RX, y: 338 + j * 38, size: 28, fill: C.soft });
    });
    let tx = RX;
    for (const tag of s.tags) {
      const tw = doc.measure(F.mono, tag, 13, 0.14);
      g += `<rect x="${r1(tx)}" y="432" width="${r1(tw + 32)}" height="34" rx="17" fill="none" stroke="${C.line}" stroke-width="1.5"/>`;
      g += doc.text(F.mono, tag, { x: tx + 16, y: 454, size: 13, fill: C.cream, tracking: 0.14 });
      tx += tw + 44;
    }
    doc.add(`<g class="scr${i}"${i ? ' opacity="0"' : ''}>${g}</g>`);
  });

  // ---- story bars ------------------------------------------------------------------------
  const barW = (1144 - RX - 3 * 14) / SHOTS.length;
  let bars = '';
  SHOTS.forEach((s, i) => {
    const bx = RX + i * (barW + 14);
    doc.style(
      `@keyframes bar${i}{0%,${pct(i * per, T)}{transform:scaleX(0)}${pct((i + 1) * per, T)},100%{transform:scaleX(1)}}`,
      `.bar${i}{animation:bar${i} ${T}s linear infinite;transform-box:fill-box;transform-origin:0 50%}`,
      windowKeyframes(`lab${i}`, T, i * per, (i + 1) * per, { fill: C.cream }, { fill: C.mute }, 0.3),
      `.lab${i}{animation:lab${i} ${T}s linear infinite}`,
    );
    bars +=
      `<rect x="${r1(bx)}" y="592" width="${r1(barW)}" height="4" rx="2" fill="${C.line}"/>` +
      `<rect class="bar${i}" x="${r1(bx)}" y="592" width="${r1(barW)}" height="4" rx="2" fill="${C.lime}"${i ? ' transform="scale(0 1)"' : ''}/>` +
      doc.text(F.mono, s.name, { x: bx, y: 624, size: 12, fill: i ? C.mute : C.cream, tracking: 0.18, cls: `lab${i}` });
  });
  doc.add(bars, fr.border);
  return doc;
}
