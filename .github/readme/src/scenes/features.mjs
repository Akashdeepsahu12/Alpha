// Features bento: six tiles, each with a small loop that shows the feature working.
import { Svg, F, C, frame, dotMatrix, heart, r1, EASE_OUT, EASE_IN_OUT } from '../kit.mjs';

const TILES = [
  { label: '01 · PULSE', title: 'Couple pulse', cap: ['Glass cards for together, you,', 'partner, heart rate and minutes.'], draw: pulse },
  { label: '02 · TRENDS', title: 'Trends', cap: ['Seven days of you versus your', 'partner, with totals and averages.'], draw: trends },
  { label: '03 · CHALLENGES', title: 'Challenges', cap: ['Steps races and streaks. Scores', 'are never written by a phone.'], draw: race },
  { label: '04 · NUDGES', title: 'Slide to cheer', cap: ['One swipe nudges your partner.', 'They see it live, or as a push.'], draw: cheer },
  { label: '05 · WIDGET', title: 'Home-screen widget', cap: ['Both rings at a glance. It reads', 'only the local database.'], draw: widget },
  { label: '06 · MILESTONES', title: 'Milestones', cap: ['10k steps, closed goals and', 'streaks, celebrated once a day.'], draw: milestone },
];

export function features() {
  const W = 1200;
  const H = 820;
  const doc = new Svg(W, H, {
    title: 'Features',
    label: 'Six features: couple pulse cards, seven-day trends, server-scored challenges, slide to cheer, a home-screen widget and milestone celebrations.',
  });
  const fr = frame(doc, { rx: 28, glow: 0.75 });
  const M = 24;
  const G = 16;
  const tw = (W - 2 * M - 2 * G) / 3;
  const th = (H - 2 * M - G) / 2;
  TILES.forEach((t, i) => {
    const x = M + (i % 3) * (tw + G);
    const y = M + Math.floor(i / 3) * (th + G);
    for (const line of t.cap) {
      const w = doc.measure(F.serif, line, 18.5);
      if (w > tw - 52) throw new Error(`features: caption too wide (${w.toFixed(0)}px): ${line}`);
    }
    let g =
      `<rect width="${r1(tw)}" height="${r1(th)}" rx="22" fill="${C.ink2}" fill-opacity=".88" stroke="${C.cream}" stroke-opacity=".07"/>` +
      doc.text(F.mono, t.label, { x: 26, y: 44, size: 12.5, fill: C.mute, tracking: 0.18 }) +
      doc.text(F.display, t.title, { x: 25, y: 88, size: 30, fill: C.cream, tracking: -0.025 }) +
      t.cap.map((c, j) => doc.text(F.serif, c, { x: 26, y: 118 + j * 24, size: 18.5, fill: C.soft })).join('');
    g += t.draw(doc, tw, th, i);
    doc.add(`<g transform="translate(${r1(x)} ${r1(y)})">${g}</g>`);
  });
  doc.add(fr.border);
  return doc;
}

// 01 · heart beating at 72 bpm over a scrolling ECG trace.
function pulse(doc, w) {
  const period = 60 / 72;
  doc.style(
    '@keyframes hb{0%,100%{transform:scale(1)}14%{transform:scale(1.2)}28%{transform:scale(.97)}42%{transform:scale(1.09)}60%{transform:scale(1)}}',
    `.hb{animation:hb ${period.toFixed(3)}s ease-in-out infinite;transform-box:fill-box;transform-origin:center}`,
  );
  let s = `<path class="hb" d="${heart(66, 226, 60)}" fill="${C.pink}"/>`;
  s += dotMatrix('72', { x: 114, y: 196, pitch: 7, r: 2.6, fill: C.cream, offOpacity: 0.08 }).svg;
  s += doc.text(F.mono, 'BPM', { x: 200, y: 243, size: 12, fill: C.mute, tracking: 0.18 });
  const P = 120;
  const beat = [[0, 0], [18, 0], [24, -5], [30, 0], [44, 0], [48, 6], [54, -36], [60, 17], [65, 0], [80, 0], [88, -9], [98, 0], [120, 0]];
  const pts = [];
  for (let k = 0; k * P < w + P; k++) for (const [x, y] of beat.slice(k ? 1 : 0)) pts.push([k * P + x, 306 + y]);
  const d = 'M' + pts.map(([x, y]) => `${r1(x)} ${r1(y)}`).join('L');
  const fade = doc.uid('f');
  const mask = doc.uid('m');
  doc.def(
    `<linearGradient id="${fade}" x1="0" x2="1"><stop offset="0" stop-color="#fff" stop-opacity="0"/><stop offset=".15" stop-color="#fff"/><stop offset=".85" stop-color="#fff"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient>`,
    `<mask id="${mask}"><rect x="20" y="250" width="${r1(w - 40)}" height="100" fill="url(#${fade})"/></mask>`,
  );
  doc.style(`@keyframes ecg{to{transform:translateX(-${P}px)}}`, `.ecg{animation:ecg ${period.toFixed(3)}s linear infinite}`);
  s += `<g mask="url(#${mask})"><path class="ecg" d="${d}" fill="none" stroke="${C.lime}" stroke-width="2.4" stroke-linejoin="round" stroke-linecap="round"/></g>`;
  return s;
}

