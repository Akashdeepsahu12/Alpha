// Privacy: raw signals stay on the phone, only daily totals pass the gate, and the
// partner panel shows the per-metric sharing toggles (heart rate and SpO2 are opt-in).
import { Svg, F, C, frame, kicker, windowKeyframes, smooth, r1, EASE_IN_OUT } from '../kit.mjs';

export function privacy() {
  const W = 1200;
  const H = 540;
  const doc = new Svg(W, H, {
    title: 'What leaves your phone',
    label: 'Privacy: raw heart-rate samples, GPS routes and sensor events stay on your phone; only daily totals sync. Your partner sees steps, workouts and calories by default, while heart rate and SpO2 are opt-in. Read-only Health Connect access, unlink any time, delete all your data in one step.',
  });
  const fr = frame(doc, { rx: 28, flip: true });
  doc.add(kicker(doc, 'WHAT LEAVES YOUR PHONE', { x: 56, y: 66 }));
  doc.add(doc.text(F.serif, 'You choose, metric by metric.', { x: 1144, y: 68, size: 22, fill: C.soft, anchor: 'end' }));
  const panel = (x, w) => `<rect x="${x}" y="98" width="${w}" height="334" rx="22" fill="${C.ink2}" fill-opacity=".9" stroke="${C.cream}" stroke-opacity=".07"/>`;
  doc.add(panel(56, 372), panel(772, 372));

  // ---- left: raw signals that never leave the device --------------------------------
  const L0 = 80;
  const L1 = 404;
  let left = doc.text(F.mono, 'ON YOUR PHONE', { x: L0, y: 136, size: 13, fill: C.cream, tracking: 0.2 });
  const lockX = L1 - doc.measure(F.mono, 'STAYS HERE', 11, 0.16) - 20;
  left +=
    `<g fill="none" stroke="${C.lime}" stroke-width="1.8" stroke-linecap="round"><rect x="${r1(lockX - 6)}" y="128" width="12" height="9" rx="2"/><path d="M${r1(lockX - 3.5)} 128v-3a3.5 3.5 0 0 1 7 0v3"/></g>` +
    doc.text(F.mono, 'STAYS HERE', { x: L1, y: 136, size: 11, fill: C.lime, anchor: 'end', tracking: 0.16 });
  // Heart-rate samples: a fast, jittery trace scrolling left.
  left += doc.text(F.mono, 'HEART-RATE SAMPLES', { x: L0, y: 178, size: 11, fill: C.mute, tracking: 0.16 });
  const P = 96;
  const jitter = [0, -9, 4, -14, 7, -3, 11, -6, 2, -11, 5, 0];
  const hr = [];
  for (let x = 0; x <= L1 - L0 + P; x += 8) hr.push([L0 + x, 206 + jitter[(x / 8) % jitter.length]]);
  const hrClip = doc.uid('c');
  doc.def(`<clipPath id="${hrClip}"><rect x="${L0}" y="186" width="${L1 - L0}" height="40"/></clipPath>`);
  doc.style(`@keyframes raw{to{transform:translateX(-${P}px)}}`, '.raw{animation:raw 1.1s linear infinite}');
  left += `<g clip-path="url(#${hrClip})"><path class="raw" d="M${hr.map(([x, y]) => `${x} ${y}`).join('L')}" fill="none" stroke="${C.pink}" stroke-width="2" stroke-linejoin="round"/></g>`;
  // GPS route: draws itself, holds, fades.
  left += doc.text(F.mono, 'GPS ROUTE', { x: L0, y: 252, size: 11, fill: C.mute, tracking: 0.16 });
  const route = smooth([[L0 + 4, 300], [L0 + 50, 272], [L0 + 96, 292], [L0 + 140, 268], [L0 + 190, 302], [L0 + 236, 280], [L0 + 278, 296], [L1 - 8, 270]]);
  doc.style(
    // Starts drawn, fades, then redraws.
    '@keyframes gps{0%,40%{stroke-dashoffset:0;opacity:1}52%{stroke-dashoffset:0;opacity:0}52.1%{stroke-dashoffset:1;opacity:1}95%,100%{stroke-dashoffset:0;opacity:1}}',
    `.gps{stroke-dasharray:1;animation:gps 4.5s ${EASE_IN_OUT} infinite}`,
  );
  left +=
    `<path d="${route}" fill="none" stroke="${C.cream}" stroke-opacity=".12" stroke-width="2" stroke-dasharray="3 5"/>` +
    `<path class="gps" d="${route}" pathLength="1" fill="none" stroke="${C.lime}" stroke-width="2.5" stroke-linecap="round"/>` +
    `<circle cx="${L0 + 4}" cy="300" r="4" fill="${C.lime}"/>`;
  // Sensor events: ticks flashing in sequence.
  left += doc.text(F.mono, 'RAW SENSOR EVENTS', { x: L0, y: 342, size: 11, fill: C.mute, tracking: 0.16 });
  doc.style('@keyframes tick{0%,100%{opacity:.18}12%{opacity:1}30%{opacity:.18}}', '.tick{animation:tick 2.4s ease-in-out infinite}');
  const n = 24;
  const stepX = (L1 - L0 - 4) / (n - 1);
  for (let i = 0; i < n; i++) {
    const hgt = 10 + ((i * 7) % 5) * 4;
    left += `<rect class="tick" style="animation-delay:${(i * 0.1).toFixed(1)}s" x="${r1(L0 + i * stepX)}" y="${r1(384 - hgt)}" width="4" height="${hgt}" rx="2" fill="${C.cream}"/>`;
  }
  doc.add(left);

  // ---- middle: the gate. Many raw points in, one number a day out ----------------------
  const gx = 600;
  const fy = 264;
  let mid = `<line x1="428" y1="${fy}" x2="772" y2="${fy}" stroke="${C.line}" stroke-width="1.5" stroke-dasharray="2 6"/>`;
  doc.style(
    '@keyframes inflow{0%{transform:translateX(0);opacity:0}12%{opacity:.85}82%{opacity:.85}100%{transform:translateX(146px);opacity:0}}',
    '.inflow{animation:inflow 1.8s linear infinite both}',
    '@keyframes outflow{0%{transform:translateX(0);opacity:0}15%{opacity:1}80%{opacity:1}100%{transform:translateX(138px);opacity:0}}',
    '.outflow{animation:outflow 2.7s cubic-bezier(.3,.1,.3,1) infinite both}',
  );
  for (let i = 0; i < 6; i++) {
    mid += `<rect class="inflow" style="animation-delay:${(i * 0.3).toFixed(1)}s" x="440" y="${fy - 3.5 + ((i % 3) - 1) * 9}" width="7" height="7" rx="1.5" fill="${C.cream}"/>`;
  }
  mid += `<rect class="outflow" x="622" y="${fy - 7}" width="22" height="14" rx="7" fill="${C.lime}"/>`;
  mid +=
    `<rect x="${gx - 12}" y="${fy - 62}" width="24" height="124" rx="12" fill="${C.lime}" fill-opacity=".12" stroke="${C.lime}" stroke-width="1.5"/>` +
    doc.text(F.display, 'Σ', { x: gx, y: fy - 78, size: 30, fill: C.lime, anchor: 'middle' }) +
    doc.text(F.mono, 'DAILY TOTALS', { x: gx, y: fy + 92, size: 11.5, fill: C.cream, anchor: 'middle', tracking: 0.16, opacity: 0.9 }) +
    doc.text(F.mono, 'RAW STREAM', { x: 514, y: fy + 34, size: 10.5, fill: C.mute, anchor: 'middle', tracking: 0.14 }) +
    doc.text(F.mono, 'ONE A DAY', { x: 690, y: fy + 34, size: 10.5, fill: C.mute, anchor: 'middle', tracking: 0.14 });
  doc.add(mid);

  // ---- right: what your partner can see ---------------------------------------------------
  const R0 = 796;
  const R1 = 1120;
  let right = doc.text(F.mono, 'YOUR PARTNER SEES', { x: R0, y: 136, size: 13, fill: C.cream, tracking: 0.2 });
  right += doc.text(F.mono, 'DEFAULTS', { x: R1, y: 136, size: 11, fill: C.mute, anchor: 'end', tracking: 0.16 });
  const rows = [
    ['Steps', true],
    ['Workouts', true],
    ['Calories', true],
    ['Heart rate', false, true],
    ['SpO₂', false],
  ];
  doc.style(
    windowKeyframes('tgTrack', 8, 2.6, 5.6, { fill: C.lime }, { fill: C.ink3 }, 0.35),
    windowKeyframes('tgKnob', 8, 2.6, 5.6, { tx: 20, fill: C.ink }, { tx: 0, fill: C.mute }, 0.35),
    '.tgTrack{animation:tgTrack 8s linear infinite}',
    '.tgKnob{animation:tgKnob 8s linear infinite}',
  );
  rows.forEach(([name, on, animated], i) => {
    const y = 186 + i * 46;
    right += doc.text(F.text, name, { x: R0, y: y + 7, size: 19, fill: C.cream });
    if (!on) {
      right += doc.text(F.serif, 'opt-in', { x: R0 + doc.measure(F.text, name, 19) + 10, y: y + 7, size: 16, fill: C.mute });
    }
    const tx = R1 - 46;
    const trackCls = animated ? ' class="tgTrack"' : '';
    const knobCls = animated ? ' class="tgKnob"' : '';
    right +=
      `<rect${trackCls} x="${tx}" y="${y - 13}" width="46" height="26" rx="13" fill="${on ? C.lime : C.ink3}"/>` +
      `<circle${knobCls} cx="${on ? tx + 33 : tx + 13}" cy="${y}" r="9.5" fill="${on ? C.ink : C.mute}"/>`;
  });
  doc.add(right);

  // ---- bottom promises -----------------------------------------------------------------------
  const items = [
    ['READ-ONLY HEALTH CONNECT', (x, y) => `<path d="M${x - 9} ${y}q9-9 18 0q-9 9-18 0Z"/><circle cx="${x}" cy="${y}" r="2.6"/>`],
    ['UNLINK ANY TIME', (x, y) => `<path d="M${x - 9} ${y + 4}l5-5M${x + 9} ${y - 4}l-5 5M${x - 2} ${y - 7}v-3M${x + 2} ${y + 7}v3"/>`],
    ['DELETE ALL YOUR DATA IN ONE STEP', (x, y) => `<path d="M${x - 7} ${y - 6}h14M${x - 2.5} ${y - 6}v-2.5h5v2.5M${x - 5.5} ${y - 6}l1 13h9l1-13"/>`],
  ];
  doc.add(`<line x1="56" y1="458" x2="${W - 56}" y2="458" stroke="${C.line}" stroke-dasharray="2 7"/>`);
  items.forEach(([label, icon], i) => {
    const cx = 56 + ((W - 112) / 3) * (i + 0.5);
    const tw = doc.measure(F.mono, label, 12, 0.16);
    const total = 22 + 12 + tw;
    const x = cx - total / 2;
    doc.add(
      `<g fill="none" stroke="${C.lime}" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">${icon(x + 11, 494)}</g>` +
        doc.text(F.mono, label, { x: x + 34, y: 498, size: 12, fill: C.cream, tracking: 0.16, opacity: 0.85 }),
    );
  });
  doc.add(fr.border);
  return doc;
}