// 02 · seven days of paired bars that grow, hold and reset.
function trends(doc, w) {
  const you = [62, 80, 45, 92, 70, 100, 58];
  const partner = [70, 64, 52, 85, 90, 76, 66];
  const days = ['M', 'T', 'W', 'T', 'F', 'S', 'S'];
  const x0 = 30;
  const x1 = w - 30;
  const base = 322;
  const maxH = 116;
  const step = (x1 - x0) / 7;
  doc.style(
    // Starts full (frame 0 shows the data), drops away, then grows back.
    '@keyframes grow{0%,62%{transform:scaleY(1)}74%{transform:scaleY(0)}100%{transform:scaleY(1)}}',
    `.grow{animation:grow 7s ${EASE_OUT} infinite both;transform-box:fill-box;transform-origin:50% 100%}`,
  );
  let s =
    `<circle cx="32" cy="179" r="4" fill="${C.lime}"/>` + doc.text(F.mono, 'YOU', { x: 42, y: 183, size: 11, fill: C.mute, tracking: 0.16 }) +
    `<circle cx="90" cy="179" r="4" fill="${C.pink}"/>` + doc.text(F.mono, 'PARTNER', { x: 100, y: 183, size: 11, fill: C.mute, tracking: 0.16 });
  days.forEach((day, i) => {
    const cx = x0 + step * (i + 0.5);
    const hy = (you[i] / 100) * maxH;
    const hp = (partner[i] / 100) * maxH;
    s += `<rect class="grow" style="animation-delay:${(i * 0.09).toFixed(2)}s" x="${r1(cx - 13.5)}" y="${r1(base - hy)}" width="12" height="${r1(hy)}" rx="3" fill="${C.lime}"/>`;
    s += `<rect class="grow" style="animation-delay:${(i * 0.09 + 0.05).toFixed(2)}s" x="${r1(cx + 1.5)}" y="${r1(base - hp)}" width="12" height="${r1(hp)}" rx="3" fill="${C.pink}"/>`;
    s += doc.text(F.mono, day, { x: cx, y: base + 22, size: 11, fill: C.mute, anchor: 'middle' });
  });
  s += `<line x1="${x0}" y1="${base + 0.5}" x2="${x1}" y2="${base + 0.5}" stroke="${C.line}"/>`;
  return s;
}

// 03 · two runners lapping a track at slightly different speeds.
function race(doc, w) {
  const cx = w / 2;
  const cy = 262;
  const R = 72;
  const at = (a) => [cx + R * Math.sin(a), cy - R * Math.cos(a)];
  doc.style(
    '@keyframes lap{to{transform:rotate(360deg)}}',
    '.lapA{animation:lap 6s linear infinite;transform-box:fill-box;transform-origin:center}',
    '.lapB{animation:lap 6.8s linear infinite;transform-box:fill-box;transform-origin:center}',
  );
  let s = `<circle cx="${r1(cx)}" cy="${cy}" r="${R}" fill="none" stroke="${C.line}" stroke-width="12"/>`;
  s += `<line x1="${r1(cx)}" y1="${cy - R - 11}" x2="${r1(cx)}" y2="${cy - R + 11}" stroke="${C.cream}" stroke-opacity=".5" stroke-width="2"/>`;
  const runner = (cls, color, lead) => {
    const [ax, ay] = at(lead - 0.95);
    const [bx, by] = at(lead);
    return (
      `<g class="${cls}"><circle cx="${r1(cx)}" cy="${cy}" r="${R + 14}" fill="none"/>` +
      `<path d="M${r1(ax)} ${r1(ay)}A${R} ${R} 0 0 1 ${r1(bx)} ${r1(by)}" fill="none" stroke="${color}" stroke-opacity=".35" stroke-width="12" stroke-linecap="round"/>` +
      `<circle cx="${r1(bx)}" cy="${r1(by)}" r="13" fill="${color}" opacity=".22"/><circle cx="${r1(bx)}" cy="${r1(by)}" r="7.5" fill="${color}"/></g>`
    );
  };
  s += runner('lapB', C.pink, -0.35) + runner('lapA', C.lime, 0);
  s += doc.text(F.mono, 'STEPS RACE', { x: cx, y: cy - 3, size: 11, fill: C.cream, anchor: 'middle', tracking: 0.16, opacity: 0.85 });
  s += doc.text(F.mono, 'YOU VS PARTNER', { x: cx, y: cy + 15, size: 10.5, fill: C.mute, anchor: 'middle', tracking: 0.12 });
  return s;
}

// 04 · the thumb slides, the track fills, and the partner's toast drops in.
function cheer(doc, w) {
  const T = 5.2;
  const tx0 = 26;
  const tx1 = w - 26;
  const ty = 292;
  const tH = 58;
  const r = 23;
  const start = tx0 + 6 + r;
  const dist = tx1 - 6 - r - start;
  const full = tx1 - tx0;
  const s0 = (2 * r + 12) / full;
  doc.style(
    `@keyframes thumb{0%,8%{transform:translateX(0)}31%,84%{transform:translateX(${r1(dist)}px)}96%,100%{transform:translateX(0)}}`,
    `.thumb{animation:thumb ${T}s ${EASE_IN_OUT} infinite}`,
    `@keyframes cfill{0%,8%{transform:scaleX(${s0.toFixed(3)})}31%,84%{transform:scaleX(1)}96%,100%{transform:scaleX(${s0.toFixed(3)})}}`,
    `.cfill{animation:cfill ${T}s ${EASE_IN_OUT} infinite;transform-box:fill-box;transform-origin:0 50%}`,
    '@keyframes hint{0%,8%{opacity:1}20%,88%{opacity:0}100%{opacity:1}}',
    `.hint{animation:hint ${T}s linear infinite}`,
    '@keyframes toast{0%,30%{opacity:0;transform:translateY(-14px)}38%,80%{opacity:1;transform:translateY(0)}88%,100%{opacity:0;transform:translateY(-14px)}}',
    `.toast{animation:toast ${T}s ${EASE_OUT} infinite}`,
  );
  let s = `<rect x="${tx0}" y="${ty}" width="${r1(full)}" height="${tH}" rx="${tH / 2}" fill="${C.ink3}"/>`;
  s += `<rect class="cfill" x="${tx0}" y="${ty}" width="${r1(full)}" height="${tH}" rx="${tH / 2}" fill="${C.lime}" fill-opacity=".2"/>`;
  s += `<g class="hint">${doc.text(F.mono, 'SLIDE TO CHEER  ›››', { x: tx0 + full / 2 + 22, y: ty + tH / 2 + 4.5, size: 12, fill: C.mute, anchor: 'middle', tracking: 0.16 })}</g>`;
  s +=
    `<g class="thumb"><circle cx="${r1(start)}" cy="${ty + tH / 2}" r="${r}" fill="${C.lime}"/>` +
    `<path d="M${r1(start - 5)} ${ty + tH / 2 - 8}l8 8l-8 8" fill="none" stroke="${C.ink}" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/></g>`;
  const toastY = 186;
  s +=
    `<g class="toast"><rect x="${tx0}" y="${toastY}" width="${r1(full)}" height="64" rx="18" fill="${C.cream}"/>` +
    `<path d="${heart(tx0 + 34, toastY + 33, 26)}" fill="${C.pink}"/>` +
    doc.text(F.display, 'Your partner cheered you on', { x: tx0 + 60, y: toastY + 30, size: 15.5, fill: C.ink, tracking: -0.01 }) +
    doc.text(F.mono, 'ALPHA · NOW', { x: tx0 + 60, y: toastY + 49, size: 10.5, fill: '#5A5F5B', tracking: 0.14 }) +
    '</g>';
  return s;
}

// 05 · widget rings fill to today's progress, hold, then reset.
function widget(doc) {
  const wx = 26;
  const wy = 166;
  const ws = 172;
  const cx = wx + ws / 2;
  const cy = wy + ws / 2;
  doc.style(
    // Starts filled, drains, then fills back up.
    '@keyframes ringA{0%,60%{stroke-dashoffset:0}72%{stroke-dashoffset:.82}100%{stroke-dashoffset:0}}',
    '@keyframes ringB{0%,60%{stroke-dashoffset:0}72%{stroke-dashoffset:.64}100%{stroke-dashoffset:0}}',
    `.ringA{animation:ringA 7s ${EASE_OUT} infinite}`,
    `.ringB{animation:ringB 7s ${EASE_OUT} infinite}`,
  );
  const ring = (rad, color, val, cls) =>
    `<circle cx="${r1(cx)}" cy="${r1(cy)}" r="${rad}" fill="none" stroke="${color}" stroke-opacity=".16" stroke-width="13"/>` +
    `<circle class="${cls}" cx="${r1(cx)}" cy="${r1(cy)}" r="${rad}" fill="none" stroke="${color}" stroke-width="13" stroke-linecap="round" pathLength="1" stroke-dasharray="${val} 1" transform="rotate(-90 ${r1(cx)} ${r1(cy)})"/>`;
  let s = `<rect x="${wx}" y="${wy}" width="${ws}" height="${ws}" rx="34" fill="#1E2221" stroke="${C.cream}" stroke-opacity=".08"/>`;
  s += ring(58, C.lime, 0.82, 'ringA') + ring(39, C.pink, 0.64, 'ringB');
  const lx = 222;
  s +=
    `<circle cx="${lx + 4}" cy="208" r="4" fill="${C.lime}"/>` + doc.text(F.mono, 'YOU', { x: lx + 14, y: 212, size: 11, fill: C.mute, tracking: 0.16 }) +
    doc.text(F.display, '8,240', { x: lx, y: 244, size: 28, fill: C.cream, tracking: -0.02 }) +
    `<circle cx="${lx + 4}" cy="282" r="4" fill="${C.pink}"/>` + doc.text(F.mono, 'PARTNER', { x: lx + 14, y: 286, size: 11, fill: C.mute, tracking: 0.16 }) +
    doc.text(F.display, '6,410', { x: lx, y: 318, size: 28, fill: C.cream, tracking: -0.02 });
  return s;
}

// 06 · "10K" in dot-matrix with a confetti burst and a pulse ring.
function milestone(doc, w) {
  const cx = w / 2;
  const cy = 262;
  const colors = [C.lime, C.pink, C.cream];
  doc.style(
    '@keyframes ping{0%{transform:scale(.55);opacity:.7}70%,100%{transform:scale(1.7);opacity:0}}',
    '.ping{animation:ping 2.8s cubic-bezier(.2,.7,.2,1) infinite;transform-box:fill-box;transform-origin:center}',
  );
  let s = `<circle class="ping" cx="${r1(cx)}" cy="${cy}" r="56" fill="none" stroke="${C.lime}" stroke-width="2"/>`;
  const n = 18;
  for (let k = 0; k < n; k++) {
    const a = (k / n) * Math.PI * 2 + (k % 2 ? 0.12 : -0.08);
    const dist = 112 + (k % 3) * 14;
    const px = cx + Math.cos(a) * dist;
    const py = cy + Math.sin(a) * dist * 0.62;
    const back = 0.78;
    const name = `cf${k}`;
    doc.style(
      `@keyframes ${name}{0%{transform:translate(${r1(-Math.cos(a) * dist * back)}px,${r1(-Math.sin(a) * dist * 0.62 * back)}px) rotate(0deg);opacity:0}10%{opacity:1}72%{opacity:1}100%{transform:translate(0,0) rotate(${k % 2 ? 200 : -160}deg);opacity:0}}`,
      `.${name}{animation:${name} 2.8s cubic-bezier(.15,.8,.25,1) infinite;transform-box:fill-box;transform-origin:center}`,
    );
    const color = colors[k % 3];
    s += k % 2
      ? `<rect class="${name}" x="${r1(px - 4)}" y="${r1(py - 1.75)}" width="8" height="3.5" rx="1" fill="${color}"/>`
      : `<circle class="${name}" cx="${r1(px)}" cy="${r1(py)}" r="3" fill="${color}"/>`;
  }
  const pitch = 9;
  s += dotMatrix('10K', { x: cx - (17 * pitch) / 2, y: cy - (7 * pitch) / 2, pitch, r: 3.3, fill: C.lime, offOpacity: 0.1 }).svg;
  return s;
}
